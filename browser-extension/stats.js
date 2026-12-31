const ext = typeof browser !== "undefined" ? browser : chrome;

const deviceBadge = document.getElementById("deviceBadge");
const serverBadge = document.getElementById("serverBadge");
const feedbackBanner = document.getElementById("feedbackBanner");

const kpiTotalTime = document.getElementById("kpiTotalTime");
const kpiTodayTime = document.getElementById("kpiTodayTime");
const kpiTotalPlays = document.getElementById("kpiTotalPlays");
const kpiTodayPlays = document.getElementById("kpiTodayPlays");
const kpiUniqueSongs = document.getElementById("kpiUniqueSongs");
const kpiUniqueArtists = document.getElementById("kpiUniqueArtists");
const kpiUnsynced = document.getElementById("kpiUnsynced");
const kpiTotalEvents = document.getElementById("kpiTotalEvents");

const dailyChart = document.getElementById("dailyChart");
const topArtistsList = document.getElementById("topArtistsList");
const topTracksGrid = document.getElementById("topTracksGrid");
const historyTbody = document.getElementById("historyTbody");

const searchInput = document.getElementById("searchInput");
const statusFilter = document.getElementById("statusFilter");
const refreshBtn = document.getElementById("refreshBtn");
const copyJsonBtn = document.getElementById("copyJsonBtn");
const downloadJsonBtn = document.getElementById("downloadJsonBtn");
const syncNowBtn = document.getElementById("syncNowBtn");
const clearStatsBtn = document.getElementById("clearStatsBtn");

let cachedEvents = [];
let cachedSyncPayload = null;
let cachedStats = null;
let libraryVideoIds = new Set();
let libraryTitleKeys = new Set();
const addingUrls = new Set();

function normalizeLibTitle(raw) {
  return String(raw || "")
    .trim()
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
}

function extractVideoId(rawUrl) {
  try {
    const u = new URL(rawUrl);
    const v = u.searchParams.get("v");
    if (v) return v.trim();
    const m = u.pathname.match(/\/(?:shorts|live)\/([^/?]+)/);
    return m ? m[1] : "";
  } catch (_) {
    return "";
  }
}

function isTrackOnServer(item) {
  if (!item) return false;
  if (Number(item.trackId || 0) > 0) return true;
  const vid = extractVideoId(item.rawPath || "");
  if (vid && libraryVideoIds.has(vid)) return true;
  const tk = normalizeLibTitle(item.title || "");
  if (tk && libraryTitleKeys.has(tk)) return true;
  return false;
}

function applyLibrarySnapshot(lib) {
  if (!lib) return;
  if (Array.isArray(lib.videoIds)) libraryVideoIds = new Set(lib.videoIds);
  if (Array.isArray(lib.titleKeys)) libraryTitleKeys = new Set(lib.titleKeys);
}

function makeServerActionEl(item) {
  if (isTrackOnServer(item)) {
    const badge = document.createElement("span");
    badge.className = "lib-ok-badge";
    badge.textContent = "✓ Added";
    badge.title = "Already in Aaxion server library";
    return badge;
  }
  const url = String(item?.rawPath || "").trim();
  const btn = document.createElement("button");
  btn.type = "button";
  btn.className = "lib-add-btn";
  if (!url) {
    btn.textContent = "No URL";
    btn.disabled = true;
    return btn;
  }
  const inFlight = addingUrls.has(url);
  btn.textContent = inFlight ? "Adding..." : "+ Add";
  btn.disabled = inFlight;
  btn.title = "Download & add this song to Aaxion Server";
  btn.addEventListener("click", async () => {
    addingUrls.add(url);
    btn.disabled = true;
    btn.textContent = "Adding...";
    try {
      const res = await ext.runtime.sendMessage({
        type: "ADD_MUSIC",
        url,
        title: item.title || "",
      });
      if (!res?.ok) {
        addingUrls.delete(url);
        showFeedback(res?.error || "Failed to queue song download", true);
        renderAll(cachedStats, cachedEvents, cachedSyncPayload);
        return;
      }
      showFeedback(`Queued "${item.title || "track"}" on Aaxion server.`, false);
    } catch (err) {
      addingUrls.delete(url);
      showFeedback(err?.message || "Failed to add song", true);
      renderAll(cachedStats, cachedEvents, cachedSyncPayload);
    }
  });
  return btn;
}

