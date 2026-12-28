const ext = typeof browser !== "undefined" ? browser : chrome;

const DEFAULT_SERVER_URL = "http://127.0.0.1:8080";
const FALLBACK_SERVER_URLS = [
  "http://127.0.0.1:8080",
  "http://localhost:8080",
  "http://192.168.1.150:8080",
  "https://aaxioncdn.codershubinc.com",
];
const LIBRARY_TTL_MS = 45000;

let libraryCache = {
  videoIds: [],
  titleKeys: [],
  fetchedAt: 0,
};
let libraryFetchPromise = null;

function extractVideoId(rawUrl) {
  const s = String(rawUrl || "").trim();
  if (!s) return "";
  try {
    const parsed = new URL(s, "https://music.youtube.com");
    const v = parsed.searchParams.get("v");
    if (v) return v;
    const ytMatch = parsed.pathname.match(/\/(?:shorts|embed|live)\/([A-Za-z0-9_-]{11})/);
    if (ytMatch) return ytMatch[1];
    if (parsed.hostname.includes("youtu.be")) {
      const id = parsed.pathname.replace(/^\/+/, "").split("/")[0];
      if (id) return id;
    }
  } catch (_) {}
  const fallbackMatch = s.match(/(?:v=|youtu\.be\/)([A-Za-z0-9_-]{11})/);
  return fallbackMatch ? fallbackMatch[1] : "";
}

function normalizeTitlePart(raw) {
  return String(raw || "")
    .replace(/\s*[\(\[](?:official|lyric|audio|video|hd|4k|visualizer|remastered)[^\)\]]*[\)\]]/gi, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}
const MAX_HISTORY_ITEMS = 20;
const STORAGE_KEYS = [
  "serverUrl",
  "masterToken",
  "accessToken",
  "tokenUpdatedAt",
  "recentDownloads",
];

const downloadsMap = new Map();
let initialized = false;
let broadcastTimer = null;

function normalizeServerUrl(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return "";
  const withScheme = /^https?:\/\//i.test(trimmed) ? trimmed : `http://${trimmed}`;
  return withScheme.replace(/\/+$/, "");
}

function isMediaPageUrl(url) {
  if (!url) return false;
  return (
    url.includes("music.youtube.com/") ||
    url.includes("youtube.com/watch") ||
    url.includes("youtube.com/playlist") ||
    url.includes("youtu.be/")
  );
}

async function initState() {
  if (initialized) return;
  initialized = true;
  try {
    const data = await ext.storage.local.get(STORAGE_KEYS);
    if (Array.isArray(data.recentDownloads)) {
      for (const item of data.recentDownloads) {
        if (item && item.id) {
          // Any interrupted in-flight download from a previous browser session becomes error/interrupted
          const isActive =
            item.status === "queued" ||
            item.status === "starting" ||
            item.status === "downloading";
          downloadsMap.set(item.id, {
            ...item,
            status: isActive ? "error" : item.status,
            message: isActive ? "Interrupted when browser closed" : item.message,
          });
        }
      }
    }
  } catch (err) {
    console.warn("Failed to restore Aaxion extension state:", err);
  }
}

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
      for (const tr of tracks) {
        if (!tr) continue;
        const vid = extractVideoId(tr.ytUri);
        if (vid) videoIdSet.add(vid);
        const normTitle = normalizeTitlePart(tr.title);
        if (normTitle.length >= 3) {
          titleKeySet.add(normTitle);
          const normArtist = normalizeTitlePart(tr.artist);
          if (normArtist) {
            titleKeySet.add(`${normTitle}::${normArtist}`);
          }
        }
      }

      libraryCache = {
        videoIds: Array.from(videoIdSet),
        titleKeys: Array.from(titleKeySet),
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

async function getSettings() {
  const data = await ext.storage.local.get([
    "serverUrl",
    "masterToken",
    "accessToken",
    "tokenUpdatedAt",
  ]);
  const serverUrl = normalizeServerUrl(data.serverUrl || DEFAULT_SERVER_URL);
  const masterToken = String(data.masterToken || "").trim();
  const accessToken = String(data.accessToken || "").trim();
  return {
    serverUrl,
    masterToken,
    accessToken,
    tokenUpdatedAt: data.tokenUpdatedAt || 0,
  };
}

function buildCandidateServerUrls(primaryUrl) {
  const cleanPrimary = normalizeServerUrl(primaryUrl);
  const seen = new Set();
  const list = [];
  const push = (u) => {
    const norm = normalizeServerUrl(u);
    if (norm && !seen.has(norm)) {
      seen.add(norm);
      list.push(norm);
    }
  };
  if (cleanPrimary) push(cleanPrimary);
  try {
    const parsed = new URL(cleanPrimary || DEFAULT_SERVER_URL);
    if (parsed.port) {
      push(`http://127.0.0.1:${parsed.port}`);
      push(`http://localhost:${parsed.port}`);
    }
  } catch (_) {}
  for (const fb of FALLBACK_SERVER_URLS) push(fb);
  return list;
}

async function probeServerPing(baseUrl, timeoutMs = 2500) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(`${baseUrl}/api/v1/ping`, {
      method: "GET",
      cache: "no-store",
      signal: controller.signal,
    });
    return res.ok;
  } catch (_) {
    return false;
  } finally {
    clearTimeout(timer);
  }
}

