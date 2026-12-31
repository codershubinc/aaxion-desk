function getSortedDownloads() {
  return Array.from(downloadsMap.values())
    .sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0))
    .slice(0, MAX_HISTORY_ITEMS);
}

async function persistDownloads() {
  const sorted = getSortedDownloads();
  // Prune memory map to match MAX_HISTORY_ITEMS
  const keepIds = new Set(sorted.map((d) => d.id));
  for (const key of downloadsMap.keys()) {
    if (!keepIds.has(key)) {
      downloadsMap.delete(key);
    }
  }
  try {
    await ext.storage.local.set({ recentDownloads: sorted });
  } catch (err) {
    console.warn("Failed to persist downloads:", err);
  }
}

async function broadcastDownloadsNow() {
  const downloads = getSortedDownloads();
  persistDownloads();

  try {
    await ext.runtime.sendMessage({
      type: "DOWNLOADS_UPDATED",
      downloads,
    });
  } catch (_) {
    // Popup is likely closed
  }

  try {
    const tabs = await ext.tabs.query({
      url: [
        "*://music.youtube.com/*",
        "*://www.youtube.com/*",
        "*://youtube.com/*",
      ],
    });
    for (const tab of tabs) {
      if (tab.id != null) {
        ext.tabs
          .sendMessage(tab.id, {
            type: "DOWNLOADS_UPDATED",
            downloads,
          })
          .catch(() => {});
      }
    }
  } catch (_) {
    // Ignore tab query errors
  }
}

async function broadcastLibraryNow() {
  const payload = {
    type: "LIBRARY_UPDATED",
    videoIds: libraryCache.videoIds,
    titleKeys: libraryCache.titleKeys,
  };
  try {
    const tabs = await ext.tabs.query({
      url: [
        "*://music.youtube.com/*",
        "*://www.youtube.com/*",
        "*://youtube.com/*",
      ],
    });
    for (const tab of tabs) {
      if (tab.id != null) {
        ext.tabs.sendMessage(tab.id, payload).catch(() => {});
      }
    }
  } catch (_) {}
}

async function refreshLibraryCache(force = false) {
  const now = Date.now();
  if (!force && libraryCache.fetchedAt > 0 && now - libraryCache.fetchedAt < LIBRARY_TTL_MS) {
    return libraryCache;
  }
  if (libraryFetchPromise) return libraryFetchPromise;

  libraryFetchPromise = (async () => {
    try {
      const settings = await getSettings();
      if (!settings.accessToken && !settings.masterToken) {
        return libraryCache;
      }
      let auth = await ensureAuth(false);
      let res = await fetchWithServerFallback(auth.serverUrl, (base) =>
        fetch(`${base}/api/v1/music`, {
          method: "GET",
          headers: { Authorization: `Bearer ${auth.accessToken}` },
        })
      );
      if ((res.response.status === 401 || res.response.status === 403) && auth.masterToken) {
        auth = await ensureAuth(true);
        res = await fetchWithServerFallback(auth.serverUrl, (base) =>
          fetch(`${base}/api/v1/music`, {
            method: "GET",
            headers: { Authorization: `Bearer ${auth.accessToken}` },
          })
        );
      }
      if (!res.response.ok) return libraryCache;
      const tracks = await res.response.json();
      if (!Array.isArray(tracks)) return libraryCache;

      const videoIdSet = new Set();
      const titleKeySet = new Set();
      const trackIdByVideoId = {};
      const trackIdByTitleKey = {};
      for (const tr of tracks) {
        if (!tr) continue;
        const tid = Number(tr.id || 0);
        const vid = extractVideoId(tr.ytUri);
        if (vid) {
          videoIdSet.add(vid);
          if (tid > 0) trackIdByVideoId[vid] = tid;
        }
        const normTitle = normalizeTitlePart(tr.title);
        if (normTitle.length >= 3) {
          titleKeySet.add(normTitle);
          if (tid > 0 && !trackIdByTitleKey[normTitle]) {
            trackIdByTitleKey[normTitle] = tid;
          }
          const normArtist = normalizeTitlePart(tr.artist);
          if (normArtist) {
            const pairKey = `${normTitle}::${normArtist}`;
            titleKeySet.add(pairKey);
            if (tid > 0) trackIdByTitleKey[pairKey] = tid;
          }
        }
      }

      libraryCache = {
        videoIds: Array.from(videoIdSet),
        titleKeys: Array.from(titleKeySet),
        trackIdByVideoId,
        trackIdByTitleKey,
        fetchedAt: Date.now(),
      };
      broadcastLibraryNow();
    } catch (_) {
      // Silent background sync; auth errors are handled when user downloads/saves
    } finally {
      libraryFetchPromise = null;
    }
    return libraryCache;
  })();

  return libraryFetchPromise;
}

