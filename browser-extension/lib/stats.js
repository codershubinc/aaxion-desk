function getSortedStatsEvents() {
  return Array.from(statsEventsMap.values())
    .sort((a, b) => (b.playedAtMs || 0) - (a.playedAtMs || 0))
    .slice(0, MAX_STATS_EVENTS);
}

async function persistStatsNow() {
  const sorted = getSortedStatsEvents();
  const keepIds = new Set(sorted.map((e) => e.eventId));
  for (const key of statsEventsMap.keys()) {
    if (!keepIds.has(key)) statsEventsMap.delete(key);
  }
  try {
    await ext.storage.local.set({ statsEvents: sorted });
  } catch (err) {
    console.warn("Failed to persist listening stats:", err);
  }
}

function scheduleStatsPersist(immediate = false) {
  if (immediate) {
    if (statsPersistTimer) {
      clearTimeout(statsPersistTimer);
      statsPersistTimer = null;
    }
    persistStatsNow();
    return;
  }
  if (statsPersistTimer) return;
  statsPersistTimer = setTimeout(() => {
    statsPersistTimer = null;
    persistStatsNow();
  }, 800);
}

function resolveLibraryTrackId(rawPath, title, artists) {
  const vid = extractVideoId(rawPath);
  if (vid && libraryCache.trackIdByVideoId?.[vid]) {
    return libraryCache.trackIdByVideoId[vid];
  }
  const normTitle = normalizeTitlePart(title);
  if (normTitle.length >= 3) {
    const firstArtist = normalizeTitlePart((artists && artists[0]) || "");
    if (firstArtist && libraryCache.trackIdByTitleKey?.[`${normTitle}::${firstArtist}`]) {
      return libraryCache.trackIdByTitleKey[`${normTitle}::${firstArtist}`];
    }
    if (libraryCache.trackIdByTitleKey?.[normTitle]) {
      return libraryCache.trackIdByTitleKey[normTitle];
    }
  }
  return 0;
}

function toServerStatsSyncEvent(ev) {
  return {
    eventId: ev.eventId,
    deviceId: ev.deviceId || statsDevice?.deviceId || "",
    songKey: ev.songKey,
    trackId: Number(ev.trackId || 0),
    rawPath: ev.rawPath || "",
    title: ev.title,
    artists: Array.isArray(ev.artists) && ev.artists.length > 0 ? ev.artists : ["Unknown Artist"],
    album: ev.album || "",
    sourceApp: ev.sourceApp || "YouTube Music",
    playedAtMs: Number(ev.playedAtMs || 0),
    dateLocal: ev.dateLocal || "",
    tzOffsetMin: Number(ev.tzOffsetMin || 0),
    listenedMs: Number(ev.listenedMs || 0),
    durationMs: Number(ev.durationMs || 0),
    countedPlay: Boolean(ev.countedPlay),
    playCountWeight: Number(ev.playCountWeight || 1),
    completed: Boolean(ev.completed),
    hasArtwork: Boolean(ev.hasArtwork || ev.artworkUrl),
    updatedAtMs: Number(ev.updatedAtMs || Date.now()),
  };
}

function isEligibleForServerSync(ev) {
  return Boolean(
    ev &&
      ev.eventId &&
      ev.title &&
      ev.songKey &&
      ev.sourceApp === "YouTube Music" &&
      Number(ev.listenedMs || 0) >= PLAY_COUNT_THRESHOLD_MS
  );
}

function buildServerSyncPayload(events = getSortedStatsEvents()) {
  const dev = statsDevice || {
    deviceId: "browser-ext-default",
    deviceName: "Zen Browser",
    platform: "browser",
  };
  return {
    deviceId: dev.deviceId,
    deviceName: dev.deviceName,
    platform: dev.platform,
    clientTimeMs: Date.now(),
    events: events.filter(isEligibleForServerSync).map(toServerStatsSyncEvent),
  };
}