async function findReachableServerUrl(preferredUrl) {
  const candidates = buildCandidateServerUrls(preferredUrl);
  for (const cand of candidates) {
    if (await probeServerPing(cand)) {
      return cand;
    }
  }
  return "";
}

async function fetchWithServerFallback(preferredUrl, buildRequestFn) {
  const primary = normalizeServerUrl(preferredUrl || DEFAULT_SERVER_URL);
  let lastNetworkErr = null;

  try {
    const response = await buildRequestFn(primary);
    return { serverUrl: primary, response };
  } catch (err) {
    lastNetworkErr = err;
  }

  // Primary URL threw a network error (e.g., Zen HTTPS-Only / VPN blocking LAN IP).
  // Probe reachable fallback candidates cleanly via /api/v1/ping.
  const candidates = buildCandidateServerUrls(primary).filter((c) => c !== primary);
  for (const cand of candidates) {
    if (!(await probeServerPing(cand))) continue;
    try {
      const response = await buildRequestFn(cand);
      await ext.storage.local.set({ serverUrl: cand });
      return { serverUrl: cand, response };
    } catch (err) {
      lastNetworkErr = err;
    }
  }

  const err = new Error(
    `Cannot reach Aaxion server at ${primary} (${lastNetworkErr?.message || "NetworkError"}). If using a VPN or HTTPS-Only in Zen, switch to http://127.0.0.1:8080 or https://aaxioncdn.codershubinc.com.`
  );
  err.code = "NETWORK_ERROR";
  throw err;
}