function scheduleBroadcast(immediate = false) {
  if (immediate) {
    if (broadcastTimer) {
      clearTimeout(broadcastTimer);
      broadcastTimer = null;
    }
    broadcastDownloadsNow();
    return;
  }
  if (broadcastTimer) return;
  broadcastTimer = setTimeout(() => {
    broadcastTimer = null;
    broadcastDownloadsNow();
  }, 120);
}

function updateDownload(id, patch, immediate = false) {
  const existing = downloadsMap.get(id);
  if (!existing) return null;
  const updated = {
    ...existing,
    ...patch,
    updatedAt: Date.now(),
  };
  downloadsMap.set(id, updated);
  scheduleBroadcast(immediate);
  return updated;
}


function parseSseBlock(blockText) {
  const lines = blockText.split("\n");
  let eventName = "message";
  const dataLines = [];

  for (const line of lines) {
    if (!line || line.startsWith(":")) continue;
    const colonIdx = line.indexOf(":");
    if (colonIdx === -1) continue;
    const field = line.slice(0, colonIdx).trim();
    const value = line.slice(colonIdx + 1).replace(/^ /, "");
    if (field === "event") {
      eventName = value;
    } else if (field === "data") {
      dataLines.push(value);
    }
  }

  if (dataLines.length === 0) return null;
  const rawData = dataLines.join("\n");
  try {
    return { event: eventName, data: JSON.parse(rawData) };
  } catch (_) {
    return { event: eventName, data: { message: rawData } };
  }
}