function getStatsSummaryPayload() {
  const events = getSortedStatsEvents();
  const nowMs = Date.now();
  const tzOffsetMin = -new Date(nowMs).getTimezoneOffset();
  const todayDate = formatDateLocalWithOffset(nowMs, tzOffsetMin);

  let todayListenMs = 0;
  let todayPlayCount = 0;
  let totalListenMs = 0;
  let totalPlayCount = 0;
  let unsyncedCount = 0;

  for (const ev of events) {
    const ms = Number(ev.listenedMs || 0);
    const counted = Boolean(ev.countedPlay);
    const weight = Number(ev.playCountWeight || 1);
    totalListenMs += ms;
    if (counted) totalPlayCount += weight;
    if (ev.dateLocal === todayDate) {
      todayListenMs += ms;
      if (counted) todayPlayCount += weight;
    }
    if (isEligibleForServerSync(ev) && (!ev.syncedAtMs || (ev.updatedAtMs || 0) > ev.syncedAtMs)) {
      unsyncedCount += 1;
    }
  }

  return {
    device: statsDevice,
    today: {
      dateLocal: todayDate,
      playCount: todayPlayCount,
      totalListenMs: todayListenMs,
    },
    totalPlayCount,
    totalListenMs,
    eventCount: events.length,
    unsyncedCount,
    recentEvents: events.slice(0, 30),
  };
}

function broadcastStatsUpdated() {
  try {
    ext.runtime
      .sendMessage({
        type: "STATS_UPDATED",
        stats: getStatsSummaryPayload(),
      })
      .catch(() => {});
  } catch (_) {}
}

async function recordStatsHeartbeat(msg) {
  const title = String(msg?.title || "").trim();
  const sessionId = String(msg?.sessionId || "").trim();
  if (!title || !sessionId) return null;

  const incomingSource = String(msg?.sourceApp || "").trim();
  const incomingPath = String(msg?.rawPath || "").trim();
  if (
    (incomingSource && incomingSource !== "YouTube Music") ||
    (incomingPath && !incomingPath.includes("music.youtube.com"))
  ) {
    return null;
  }

  const eventId = sessionId.startsWith("evt_") ? sessionId : `evt_zen_${sessionId}`;
  const existing = statsEventsMap.get(eventId);
  const nowMs = Date.now();
  const deltaMs = Math.max(0, Math.min(10000, Math.round(Number(msg?.deltaMs) || 0)));

  const rawArtists = Array.isArray(msg?.artists)
    ? msg.artists
    : msg?.artist
    ? splitSongArtists(msg.artist)
    : existing?.artists || [];
  const artists = rawArtists.length > 0 ? rawArtists : ["Unknown Artist"];
  const album = String(msg?.album || existing?.album || "").trim();
  const rawPath = String(msg?.rawPath || existing?.rawPath || "").trim();
  const artworkUrl = String(msg?.artworkUrl || existing?.artworkUrl || "").trim();
  const sourceApp = String(msg?.sourceApp || existing?.sourceApp || "YouTube Music").trim();
  const durationMs = Math.max(
    existing?.durationMs || 0,
    Math.round(Number(msg?.durationMs) || 0)
  );
  const playedAtMs = existing?.playedAtMs || Number(msg?.playedAtMs) || nowMs;
  const tzOffsetMin =
    existing?.tzOffsetMin ?? -new Date(playedAtMs).getTimezoneOffset();
  const dateLocal =
    existing?.dateLocal || formatDateLocalWithOffset(playedAtMs, tzOffsetMin);

  const songKey =
    existing?.songKey || (await canonicalSongId(title, artists));
  const trackId =
    existing?.trackId || resolveLibraryTrackId(rawPath, title, artists);

  const rawListened = (existing?.listenedMs || 0) + deltaMs;
  const listenedMs = clampListenedMs(rawListened, durationMs);
  const countedPlay = Boolean(existing?.countedPlay) || listenedMs >= PLAY_COUNT_THRESHOLD_MS;
  const completed =
    Boolean(existing?.completed) ||
    (durationMs > 0 && listenedMs >= Math.floor(durationMs * 0.8));

  const nextEvent = {
    eventId,
    deviceId: statsDevice?.deviceId || "browser-ext-default",
    songKey,
    trackId,
    rawPath,
    title,
    artists,
    album,
    sourceApp,
    playedAtMs,
    dateLocal,
    tzOffsetMin,
    listenedMs,
    durationMs,
    countedPlay,
    playCountWeight: 1,
    completed,
    hasArtwork: Boolean(artworkUrl),
    artworkUrl,
    updatedAtMs: nowMs,
    syncedAtMs: deltaMs > 0 ? 0 : existing?.syncedAtMs || 0,
  };

  statsEventsMap.set(eventId, nextEvent);
  scheduleStatsPersist(Boolean(msg?.flush));
  broadcastStatsUpdated();
  sendLiveTickWs(nextEvent, msg?.playbackStatus || "Playing", msg?.positionMs || 0);
  return nextEvent;
}