async function generateAccessToken(serverUrl, masterToken) {
  const cleanUrl = normalizeServerUrl(serverUrl);
  const cleanMaster = String(masterToken || "").trim();
  if (!cleanUrl) {
    const err = new Error("Server URL is required.");
    err.code = "CONFIG_MISSING";
    throw err;
  }
  if (!cleanMaster) {
    const err = new Error("Master Token is required to generate an access token.");
    err.code = "AUTH_REQUIRED";
    throw err;
  }

  const { serverUrl: activeUrl, response } = await fetchWithServerFallback(
    cleanUrl,
    (base) =>
      fetch(`${base}/api/v1/auth/token/generate`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${cleanMaster}`,
          "Content-Type": "application/json",
        },
      })
  );

  const rawText = await response.text();
  let json = {};
  try {
    json = rawText ? JSON.parse(rawText) : {};
  } catch (_) {
    // Non-JSON response
  }

  if (!response.ok) {
    const msg =
      json.error ||
      json.message ||
      `Token generation failed (HTTP ${response.status})`;
    const err = new Error(msg);
    err.code =
      response.status === 401 || response.status === 403
        ? "INVALID_MASTER_TOKEN"
        : "AUTH_ERROR";
    throw err;
  }

  const newToken = String(json.token || json.accessToken || "").trim();
  if (!newToken) {
    const err = new Error("Server returned success but no access token.");
    err.code = "AUTH_ERROR";
    throw err;
  }

  const now = Date.now();
  await ext.storage.local.set({
    serverUrl: activeUrl,
    masterToken: cleanMaster,
    accessToken: newToken,
    tokenUpdatedAt: now,
  });

  return {
    serverUrl: activeUrl,
    accessToken: newToken,
    tokenUpdatedAt: now,
  };
}

async function ensureAuth(forceRefresh = false) {
  const settings = await getSettings();
  if (!settings.serverUrl) {
    const err = new Error("Configure Aaxion Server URL in extension popup.");
    err.code = "CONFIG_MISSING";
    throw err;
  }

  if (!forceRefresh && settings.accessToken) {
    return settings;
  }

  if (!settings.masterToken) {
    const err = new Error(
      "Authentication required. Enter your Master Token in the Aaxion extension popup."
    );
    err.code = "AUTH_REQUIRED";
    throw err;
  }

  const refreshed = await generateAccessToken(
    settings.serverUrl,
    settings.masterToken
  );
  return {
    serverUrl: refreshed.serverUrl,
    masterToken: settings.masterToken,
    accessToken: refreshed.accessToken,
    tokenUpdatedAt: refreshed.tokenUpdatedAt,
  };
}

function showNotification(title, message) {
  try {
    ext.notifications.create({
      type: "basic",
      iconUrl: ext.runtime.getURL("icons/aaxion-128.png"),
      title,
      message,
    });
  } catch (_) {
    // Notifications optional
  }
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

function applyActionIcon() {
  try {
    ext.action?.setIcon?.({
      path: {
        16: "icons/aaxion-16.png",
        32: "icons/aaxion-32.png",
        48: "icons/aaxion-48.png",
        64: "icons/aaxion-64.png",
        128: "icons/aaxion-128.png",
      },
    });
  } catch (_) {}
}

ext.runtime.onInstalled.addListener(() => {
  initState();
  setupContextMenus();
  applyActionIcon();
});

ext.runtime.onStartup?.addListener(() => {
  initState();
  setupContextMenus();
  applyActionIcon();
});

setupContextMenus();
applyActionIcon();
initState();

ext.contextMenus?.onClicked.addListener((info, tab) => {
  if (info.menuItemId !== "aaxion-add-music") return;
  const targetUrl = info.linkUrl || info.pageUrl || tab?.url || "";
  if (targetUrl) {
    enqueueDownload(targetUrl, tab?.title || "");
  }
});

ext.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  (async () => {
    await initState();

    if (msg?.type === "ADD_MUSIC") {
      const item = await enqueueDownload(msg.url, msg.title);
      sendResponse({ ok: true, item });
      return;
    }

    if (msg?.type === "GET_STATE") {
      const settings = await getSettings();
      refreshLibraryCache(false);
      sendResponse({
        ok: true,
        settings: {
          serverUrl: settings.serverUrl,
          hasMasterToken: Boolean(settings.masterToken),
          hasAccessToken: Boolean(settings.accessToken),
          masterToken: settings.masterToken,
          tokenUpdatedAt: settings.tokenUpdatedAt,
        },
        downloads: getSortedDownloads(),
        library: {
          videoIds: libraryCache.videoIds,
          titleKeys: libraryCache.titleKeys,
        },
      });
      return;
    }

    if (msg?.type === "AUTO_DETECT_SERVER") {
      const current = await getSettings();
      const found = await findReachableServerUrl(
        msg.preferredUrl || current.serverUrl || DEFAULT_SERVER_URL
      );
      if (!found) {
        sendResponse({
          ok: false,
          error:
            "No reachable Aaxion server found on 127.0.0.1:8080, localhost:8080, 192.168.1.150:8080, or aaxioncdn.codershubinc.com.",
        });
        return;
      }
      await ext.storage.local.set({ serverUrl: found });
      sendResponse({ ok: true, serverUrl: found });
      return;
    }

    if (msg?.type === "SAVE_AUTH") {
      const serverUrl = normalizeServerUrl(msg.serverUrl || DEFAULT_SERVER_URL);
      const masterToken = String(msg.masterToken || "").trim();

      if (!serverUrl) {
        sendResponse({ ok: false, error: "Server URL is required." });
        return;
      }

      if (msg.generateToken !== false && masterToken) {
        const res = await generateAccessToken(serverUrl, masterToken);
        refreshLibraryCache(true);
        sendResponse({
          ok: true,
          serverUrl: res.serverUrl,
          hasMasterToken: true,
          hasAccessToken: true,
          tokenUpdatedAt: res.tokenUpdatedAt,
        });
        return;
      }

      await ext.storage.local.set({
        serverUrl,
        masterToken,
        ...(masterToken ? {} : { accessToken: "", tokenUpdatedAt: 0 }),
      });
      const current = await getSettings();
      sendResponse({
        ok: true,
        serverUrl: current.serverUrl,
        hasMasterToken: Boolean(current.masterToken),
        hasAccessToken: Boolean(current.accessToken),
        tokenUpdatedAt: current.tokenUpdatedAt,
      });
      return;
    }

    if (msg?.type === "REFRESH_TOKEN") {
      const res = await ensureAuth(true);
      sendResponse({
        ok: true,
        serverUrl: res.serverUrl,
        hasMasterToken: Boolean(res.masterToken),
        hasAccessToken: Boolean(res.accessToken),
        tokenUpdatedAt: res.tokenUpdatedAt,
      });
      return;
    }

    if (msg?.type === "CLEAR_COMPLETED") {
      for (const [id, item] of downloadsMap.entries()) {
        const active =
          item.status === "queued" ||
          item.status === "starting" ||
          item.status === "downloading";
        if (!active) {
          downloadsMap.delete(id);
        }
      }
      scheduleBroadcast(true);
      sendResponse({ ok: true, downloads: getSortedDownloads() });
      return;
    }

    if (msg?.type === "OPEN_POPUP") {
      try {
        if (ext.action?.openPopup) {
          await ext.action.openPopup();
          sendResponse({ ok: true });
          return;
        }
      } catch (_) {}
      sendResponse({ ok: false });
      return;
    }

    sendResponse({ ok: false, error: "Unknown message type" });
  })().catch((err) => {
    sendResponse({ ok: false, error: err?.message || String(err) });
  });

  return true;
});