function applySseEvent(downloadId, evt) {
  if (!evt) return false;
  const item = downloadsMap.get(downloadId);
  if (!item) return false;

  const eventType = String(evt.data?.type || evt.event || "").toUpperCase();
  const payload = evt.data || {};

  if (eventType === "START") {
    const total = Number(payload.total ?? payload.count ?? item.total ?? 0);
    updateDownload(
      downloadId,
      {
        status: "downloading",
        total,
        current: 0,
        message:
          total > 1
            ? `Downloading playlist (0/${total})...`
            : "Downloading track...",
      },
      true
    );
    return false;
  }

  if (eventType === "TRACK_ADDED") {
    const total = Number(payload.total ?? item.total ?? 1);
    const downloaded = item.downloaded + 1;
    const current = Number(payload.current ?? downloaded + item.failed);
    const trackTitle =
      payload.state?.track?.title ||
      payload.track?.title ||
      payload.title ||
      item.title ||
      `Track ${current}`;
    const tracks = [...(item.tracks || []), trackTitle];
    updateDownload(
      downloadId,
      {
        status: "downloading",
        total: Math.max(total, current),
        current,
        downloaded,
        tracks,
        title: total <= 1 && trackTitle ? trackTitle : item.title,
        message:
          total > 1
            ? `Downloaded ${current}/${Math.max(total, current)}: ${trackTitle}`
            : `Added: ${trackTitle}`,
      },
      false
    );
    return false;
  }

  if (eventType === "TRACK_ERROR") {
    const failed = item.failed + 1;
    const errText =
      payload.payload?.error ||
      payload.payload?.message ||
      payload.error ||
      payload.message ||
      "Track failed";
    const total = Number(payload.total ?? item.total ?? 0);
    const current = Math.max(item.current, item.downloaded + failed);
    const errors = [...(item.errors || []), errText];
    updateDownload(
      downloadId,
      {
        status: "downloading",
        total: Math.max(total, current),
        current,
        failed,
        errors,
        message: `Error: ${errText}`,
      },
      false
    );
    return false;
  }

  if (eventType === "COMPLETE") {
    const downloaded = Number(payload.downloaded ?? item.downloaded ?? 0);
    const failed = Number(payload.failed ?? item.failed ?? 0);
    const total = Number(payload.total ?? item.total ?? downloaded + failed);
    const tracks =
      Array.isArray(payload.tracks) && payload.tracks.length > 0
        ? payload.tracks
        : item.tracks || [];
    const errors =
      Array.isArray(payload.errors) && payload.errors.length > 0
        ? payload.errors
        : item.errors || [];

    let finalStatus = String(payload.status || "").toLowerCase();
    if (!finalStatus) {
      if (failed > 0 && downloaded > 0) finalStatus = "partial_success";
      else if (failed > 0) finalStatus = "error";
      else finalStatus = "success";
    }

    const displayName =
      tracks[0]?.title ||
      (typeof tracks[0] === "string" ? tracks[0] : "") ||
      item.title ||
      "Music";

    let message;
    if (finalStatus === "error") {
      message =
        errors[0]?.message ||
        errors[0]?.error ||
        (typeof errors[0] === "string" ? errors[0] : "") ||
        payload.message ||
        "Download failed";
    } else if (finalStatus === "partial_success") {
      message = `Added ${downloaded}/${total} (${failed} failed)`;
    } else if (total > 1) {
      message = `Added ${downloaded} tracks to Aaxion`;
    } else {
      message = `Added: ${displayName}`;
    }

    updateDownload(
      downloadId,
      {
        status: finalStatus,
        total,
        current: total || downloaded + failed,
        downloaded,
        failed,
        tracks,
        errors,
        title: total <= 1 && displayName ? displayName : item.title,
        message,
      },
      true
    );

    showNotification(
      finalStatus === "error" ? "Aaxion Download Failed" : "Aaxion Music Added",
      message
    );
    if (downloaded > 0 || finalStatus === "success" || finalStatus === "partial_success") {
      refreshLibraryCache(true);
    }
    return true;
  }

  return false;
}

async function performAddRequest(serverUrl, accessToken, targetUrl) {
  return fetchWithServerFallback(serverUrl, (base) => {
    const endpoint = `${base}/api/v1/music/add?uri=${encodeURIComponent(
      targetUrl
    )}&stream=true`;
    return fetch(endpoint, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        Accept: "text/event-stream, application/json",
      },
    });
  });
}