async function syncStatsToServer() {
  const allEvents = getSortedStatsEvents();
  const pending = allEvents.filter(
    (e) =>
      isEligibleForServerSync(e) &&
      (!e.syncedAtMs || (e.updatedAtMs || 0) > e.syncedAtMs)
  );
  if (pending.length === 0) {
    return {
      ok: true,
      synced: 0,
      message: "No >=30s pending sessions to sync",
    };
  }

  let auth = await ensureAuth(false);
  const syncPayload = buildServerSyncPayload(pending);

  let result = await fetchWithServerFallback(auth.serverUrl, (base) =>
    fetch(`${base}/api/v1/music/stats/sync`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${auth.accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(syncPayload),
    })
  );
  if ((result.response.status === 401 || result.response.status === 403) && auth.masterToken) {
    auth = await ensureAuth(true);
    result = await fetchWithServerFallback(auth.serverUrl, (base) =>
      fetch(`${base}/api/v1/music/stats/sync`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${auth.accessToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify(syncPayload),
      })
    );
  }

  if (!result.response.ok) {
    const errText = await result.response.text();
    throw new Error(errText || `Stats sync failed (HTTP ${result.response.status})`);
  }

  const syncRes = await result.response.json();
  const syncedAtMs = Date.now();
  const ackedSet = new Set(Array.isArray(syncRes.ackedIds) ? syncRes.ackedIds : []);
  for (const ev of pending) {
    if (ackedSet.has(ev.eventId)) {
      ev.syncedAtMs = syncedAtMs;
      statsEventsMap.set(ev.eventId, ev);
    }
  }

  const missingArt = Array.isArray(syncRes.missingArtworkSongIds)
    ? syncRes.missingArtworkSongIds
    : [];
  let artworksUploaded = 0;
  for (const songId of missingArt.slice(0, 12)) {
    const ev = allEvents.find((e) => e.songKey === songId && e.artworkUrl);
    if (!ev) continue;
    try {
      const imgRes = await fetch(ev.artworkUrl);
      if (!imgRes.ok) continue;
      const buf = await imgRes.arrayBuffer();
      if (!buf || buf.byteLength === 0) continue;
      const upRes = await fetch(
        `${result.serverUrl}/api/v1/music/stats/artwork/${encodeURIComponent(songId)}`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${auth.accessToken}`,
            "Content-Type": imgRes.headers.get("content-type") || "image/jpeg",
          },
          body: buf,
        }
      );
      if (upRes.ok) artworksUploaded += 1;
    } catch (_) {}
  }

  scheduleStatsPersist(true);
  broadcastStatsUpdated();
  return {
    ok: true,
    synced: ackedSet.size,
    artworksUploaded,
    todaySummary: syncRes.todaySummary || null,
  };
}