function formatDuration(ms) {
  const totalSec = Math.max(0, Math.round((Number(ms) || 0) / 1000));
  const hrs = Math.floor(totalSec / 3600);
  const mins = Math.floor((totalSec % 3600) / 60);
  const secs = totalSec % 60;
  if (hrs > 0) return `${hrs}h ${mins}m`;
  if (mins > 0) return `${mins}m ${secs}s`;
  return `${secs}s`;
}

function formatClockTime(epochMs) {
  if (!epochMs) return "";
  try {
    return new Date(epochMs).toLocaleString(undefined, {
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  } catch (_) {
    return "";
  }
}

function showFeedback(msg, isError = false) {
  if (!msg) {
    feedbackBanner.className = "feedback";
    feedbackBanner.textContent = "";
    return;
  }
  feedbackBanner.textContent = msg;
  feedbackBanner.className = `feedback visible ${isError ? "err" : "ok"}`;
}

function renderDailyChart(events) {
  const byDay = new Map();
  for (const ev of events) {
    if (!ev?.dateLocal) continue;
    const prev = byDay.get(ev.dateLocal) || { ms: 0, plays: 0 };
    prev.ms += Number(ev.listenedMs || 0);
    if (ev.countedPlay) prev.plays += Number(ev.playCountWeight || 1);
    byDay.set(ev.dateLocal, prev);
  }

  const days = Array.from(byDay.entries())
    .sort(([a], [b]) => a.localeCompare(b))
    .slice(-14);

  if (days.length === 0) {
    dailyChart.innerHTML = '<div class="empty" style="width:100%;">No daily activity yet.</div>';
    return;
  }

  const maxMs = Math.max(1, ...days.map(([, d]) => d.ms));
  dailyChart.innerHTML = "";
  for (const [dateStr, data] of days) {
    const col = document.createElement("div");
    col.className = "daily-col";
    col.title = `${dateStr}: ${formatDuration(data.ms)} (${data.plays} plays)`;

    const val = document.createElement("div");
    val.className = "daily-val";
    val.textContent = formatDuration(data.ms);

    const wrap = document.createElement("div");
    wrap.className = "daily-bar-wrap";
    const bar = document.createElement("div");
    bar.className = "daily-bar";
    bar.style.height = `${Math.max(5, Math.round((data.ms / maxMs) * 100))}%`;
    wrap.appendChild(bar);

    const lbl = document.createElement("div");
    lbl.className = "daily-lbl";
    lbl.textContent = dateStr.slice(5);

    col.append(val, wrap, lbl);
    dailyChart.appendChild(col);
  }
}

function renderTopArtists(events) {
  const map = new Map();
  for (const ev of events) {
    const list = Array.isArray(ev.artists) && ev.artists.length > 0 ? ev.artists : ["Unknown Artist"];
    for (const artist of list) {
      const name = String(artist || "").trim() || "Unknown Artist";
      const cur = map.get(name) || { name, ms: 0, plays: 0 };
      cur.ms += Number(ev.listenedMs || 0);
      if (ev.countedPlay) cur.plays += Number(ev.playCountWeight || 1);
      map.set(name, cur);
    }
  }

  const ranked = Array.from(map.values())
    .sort((a, b) => b.ms - a.ms)
    .slice(0, 7);

  if (ranked.length === 0) {
    topArtistsList.innerHTML = '<div class="empty">No artist stats recorded yet.</div>';
    return;
  }

  const maxMs = Math.max(1, ranked[0].ms);
  topArtistsList.innerHTML = "";
  for (const item of ranked) {
    const row = document.createElement("div");
    row.className = "rank-row";

    const top = document.createElement("div");
    top.className = "rank-top";
    const nameEl = document.createElement("span");
    nameEl.className = "rank-name";
    nameEl.textContent = item.name;
    const metaEl = document.createElement("span");
    metaEl.className = "rank-meta";
    metaEl.textContent = `${formatDuration(item.ms)} · ${item.plays} play${item.plays === 1 ? "" : "s"}`;
    top.append(nameEl, metaEl);

    const track = document.createElement("div");
    track.className = "bar-track";
    const fill = document.createElement("div");
    fill.className = "bar-fill";
    fill.style.width = `${Math.max(6, Math.round((item.ms / maxMs) * 100))}%`;
    track.appendChild(fill);

    row.append(top, track);
    topArtistsList.appendChild(row);
  }
  return map.size;
}

function renderTopTracks(events) {
  const map = new Map();
  for (const ev of events) {
    const key = ev.songKey || `${ev.title}::${(ev.artists || []).join(",")}`;
    const cur = map.get(key) || {
      songKey: ev.songKey || "",
      title: ev.title,
      artists: ev.artists || [],
      album: ev.album || "",
      artworkUrl: ev.artworkUrl || "",
      rawPath: ev.rawPath || "",
      ms: 0,
      plays: 0,
      trackId: ev.trackId || 0,
    };
    cur.ms += Number(ev.listenedMs || 0);
    if (ev.countedPlay) cur.plays += Number(ev.playCountWeight || 1);
    if (!cur.artworkUrl && ev.artworkUrl) cur.artworkUrl = ev.artworkUrl;
    if (!cur.rawPath && ev.rawPath) cur.rawPath = ev.rawPath;
    if (!cur.trackId && ev.trackId) cur.trackId = ev.trackId;
    map.set(key, cur);
  }

  const ranked = Array.from(map.values())
    .sort((a, b) => b.ms - a.ms)
    .slice(0, 12);

  if (ranked.length === 0) {
    topTracksGrid.innerHTML = '<div class="empty" style="grid-column:1/-1;">No tracks recorded yet.</div>';
    return 0;
  }

  topTracksGrid.innerHTML = "";
  for (const tr of ranked) {
    const card = document.createElement("div");
    card.className = "track-card";
    card.title = `songKey: ${tr.songKey}${tr.trackId ? ` | trackId: ${tr.trackId}` : ""}`;

    const img = document.createElement("img");
    img.className = "track-art";
    img.src = tr.artworkUrl || "icons/aaxion-48.png";
    img.alt = "";

    const body = document.createElement("div");
    body.className = "track-body";
    const tEl = document.createElement("div");
    tEl.className = "track-title";
    tEl.textContent = tr.title;
    const aEl = document.createElement("div");
    aEl.className = "track-artist";
    aEl.textContent = [tr.artists.join(", "), tr.album].filter(Boolean).join(" • ");
    const sEl = document.createElement("div");
    sEl.className = "track-stats";
    sEl.textContent = `${formatDuration(tr.ms)} · ${tr.plays} play${tr.plays === 1 ? "" : "s"}${tr.trackId ? ` · ID #${tr.trackId}` : ""}`;

    const actWrap = document.createElement("div");
    actWrap.style.marginTop = "6px";
    actWrap.appendChild(makeServerActionEl(tr));

    body.append(tEl, aEl, sEl, actWrap);
    card.append(img, body);
    topTracksGrid.appendChild(card);
  }
  return map.size;
}

function renderHistoryTable() {
  const q = searchInput.value.trim().toLowerCase();
  const mode = statusFilter.value;

  const filtered = cachedEvents.filter((ev) => {
    const eligible = Number(ev.listenedMs || 0) >= 30000;
    const isSynced = Boolean(ev.syncedAtMs) && (ev.updatedAtMs || 0) <= ev.syncedAtMs;
    if (mode === "counted" && !eligible) return false;
    if (mode === "pending" && (!eligible || isSynced)) return false;
    if (mode === "synced" && !isSynced) return false;
    if (mode === "skipped" && eligible) return false;
    if (!q) return true;
    const hay = [
      ev.title,
      ...(ev.artists || []),
      ev.album,
      ev.songKey,
      ev.eventId,
      ev.sourceApp,
    ]
      .join(" ")
      .toLowerCase();
    return hay.includes(q);
  });

  if (filtered.length === 0) {
    historyTbody.innerHTML = '<tr><td colspan="7" class="empty">No matching play sessions.</td></tr>';
    return;
  }

  historyTbody.innerHTML = "";
  for (const ev of filtered.slice(0, 150)) {
    const tr = document.createElement("tr");

    const tdTrack = document.createElement("td");
    const trackWrap = document.createElement("div");
    trackWrap.className = "cell-track";
    const img = document.createElement("img");
    img.className = "cell-art";
    img.src = ev.artworkUrl || "icons/aaxion-48.png";
    img.alt = "";

    const textDiv = document.createElement("div");
    const link = document.createElement("a");
    link.href = ev.rawPath || "#";
    link.target = "_blank";
    link.rel = "noreferrer";
    link.textContent = ev.title || "Track";
    const sub = document.createElement("div");
    sub.className = "cell-sub";
    sub.textContent = [...(ev.artists || []), ev.album].filter(Boolean).join(" • ");
    textDiv.append(link, sub);
    trackWrap.append(img, textDiv);
    tdTrack.appendChild(trackWrap);

    const tdSource = document.createElement("td");
    tdSource.textContent = ev.sourceApp || "YouTube Music";

    const tdDur = document.createElement("td");
    tdDur.textContent = ev.durationMs
      ? `${formatDuration(ev.listenedMs)} / ${formatDuration(ev.durationMs)}`
      : formatDuration(ev.listenedMs);

    const tdWhen = document.createElement("td");
    tdWhen.textContent = formatClockTime(ev.playedAtMs) || ev.dateLocal || "";

    const tdStatus = document.createElement("td");
    const eligible = Number(ev.listenedMs || 0) >= 30000;
    const isSynced = Boolean(ev.syncedAtMs) && (ev.updatedAtMs || 0) <= ev.syncedAtMs;
    const b1 = document.createElement("span");
    b1.className = `badge ${eligible ? "ok" : ""}`;
    b1.textContent = ev.completed ? "Completed" : eligible ? "Counted" : "<30s";
    const b2 = document.createElement("span");
    if (!eligible) {
      b2.className = "badge";
      b2.textContent = "Local only";
    } else {
      b2.className = `badge ${isSynced ? "blue" : "warn"}`;
      b2.textContent = isSynced ? "Synced" : "Pending";
    }
    tdStatus.append(b1, b2);
    tdStatus.title = `eventId: ${ev.eventId}\nsongKey: ${ev.songKey}`;

    const tdServer = document.createElement("td");
    tdServer.appendChild(makeServerActionEl(ev));

    const tdDel = document.createElement("td");
    const delBtn = document.createElement("button");
    delBtn.type = "button";
    delBtn.className = "icon-del-btn";
    delBtn.textContent = "×";
    delBtn.title = "Remove this session from stats";
    delBtn.addEventListener("click", async () => {
      const res = await ext.runtime.sendMessage({
        type: "DELETE_STATS_ITEM",
        eventId: ev.eventId,
      });
      if (res?.ok) {
        renderAll(res.stats, res.allEvents, res.syncPayload, res.serverUrl, res.library);
        showFeedback(`Removed session for "${ev.title}".`, false);
      }
    });
    tdDel.appendChild(delBtn);

    tr.append(tdTrack, tdSource, tdDur, tdWhen, tdStatus, tdServer, tdDel);
    historyTbody.appendChild(tr);
  }
}

function renderAll(stats, allEvents, syncPayload, serverUrl, library) {
  if (library) applyLibrarySnapshot(library);
  cachedStats = stats || {};
  cachedEvents = Array.isArray(allEvents)
    ? allEvents
    : Array.isArray(stats?.recentEvents)
    ? stats.recentEvents
    : [];
  cachedSyncPayload = syncPayload || null;

  if (stats?.device) {
    deviceBadge.textContent = `${stats.device.deviceName || "Browser"} · ${stats.device.deviceId || ""}`;
  }
  if (serverUrl) {
    serverBadge.textContent = `Server: ${serverUrl}`;
  }

  kpiTotalTime.textContent = formatDuration(stats?.totalListenMs || 0);
  kpiTodayTime.textContent = `Today: ${formatDuration(stats?.today?.totalListenMs || 0)}`;
  kpiTotalPlays.textContent = String(stats?.totalPlayCount || 0);
  kpiTodayPlays.textContent = `Today: ${stats?.today?.playCount || 0} plays`;
  kpiUnsynced.textContent = String(stats?.unsyncedCount || 0);
  kpiTotalEvents.textContent = `${cachedEvents.length} session(s) stored`;

  renderDailyChart(cachedEvents);
  const artistCount = renderTopArtists(cachedEvents) || 0;
  const songCount = renderTopTracks(cachedEvents) || 0;
  kpiUniqueSongs.textContent = String(songCount);
  kpiUniqueArtists.textContent = `${artistCount} artist${artistCount === 1 ? "" : "s"} tracked`;

  renderHistoryTable();
}

async function loadStats() {
  try {
    const res = await ext.runtime.sendMessage({ type: "GET_STATS" });
    if (!res?.ok) {
      showFeedback(res?.error || "Failed to load stats", true);
      return;
    }
    renderAll(res.stats, res.allEvents, res.syncPayload, res.serverUrl, res.library);
  } catch (err) {
    showFeedback(err?.message || "Failed to load stats", true);
  }
}

refreshBtn.addEventListener("click", loadStats);
searchInput.addEventListener("input", renderHistoryTable);
statusFilter.addEventListener("change", renderHistoryTable);

copyJsonBtn.addEventListener("click", async () => {
  showFeedback("");
  if (!cachedSyncPayload) await loadStats();
  try {
    await navigator.clipboard.writeText(JSON.stringify(cachedSyncPayload, null, 2));
    showFeedback(
      `Copied MusicStatsSyncRequest JSON (${cachedSyncPayload?.events?.length || 0} event(s)).`,
      false
    );
  } catch (err) {
    showFeedback(err?.message || "Failed to copy JSON", true);
  }
});

downloadJsonBtn.addEventListener("click", async () => {
  showFeedback("");
  if (!cachedSyncPayload) await loadStats();
  const blob = new Blob([JSON.stringify(cachedSyncPayload, null, 2)], {
    type: "application/json",
  });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = `aaxion-browser-stats-${new Date().toISOString().slice(0, 10)}.json`;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  showFeedback("Exported server-compatible stats JSON file.", false);
});

syncNowBtn.addEventListener("click", async () => {
  syncNowBtn.disabled = true;
  syncNowBtn.textContent = "Syncing...";
  showFeedback("");
  try {
    const res = await ext.runtime.sendMessage({ type: "SYNC_STATS_TO_SERVER" });
    if (!res?.ok) {
      showFeedback(res?.error || "Sync failed", true);
      return;
    }
    await loadStats();
    showFeedback(
      res.synced > 0
        ? `Synced ${res.synced} event(s)${res.artworksUploaded ? ` and ${res.artworksUploaded} artwork(s)` : ""} to Aaxion server.`
        : "All events are already synced.",
      false
    );
  } catch (err) {
    showFeedback(err?.message || "Sync failed", true);
  } finally {
    syncNowBtn.disabled = false;
    syncNowBtn.textContent = "Sync to Server";
  }
});

clearStatsBtn.addEventListener("click", async () => {
  if (!confirm("Clear all locally stored browser listening stats?")) return;
  const res = await ext.runtime.sendMessage({ type: "CLEAR_STATS" });
  if (res?.ok) {
    await loadStats();
    showFeedback("Local listening stats cleared.", false);
  }
});

ext.runtime.onMessage.addListener((msg) => {
  if (msg?.type === "STATS_UPDATED") {
    loadStats();
  } else if (msg?.type === "LIBRARY_UPDATED") {
    applyLibrarySnapshot(msg);
    addingUrls.clear();
    renderAll(cachedStats, cachedEvents, cachedSyncPayload);
  } else if (msg?.type === "DOWNLOADS_UPDATED") {
    const doneUrls = new Set(
      (msg.downloads || [])
        .filter((d) => d && d.status && !["queued", "starting", "downloading"].includes(d.status))
        .map((d) => String(d.url || "").trim())
    );
    let changed = false;
    for (const u of Array.from(addingUrls)) {
      if (doneUrls.has(u)) {
        addingUrls.delete(u);
        changed = true;
      }
    }
    if (changed) loadStats();
  }
});

loadStats();