async function runDownload(downloadId, targetUrl) {
  try {
    let auth = await ensureAuth(false);
    updateDownload(
      downloadId,
      { status: "starting", message: "Connecting to Aaxion Server..." },
      true
    );

    let addResult = await performAddRequest(
      auth.serverUrl,
      auth.accessToken,
      targetUrl
    );
    auth.serverUrl = addResult.serverUrl;
    let response = addResult.response;

    if ((response.status === 401 || response.status === 403) && auth.masterToken) {
      updateDownload(
        downloadId,
        { status: "starting", message: "Refreshing access token..." },
        true
      );
      auth = await ensureAuth(true);
      addResult = await performAddRequest(
        auth.serverUrl,
        auth.accessToken,
        targetUrl
      );
      response = addResult.response;
    }

    if (!response.ok) {
      const errText = await response.text();
      let errJson = {};
      try {
        errJson = errText ? JSON.parse(errText) : {};
      } catch (_) {}

      const authError = response.status === 401 || response.status === 403;
      const msg = authError
        ? "Unauthorized — check Master Token in extension popup"
        : errJson.error || errJson.message || `Server error (HTTP ${response.status})`;

      updateDownload(
        downloadId,
        {
          status: "error",
          authError,
          message: msg,
        },
        true
      );
      showNotification("Aaxion Download Failed", msg);
      return;
    }

    const contentType = (response.headers.get("content-type") || "").toLowerCase();

    if (contentType.includes("text/event-stream") && response.body) {
      const reader = response.body.getReader();
      const decoder = new TextDecoder("utf-8");
      let buffer = "";
      let completed = false;

      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, "\n");

        let boundary;
        while ((boundary = buffer.indexOf("\n\n")) !== -1) {
          const block = buffer.slice(0, boundary).trim();
          buffer = buffer.slice(boundary + 2);
          if (!block) continue;
          const evt = parseSseBlock(block);
          if (applySseEvent(downloadId, evt)) {
            completed = true;
          }
        }
      }

      if (buffer.trim()) {
        const evt = parseSseBlock(buffer.trim());
        if (applySseEvent(downloadId, evt)) {
          completed = true;
        }
      }

      if (!completed) {
        const finalItem = downloadsMap.get(downloadId);
        if (finalItem && (finalItem.status === "starting" || finalItem.status === "downloading")) {
          const ok = finalItem.downloaded > 0 || finalItem.failed === 0;
          updateDownload(
            downloadId,
            {
              status: ok ? (finalItem.failed > 0 ? "partial_success" : "success") : "error",
              message:
                finalItem.downloaded > 0
                  ? `Added ${finalItem.downloaded} track(s)`
                  : finalItem.message || "Completed",
            },
            true
          );
        }
      }
      return;
    }

    // Fallback: JSON AddTrackResponse
    const json = await response.json();
    const downloaded = Number(json.downloaded ?? 0);
    const failed = Number(json.failed ?? 0);
    const total = Number(json.total ?? downloaded + failed);
    const status = String(
      json.status || (failed > 0 && downloaded === 0 ? "error" : "success")
    ).toLowerCase();
    const message =
      json.message ||
      (status === "error"
        ? "Download failed"
        : `Added ${downloaded || total || 1} track(s)`);

    updateDownload(
      downloadId,
      {
        status,
        total,
        current: total,
        downloaded,
        failed,
        tracks: json.tracks || [],
        errors: json.errors || [],
        message,
      },
      true
    );
    showNotification(
      status === "error" ? "Aaxion Download Failed" : "Aaxion Music Added",
      message
    );
    if (downloaded > 0 || status === "success" || status === "partial_success") {
      refreshLibraryCache(true);
    }
  } catch (err) {
    const isAuth =
      err.code === "AUTH_REQUIRED" ||
      err.code === "INVALID_MASTER_TOKEN" ||
      err.code === "CONFIG_MISSING";
    const msg = err.message || "Failed to add music";
    updateDownload(
      downloadId,
      {
        status: "error",
        authError: isAuth,
        message: msg,
      },
      true
    );
    showNotification("Aaxion Error", msg);
  }
}

async function enqueueDownload(url, titleHint = "") {
  await initState();
  const cleanUrl = String(url || "").trim();
  if (!cleanUrl) {
    throw new Error("No valid URL provided");
  }

  // Prevent duplicate active download of the exact same URL
  for (const existing of downloadsMap.values()) {
    if (
      existing.url === cleanUrl &&
      (existing.status === "queued" ||
        existing.status === "starting" ||
        existing.status === "downloading")
    ) {
      return existing;
    }
  }

  const id = `dl_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
  const item = {
    id,
    url: cleanUrl,
    title: String(titleHint || "").trim() || "YouTube Music",
    status: "queued",
    current: 0,
    total: 0,
    downloaded: 0,
    failed: 0,
    message: "Queued...",
    tracks: [],
    errors: [],
    authError: false,
    createdAt: Date.now(),
    updatedAt: Date.now(),
  };

  downloadsMap.set(id, item);
  scheduleBroadcast(true);

  // Fire async SSE worker without blocking caller
  runDownload(id, cleanUrl);
  return item;
}

function setupContextMenus() {
  try {
    ext.contextMenus.removeAll(() => {
      ext.contextMenus.create({
        id: "aaxion-add-music",
        title: "Add to Aaxion Music",
        contexts: ["page", "link", "video", "audio"],
        documentUrlPatterns: [
          "*://music.youtube.com/*",
          "*://www.youtube.com/*",
          "*://youtube.com/*",
        ],
      });
    });
  } catch (err) {
    console.warn("Context menu setup skipped:", err);
  }
}

