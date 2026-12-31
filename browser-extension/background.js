const ext = typeof browser !== "undefined" ? browser : chrome;

const DEFAULT_SERVER_URL = "http://127.0.0.1:8080";
const FALLBACK_SERVER_URLS = [
  "http://127.0.0.1:8080",
  "http://localhost:8080",
  "http://192.168.1.150:8080",
  "https://aaxioncdn.codershubinc.com",
];
const LIBRARY_TTL_MS = 45000;
const MAX_STATS_EVENTS = 500;
const PLAY_COUNT_THRESHOLD_MS = 30000;
const ARTIST_SPLIT_RE = /\s*(?:&|,|;|\/|×|\bfeat\b\.?|\bft\b\.?|\bvs\b\.?)\s*/i;

let libraryCache = {
  videoIds: [],
  titleKeys: [],
  trackIdByVideoId: {},
  trackIdByTitleKey: {},
  fetchedAt: 0,
};
let libraryFetchPromise = null;
let liveWs = null;
let liveWsStatus = "disconnected"; // "disconnected" | "connecting" | "connected" | "disabled"
let liveWsError = "";
let liveWsActiveUrl = "";
let liveWsConnectingAtMs = 0;
let liveWsPingTimer = null;
let liveWsReconnectTimer = null;
let liveWsBackoffMs = 3000;
let liveWsManualClose = false;
let liveWsInFlight = false;
let liveWsEpoch = 0;
let liveWsAttemptSeq = 0;
const LIVE_WS_STALE_CONNECTING_MS = 20000;
let autoSyncTimer = null;
let autoSyncInFlight = false;
let currentSyncIntervalMs = 0;

function normalizeSongTitle(raw) {
  return String(raw || "")
    .trim()
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
}

function splitSongArtists(raw) {
  const s = String(raw || "").trim();
  if (!s) return [];
  const parts = s.split(ARTIST_SPLIT_RE);
  const seen = new Set();
  const out = [];
  for (const p of parts) {
    const collapsed = p.trim().replace(/\s+/g, " ").trim();
    if (!collapsed || collapsed.toLowerCase() === "unknown artist") continue;
    const lower = collapsed.toLowerCase();
    if (!seen.has(lower)) {
      seen.add(lower);
      out.push(collapsed);
    }
  }
  return out;
}

function normalizeArtistsList(artists) {
  const list = Array.isArray(artists) ? artists : [artists];
  const seen = new Set();
  const norm = [];
  for (const entry of list) {
    for (const part of splitSongArtists(entry)) {
      const lower = part.toLowerCase().replace(/\s+/g, " ").trim();
      if (lower && !seen.has(lower)) {
        seen.add(lower);
        norm.push(lower);
      }
    }
  }
  norm.sort();
  return norm;
}

async function canonicalSongId(title, artists) {
  const normTitle = normalizeSongTitle(title);
  const normArtists = normalizeArtistsList(artists).join(",");
  const bytes = new TextEncoder().encode(`${normTitle}|${normArtists}`);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest).slice(0, 16))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function clampListenedMs(listenedMs, durationMs) {
  const val = Math.max(0, Math.round(Number(listenedMs) || 0));
  const dur = Math.max(0, Math.round(Number(durationMs) || 0));
  let maxMs = 15 * 60 * 1000;
  if (dur > 0) {
    const candidate = Math.floor((dur * 3) / 2);
    maxMs = candidate > 10 * 60 * 1000 ? candidate : 10 * 60 * 1000;
  }
  return Math.min(val, maxMs);
}

function formatDateLocalWithOffset(epochMs, tzOffsetMin) {
  const d = new Date(epochMs + tzOffsetMin * 60 * 1000);
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, "0");
  const day = String(d.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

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
const MAX_EXT_LOGS = 400;
const STORAGE_KEYS = [
  "serverUrl",
  "masterToken",
  "accessToken",
  "authMode",
  "tokenScopes",
  "pairedUsername",
  "pairedLabel",
  "tokenUpdatedAt",
  "recentDownloads",
  "statsDevice",
  "statsEvents",
  "extLogs",
];

let extLogs = [];
let logsPersistTimer = null;

function redactUrlSecrets(raw) {
  return String(raw || "").replace(/([?&](?:tkn|token)=)[^&]+/gi, "$1<redacted>");
}

function scheduleLogsPersist(immediate = false) {
  const flush = () => {
    logsPersistTimer = null;
    ext.storage.local.set({ extLogs: extLogs.slice(-MAX_EXT_LOGS) }).catch(() => {});
  };
  if (immediate) {
    if (logsPersistTimer) {
      clearTimeout(logsPersistTimer);
      logsPersistTimer = null;
    }
    flush();
    return;
  }
  if (logsPersistTimer) return;
  logsPersistTimer = setTimeout(flush, 600);
}

function addExtLog(level, source, message, detail = "") {
  const normLevel = level === "error" || level === "warn" ? level : "info";
  const entry = {
    ts: Date.now(),
    level: normLevel,
    source: String(source || "Runtime"),
    message: redactUrlSecrets(message),
    detail: redactUrlSecrets(detail),
  };
  extLogs.push(entry);
  if (extLogs.length > MAX_EXT_LOGS) {
    extLogs = extLogs.slice(-MAX_EXT_LOGS);
  }
  try {
    const fn = normLevel === "error" ? console.error : normLevel === "warn" ? console.warn : console.info;
    fn(`[Aaxion/${entry.source}]`, entry.message, entry.detail || "");
  } catch (_) {}
  scheduleLogsPersist(normLevel === "error");
  try {
    ext.runtime.sendMessage({ type: "LOGS_UPDATED", entry, count: extLogs.length }).catch(() => {});
  } catch (_) {}
}

if (typeof self !== "undefined" && self.addEventListener) {
  self.addEventListener("error", (ev) => {
    addExtLog("error", "Runtime", ev?.message || "Uncaught background error", `${ev?.filename || ""}:${ev?.lineno || 0}`);
  });
  self.addEventListener("unhandledrejection", (ev) => {
    const reason = ev?.reason;
    addExtLog("error", "Runtime", reason?.message || String(reason || "Unhandled rejection"), reason?.stack || "");
  });
}

let activePairing = null;
let pairPollTimer = null;

const downloadsMap = new Map();
const statsEventsMap = new Map();
let statsDevice = null;
let initialized = false;
let broadcastTimer = null;
let statsPersistTimer = null;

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

    if (data.statsDevice && data.statsDevice.deviceId) {
      statsDevice = data.statsDevice;
    } else {
      const randId =
        typeof crypto !== "undefined" && crypto.randomUUID
          ? crypto.randomUUID().slice(0, 12)
          : Math.random().toString(36).slice(2, 14);
      const isZen =
        typeof navigator !== "undefined" &&
        /zen/i.test(navigator.userAgent || "");
      statsDevice = {
        deviceId: `browser-ext-${randId}`,
        deviceName: isZen ? "Zen Browser" : "Firefox Extension",
        platform: "browser",
      };
      await ext.storage.local.set({ statsDevice });
    }

    if (Array.isArray(data.statsEvents)) {
      for (const ev of data.statsEvents) {
        if (ev && ev.eventId) {
          statsEventsMap.set(ev.eventId, ev);
        }
      }
    }
    if (Array.isArray(data.extLogs)) {
      extLogs = data.extLogs.slice(-MAX_EXT_LOGS);
    }
    const grantedOrigins = await getGrantedOrigins();
    const hasWsPerm = grantedOrigins.includes("ws://*/*") || grantedOrigins.includes("<all_urls>");
    addExtLog(
      hasWsPerm ? "info" : "warn",
      "Runtime",
      `Extension v${ext.runtime.getManifest?.()?.version || "?"} booted`,
      `serverUrl=${data.serverUrl || DEFAULT_SERVER_URL} authMode=${data.authMode || "none"} hasAccess=${Boolean(data.accessToken)} wsPerm=${hasWsPerm} origins=${grantedOrigins.join(",") || "none"}`
    );
  } catch (err) {
    console.warn("Failed to restore Aaxion extension state:", err);
    addExtLog("error", "Runtime", "Failed to restore extension state", err?.message || String(err));
  }
  configureSyncAndWs();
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

async function getSettings() {
  const data = await ext.storage.local.get([
    "serverUrl",
    "masterToken",
    "accessToken",
    "authMode",
    "tokenScopes",
    "pairedUsername",
    "pairedLabel",
    "tokenUpdatedAt",
    "enableLiveWs",
    "autoSyncEnabled",
    "autoSyncIntervalSec",
  ]);
  const serverUrl = normalizeServerUrl(data.serverUrl || DEFAULT_SERVER_URL);
  const masterToken = String(data.masterToken || "").trim();
  const accessToken = String(data.accessToken || "").trim();
  const authMode = String(data.authMode || (masterToken ? "master" : accessToken ? "extension" : "")).trim();
  const rawInterval = Number(data.autoSyncIntervalSec);
  const autoSyncIntervalSec = Number.isFinite(rawInterval) && rawInterval >= 15
    ? Math.min(3600, Math.round(rawInterval))
    : 30;
  return {
    serverUrl,
    masterToken,
    accessToken,
    authMode,
    tokenScopes: Array.isArray(data.tokenScopes) ? data.tokenScopes : [],
    pairedUsername: String(data.pairedUsername || "").trim(),
    pairedLabel: String(data.pairedLabel || "").trim(),
    tokenUpdatedAt: data.tokenUpdatedAt || 0,
    enableLiveWs: data.enableLiveWs !== false,
    autoSyncEnabled: data.autoSyncEnabled !== false,
    autoSyncIntervalSec,
  };
}

function getWsStatusPayload() {
  return {
    status: liveWsStatus,
    error: liveWsError,
    url: liveWsActiveUrl,
  };
}

function broadcastWsStatus() {
  try {
    ext.runtime.sendMessage({ type: "WS_STATUS_UPDATED", ws: getWsStatusPayload() }).catch(() => {});
  } catch (_) {}
}

function setWsStatus(next, errMsg = undefined) {
  let changed = liveWsStatus !== next;
  liveWsStatus = next;
  if (errMsg !== undefined && liveWsError !== errMsg) {
    liveWsError = errMsg;
    changed = true;
  }
  if (changed) {
    broadcastWsStatus();
  }
}

function stopLiveWsPing() {
  if (liveWsPingTimer) {
    clearInterval(liveWsPingTimer);
    liveWsPingTimer = null;
  }
}

async function getGrantedOrigins() {
  try {
    if (ext.permissions?.getAll) {
      const perms = await ext.permissions.getAll();
      return Array.isArray(perms?.origins) ? perms.origins : [];
    }
  } catch (_) {}
  return [];
}

function detachAndCloseSocket(sock) {
  if (!sock) return;
  sock.onopen = null;
  sock.onmessage = null;
  sock.onerror = null;
  sock.onclose = null;
  try {
    sock.close();
  } catch (_) {}
}

function clearLiveWsReconnectTimer() {
  if (liveWsReconnectTimer) {
    clearTimeout(liveWsReconnectTimer);
    liveWsReconnectTimer = null;
  }
}

function scheduleLiveWsReconnect(delayMs) {
  clearLiveWsReconnectTimer();
  const wait = Math.max(1000, Math.min(30000, delayMs || liveWsBackoffMs));
  liveWsReconnectTimer = setTimeout(() => {
    liveWsReconnectTimer = null;
    ensureLiveWsConnected(true).catch(() => {});
  }, wait);
}

function stopLiveWs(markDisabled = false) {
  liveWsEpoch += 1;
  liveWsManualClose = true;
  liveWsInFlight = false;
  stopLiveWsPing();
  clearLiveWsReconnectTimer();
  if (liveWs) {
    const old = liveWs;
    liveWs = null;
    detachAndCloseSocket(old);
  }
  liveWsConnectingAtMs = 0;
  setWsStatus(markDisabled ? "disabled" : "disconnected", markDisabled ? "" : undefined);
}

function buildLiveWsUrl(baseUrl, accessToken) {
  const clean = normalizeServerUrl(baseUrl);
  const wsBase = clean.replace(/^https:/i, "wss:").replace(/^http:/i, "ws:");
  const devId = encodeURIComponent(statsDevice?.deviceId || "browser-ext-default");
  const devName = encodeURIComponent(statsDevice?.deviceName || "Zen Browser");
  return `${wsBase}/api/v1/music/stats/ws?tkn=${encodeURIComponent(accessToken)}&deviceId=${devId}&deviceName=${devName}&platform=browser`;
}

async function ensureLiveWsConnected(forceProbe = false) {
  if (liveWsInFlight) return;
  if (liveWs) {
    if (liveWs.readyState === WebSocket.OPEN) {
      return;
    }
    if (liveWs.readyState === WebSocket.CONNECTING) {
      const ageMs = Date.now() - liveWsConnectingAtMs;
      if (liveWsConnectingAtMs > 0 && ageMs < LIVE_WS_STALE_CONNECTING_MS) {
        return;
      }
      const stale = liveWs;
      liveWs = null;
      liveWsConnectingAtMs = 0;
      detachAndCloseSocket(stale);
      addExtLog("warn", "WS", `Aborted stale CONNECTING socket after ${ageMs}ms`);
    }
  }

  liveWsInFlight = true;
  const myEpoch = liveWsEpoch;
  try {
    const settings = await getSettings();
    if (myEpoch !== liveWsEpoch) return;
    if (!settings.enableLiveWs) {
      stopLiveWs(true);
      return;
    }
    if (!settings.serverUrl || (!settings.accessToken && !settings.masterToken)) {
      stopLiveWs(false);
      setWsStatus("disconnected", "Sign in to connect Live WS");
      return;
    }

    let auth = settings;
    if (!auth.accessToken && auth.masterToken) {
      try {
        auth = await ensureAuth(false);
      } catch (err) {
        if (myEpoch !== liveWsEpoch) return;
        setWsStatus("disconnected", err?.message || "Auth refresh failed");
        return;
      }
    }
    if (myEpoch !== liveWsEpoch) return;
    if (!auth.accessToken) {
      setWsStatus("disconnected", "Missing access token");
      return;
    }

    let targetBaseUrl = auth.serverUrl;
    if (forceProbe || liveWsError) {
      try {
        const reachable = await findReachableServerUrl(auth.serverUrl);
        if (reachable) {
          targetBaseUrl = reachable;
        }
      } catch (_) {}
    }
    if (myEpoch !== liveWsEpoch) return;

    const attemptId = ++liveWsAttemptSeq;
    const wsUrl = buildLiveWsUrl(targetBaseUrl, auth.accessToken);
    const startedAt = Date.now();
    let opened = false;
    let loggedFirstFrame = false;

    clearLiveWsReconnectTimer();
    if (liveWs) {
      const old = liveWs;
      liveWs = null;
      detachAndCloseSocket(old);
    }

    liveWsActiveUrl = targetBaseUrl;
    liveWsManualClose = false;
    liveWsConnectingAtMs = startedAt;
    setWsStatus("connecting", "");
    addExtLog("info", "WS", `[#${attemptId}] Connecting to ${targetBaseUrl}`, redactUrlSecrets(wsUrl));
    try {
      const ws = new WebSocket(wsUrl);
      liveWs = ws;
      ws.onopen = () => {
        if (liveWs !== ws) return;
        opened = true;
        liveWsBackoffMs = 3000;
        liveWsConnectingAtMs = 0;
        setWsStatus("connected", "");
        addExtLog("info", "WS", `[#${attemptId}] Connected live to ${targetBaseUrl} (${Date.now() - startedAt}ms)`);
        stopLiveWsPing();
        liveWsPingTimer = setInterval(() => {
          if (liveWs === ws && ws.readyState === WebSocket.OPEN) {
            try { ws.send(JSON.stringify({ type: "PING" })); } catch (_) {}
          }
        }, 20000);
        try { ws.send(JSON.stringify({ type: "PING" })); } catch (_) {}
      };
      ws.onmessage = (ev) => {
        if (liveWs !== ws || loggedFirstFrame) return;
        loggedFirstFrame = true;
        let frameType = "raw";
        try {
          const parsed = JSON.parse(String(ev?.data || ""));
          if (parsed?.type) frameType = parsed.type;
        } catch (_) {}
        const byteLen = typeof ev?.data === "string" ? ev.data.length : 0;
        addExtLog("info", "WS", `[#${attemptId}] First frame received: ${frameType} (${byteLen} chars)`);
      };
      ws.onclose = (ev) => {
        if (liveWs !== ws) return;
        stopLiveWsPing();
        liveWs = null;
        liveWsConnectingAtMs = 0;
        if (liveWsManualClose) return;
        const elapsed = Date.now() - startedAt;
        const reason = ev?.reason ? ` (${ev.reason})` : "";
        const errText = `Closed code ${ev?.code ?? 0}${reason} on ${targetBaseUrl}`;
        const wait = liveWsBackoffMs;
        liveWsBackoffMs = Math.min(30000, liveWsBackoffMs * 2);
        addExtLog(
          "warn",
          "WS",
          `[#${attemptId}] ${errText}`,
          `opened=${opened} elapsed=${elapsed}ms wasClean=${Boolean(ev?.wasClean)} retryIn=${wait}ms`
        );
        setWsStatus("disconnected", errText);
        scheduleLiveWsReconnect(wait);
      };
      ws.onerror = () => {
        if (liveWs !== ws) return;
        const elapsed = Date.now() - startedAt;
        const errText = `Cannot reach WS at ${targetBaseUrl}`;
        addExtLog(
          "error",
          "WS",
          `[#${attemptId}] ${errText}`,
          `opened=${opened} readyState=${ws.readyState} elapsed=${elapsed}ms url=${redactUrlSecrets(wsUrl)}`
        );
        setWsStatus("disconnected", errText);
      };
    } catch (err) {
      liveWsConnectingAtMs = 0;
      const errText = err?.message || `Failed to open WS (${targetBaseUrl})`;
      addExtLog("error", "WS", `[#${attemptId}] ${errText}`, err?.stack || redactUrlSecrets(wsUrl));
      setWsStatus("disconnected", errText);
      scheduleLiveWsReconnect(liveWsBackoffMs);
      liveWsBackoffMs = Math.min(30000, liveWsBackoffMs * 2);
    }
  } finally {
    if (myEpoch === liveWsEpoch) {
      liveWsInFlight = false;
    }
  }
}

async function runWsDiagnosticProbe() {
  const settings = await getSettings();
  const grantedOrigins = await getGrantedOrigins();
  const hasWsPerm = grantedOrigins.includes("ws://*/*") || grantedOrigins.includes("<all_urls>");
  const hasWssPerm = grantedOrigins.includes("wss://*/*") || grantedOrigins.includes("<all_urls>");
  const candidates = buildCandidateServerUrls(settings.serverUrl).slice(0, 3);
  const results = [];

  let accessToken = settings.accessToken;
  if (!accessToken && settings.masterToken) {
    try {
      const auth = await ensureAuth(false);
      accessToken = auth.accessToken;
    } catch (err) {
      addExtLog("error", "Diag", "Auth refresh failed during WS probe", err?.message || String(err));
    }
  }

  for (const base of candidates) {
    const pingStart = Date.now();
    let pingOk = false;
    let pingDetail = "";
    try {
      const ctrl = new AbortController();
      const t = setTimeout(() => ctrl.abort(), 3000);
      const r = await fetch(`${base}/api/v1/ping`, { cache: "no-store", signal: ctrl.signal });
      clearTimeout(t);
      pingOk = r.ok;
      pingDetail = `HTTP ${r.status} (${Date.now() - pingStart}ms)`;
    } catch (err) {
      pingDetail = `${err?.name || "ERR"}: ${err?.message || String(err)} (${Date.now() - pingStart}ms)`;
    }

    let wsResult = { ok: false, detail: "skipped (no token)" };
    if (accessToken) {
      const wsUrl = buildLiveWsUrl(base, accessToken);
      wsResult = await new Promise((resolve) => {
        const t0 = Date.now();
        let done = false;
        let sock = null;
        const finish = (ok, detail) => {
          if (done) return;
          done = true;
          clearTimeout(timer);
          detachAndCloseSocket(sock);
          resolve({ ok, detail });
        };
        const timer = setTimeout(() => {
          finish(false, `timeout after ${Date.now() - t0}ms (readyState=${sock ? sock.readyState : -1})`);
        }, 5000);
        try {
          sock = new WebSocket(wsUrl);
          sock.onopen = () => {
            try { sock.send(JSON.stringify({ type: "PING" })); } catch (_) {}
          };
          sock.onmessage = (ev) => {
            let ftype = "frame";
            try { ftype = JSON.parse(String(ev?.data || ""))?.type || "frame"; } catch (_) {}
            finish(true, `open + ${ftype} in ${Date.now() - t0}ms`);
          };
          sock.onerror = () => {
            finish(false, `onerror readyState=${sock.readyState} after ${Date.now() - t0}ms`);
          };
          sock.onclose = (ev) => {
            finish(false, `close code=${ev?.code ?? 0} wasClean=${Boolean(ev?.wasClean)} after ${Date.now() - t0}ms`);
          };
        } catch (err) {
          finish(false, `throw ${err?.message || String(err)}`);
        }
      });
    }

    const line = `${base} | ping=${pingOk ? "OK" : "FAIL"} (${pingDetail}) | ws=${wsResult.ok ? "OK" : "FAIL"} (${wsResult.detail})`;
    addExtLog(wsResult.ok ? "info" : "warn", "Diag", `Probe ${base}`, line);
    results.push({ base, pingOk, pingDetail, wsOk: wsResult.ok, wsDetail: wsResult.detail });
  }

  return { hasWsPerm, hasWssPerm, grantedOrigins, results };
}

function sendLiveTickWs(event, playbackStatus = "Playing", positionMs = 0) {
  if (!event) return;
  if (!liveWs || liveWs.readyState !== WebSocket.OPEN) {
    ensureLiveWsConnected().catch(() => {});
    return;
  }
  try {
    liveWs.send(
      JSON.stringify({
        type: "LIVE_TICK",
        sessionId: event.eventId,
        songKey: event.songKey,
        playbackStatus: String(playbackStatus || "Playing"),
        title: event.title,
        artists: event.artists || [],
        album: event.album || "",
        trackId: event.trackId || 0,
        positionMs: Math.max(0, Math.round(Number(positionMs) || 0)),
        durationMs: event.durationMs || 0,
        listenedMs: event.listenedMs || 0,
        sourceApp: event.sourceApp || "YouTube Music",
      })
    );
  } catch (_) {}
}

async function runAutoSyncTick() {
  if (autoSyncInFlight) return;
  const settings = await getSettings();
  if (!settings.autoSyncEnabled) return;
  if (!settings.accessToken && !settings.masterToken) return;
  const hasPending = getSortedStatsEvents().some(
    (e) =>
      isEligibleForServerSync(e) &&
      (!e.syncedAtMs || (e.updatedAtMs || 0) > e.syncedAtMs)
  );
  if (!hasPending) return;
  autoSyncInFlight = true;
  try {
    await syncStatsToServer();
  } catch (err) {
    addExtLog("warn", "Sync", "Auto-sync failed", err?.message || String(err));
  } finally {
    autoSyncInFlight = false;
  }
}

async function configureSyncAndWs() {
  const settings = await getSettings();
  if (settings.enableLiveWs) {
    ensureLiveWsConnected().catch(() => {});
  } else {
    stopLiveWs(true);
  }

  const nextMs = settings.autoSyncEnabled
    ? Math.max(15000, settings.autoSyncIntervalSec * 1000)
    : 0;
  if (nextMs !== currentSyncIntervalMs) {
    if (autoSyncTimer) {
      clearInterval(autoSyncTimer);
      autoSyncTimer = null;
    }
    currentSyncIntervalMs = nextMs;
    if (nextMs > 0) {
      autoSyncTimer = setInterval(() => {
        runAutoSyncTick().catch(() => {});
      }, nextMs);
    }
  }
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
    authMode: "master",
    tokenScopes: [],
    pairedUsername: "",
    pairedLabel: "",
    tokenUpdatedAt: now,
  });

  return {
    serverUrl: activeUrl,
    accessToken: newToken,
    tokenUpdatedAt: now,
  };
}

function stopPairingPoll() {
  if (pairPollTimer) {
    clearInterval(pairPollTimer);
    pairPollTimer = null;
  }
}

function broadcastPairingState(extra = {}) {
  ext.runtime
    .sendMessage({
      type: "PAIRING_UPDATED",
      pairing: activePairing
        ? {
            status: activePairing.status,
            approveUrl: activePairing.approveUrl,
            expiresAtMs: activePairing.expiresAtMs,
            serverUrl: activePairing.serverUrl,
            error: activePairing.error || "",
          }
        : null,
      ...extra,
    })
    .catch(() => {});
}

async function startBrowserPairing(serverUrl) {
  const cleanUrl = normalizeServerUrl(serverUrl || DEFAULT_SERVER_URL);
  if (!cleanUrl) {
    throw new Error("Server URL is required.");
  }
  stopPairingPoll();

  const { serverUrl: activeUrl, response } = await fetchWithServerFallback(
    cleanUrl,
    (base) =>
      fetch(`${base}/api/v1/auth/pair/start`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          label: "Zen Browser Extension",
          clientType: "browser_extension",
          scopes: ["READ_MEDIA", "WRITE_MEDIA", "READ_STATS", "WRITE_STATS"],
        }),
      })
  );

  const data = await response.json().catch(() => ({}));
  if (!response.ok || !data.pollToken || !data.approveUrl) {
    throw new Error(data.error || data.message || `Pairing failed (HTTP ${response.status})`);
  }

  activePairing = {
    serverUrl: activeUrl,
    pollToken: data.pollToken,
    approveUrl: data.approveUrl,
    expiresAtMs: data.expiresAtMs || Date.now() + 5 * 60 * 1000,
    status: "pending",
    error: "",
  };

  await ext.storage.local.set({ serverUrl: activeUrl });
  broadcastPairingState();

  const pollInterval = Math.max(1500, Number(data.pollIntervalMs) || 2000);
  pairPollTimer = setInterval(async () => {
    if (!activePairing || activePairing.status !== "pending") {
      stopPairingPoll();
      return;
    }
    if (Date.now() > activePairing.expiresAtMs) {
      activePairing.status = "expired";
      activePairing.error = "Pairing link expired. Start again.";
      stopPairingPoll();
      broadcastPairingState();
      return;
    }
    try {
      const pollRes = await fetch(
        `${activePairing.serverUrl}/api/v1/auth/pair/status?pollToken=${encodeURIComponent(activePairing.pollToken)}`
      );
      const pData = await pollRes.json().catch(() => ({}));
      if (!pollRes.ok) {
        if (pollRes.status === 404) {
          activePairing.status = "expired";
          activePairing.error = "Pairing link no longer exists.";
          stopPairingPoll();
          broadcastPairingState();
        }
        return;
      }
      if (pData.status === "approved" && pData.token) {
        const pairedUrl = activePairing.serverUrl;
        const now = Date.now();
        stopPairingPoll();
        activePairing = null;
        await ext.storage.local.set({
          serverUrl: pairedUrl,
          masterToken: "",
          accessToken: pData.token,
          authMode: "extension",
          tokenScopes: Array.isArray(pData.scopes) ? pData.scopes : [],
          pairedUsername: String(pData.username || "").trim(),
          pairedLabel: String(pData.label || "Zen Browser Extension").trim(),
          tokenUpdatedAt: now,
        });
        refreshLibraryCache(true);
        configureSyncAndWs();
        showNotification(
          "Aaxion Music Connected",
          pData.username
            ? `Paired as @${pData.username} with scoped extension permissions.`
            : "Paired with scoped extension permissions."
        );
        broadcastPairingState({ connected: true });
      } else if (pData.status === "denied" || pData.status === "expired" || pData.status === "consumed") {
        activePairing.status = pData.status;
        activePairing.error =
          pData.status === "denied"
            ? "Connection denied in browser."
            : "Pairing link expired or already used.";
        stopPairingPoll();
        broadcastPairingState();
      }
    } catch (_) {
      // Transient network error; keep polling until timeout.
    }
  }, pollInterval);

  if (ext.tabs?.create) {
    await ext.tabs.create({ url: data.approveUrl });
  }
  return {
    serverUrl: activeUrl,
    approveUrl: data.approveUrl,
    expiresAtMs: activePairing.expiresAtMs,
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
      settings.authMode === "extension"
        ? "Extension API key expired or was revoked. Click 'Connect via Browser' to reconnect."
        : "Authentication required. Click 'Connect via Browser' in the Aaxion extension popup."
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
      if (settings.enableLiveWs && (settings.accessToken || settings.masterToken) && liveWsStatus === "disconnected") {
        liveWsBackoffMs = 3000;
        ensureLiveWsConnected(false).catch(() => {});
      }
      sendResponse({
        ok: true,
        settings: {
          serverUrl: settings.serverUrl,
          hasMasterToken: Boolean(settings.masterToken),
          hasAccessToken: Boolean(settings.accessToken),
          masterToken: settings.masterToken,
          authMode: settings.authMode,
          tokenScopes: settings.tokenScopes,
          pairedUsername: settings.pairedUsername,
          pairedLabel: settings.pairedLabel,
          tokenUpdatedAt: settings.tokenUpdatedAt,
          enableLiveWs: settings.enableLiveWs,
          autoSyncEnabled: settings.autoSyncEnabled,
          autoSyncIntervalSec: settings.autoSyncIntervalSec,
        },
        ws: getWsStatusPayload(),
        pairing: activePairing
          ? {
              status: activePairing.status,
              approveUrl: activePairing.approveUrl,
              expiresAtMs: activePairing.expiresAtMs,
              serverUrl: activePairing.serverUrl,
              error: activePairing.error || "",
            }
          : null,
        downloads: getSortedDownloads(),
        library: {
          videoIds: libraryCache.videoIds,
          titleKeys: libraryCache.titleKeys,
        },
      });
      return;
    }

    if (msg?.type === "START_PAIRING") {
      const current = await getSettings();
      const res = await startBrowserPairing(
        msg.serverUrl || current.serverUrl || DEFAULT_SERVER_URL
      );
      sendResponse({ ok: true, ...res });
      return;
    }

    if (msg?.type === "CANCEL_PAIRING") {
      stopPairingPoll();
      activePairing = null;
      broadcastPairingState();
      sendResponse({ ok: true });
      return;
    }

    if (msg?.type === "RECONNECT_WS") {
      liveWsBackoffMs = 3000;
      liveWsError = "";
      stopLiveWs(false);
      await ensureLiveWsConnected(true);
      sendResponse({ ok: true, ws: getWsStatusPayload() });
      return;
    }

    if (msg?.type === "SAVE_SYNC_SETTINGS") {
      const enableLiveWs = Boolean(msg.enableLiveWs);
      const autoSyncEnabled = Boolean(msg.autoSyncEnabled);
      const rawSec = Number(msg.autoSyncIntervalSec);
      const autoSyncIntervalSec = Number.isFinite(rawSec) && rawSec >= 15
        ? Math.min(3600, Math.round(rawSec))
        : 30;
      await ext.storage.local.set({ enableLiveWs, autoSyncEnabled, autoSyncIntervalSec });
      liveWsBackoffMs = 3000;
      await configureSyncAndWs();
      sendResponse({ ok: true, ws: getWsStatusPayload() });
      return;
    }

    if (msg?.type === "DISCONNECT_AUTH") {
      stopPairingPoll();
      stopLiveWs(false);
      activePairing = null;
      await ext.storage.local.set({
        masterToken: "",
        accessToken: "",
        authMode: "",
        tokenScopes: [],
        pairedUsername: "",
        pairedLabel: "",
        tokenUpdatedAt: 0,
      });
      broadcastPairingState();
      sendResponse({ ok: true });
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
        configureSyncAndWs();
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

    if (msg?.type === "STATS_HEARTBEAT") {
      const ev = await recordStatsHeartbeat(msg);
      sendResponse({ ok: true, event: ev });
      return;
    }

    if (msg?.type === "GET_STATS") {
      const settings = await getSettings();
      refreshLibraryCache(false);
      const allEvents = getSortedStatsEvents();
      sendResponse({
        ok: true,
        serverUrl: settings.serverUrl,
        stats: getStatsSummaryPayload(),
        allEvents,
        syncPayload: buildServerSyncPayload(allEvents),
        library: {
          videoIds: libraryCache.videoIds,
          titleKeys: libraryCache.titleKeys,
        },
      });
      return;
    }

    if (msg?.type === "SYNC_STATS_TO_SERVER") {
      const syncResult = await syncStatsToServer();
      sendResponse({
        ...syncResult,
        stats: getStatsSummaryPayload(),
      });
      return;
    }

    if (msg?.type === "DELETE_STATS_ITEM") {
      const targetEventId = String(msg.eventId || "").trim();
      let removedCount = 0;

      if (targetEventId && statsEventsMap.has(targetEventId)) {
        statsEventsMap.delete(targetEventId);
        removedCount = 1;
      }

      if (removedCount > 0) {
        scheduleStatsPersist(true);
        broadcastStatsUpdated();
      }
      const settings = await getSettings();
      const allEvents = getSortedStatsEvents();
      sendResponse({
        ok: true,
        removedCount,
        serverUrl: settings.serverUrl,
        stats: getStatsSummaryPayload(),
        allEvents,
        syncPayload: buildServerSyncPayload(allEvents),
      });
      return;
    }

    if (msg?.type === "CLEAR_STATS") {
      statsEventsMap.clear();
      scheduleStatsPersist(true);
      broadcastStatsUpdated();
      sendResponse({ ok: true, stats: getStatsSummaryPayload() });
      return;
    }

    if (msg?.type === "GET_LOGS") {
      const settings = await getSettings();
      const grantedOrigins = await getGrantedOrigins();
      sendResponse({
        ok: true,
        logs: extLogs,
        ws: getWsStatusPayload(),
        grantedOrigins,
        settings: {
          serverUrl: settings.serverUrl,
          authMode: settings.authMode,
          hasAccessToken: Boolean(settings.accessToken),
          hasMasterToken: Boolean(settings.masterToken),
          tokenScopes: settings.tokenScopes,
          pairedUsername: settings.pairedUsername,
          enableLiveWs: settings.enableLiveWs,
          autoSyncEnabled: settings.autoSyncEnabled,
          autoSyncIntervalSec: settings.autoSyncIntervalSec,
        },
      });
      return;
    }

    if (msg?.type === "DIAG_WS_PROBE") {
      const probe = await runWsDiagnosticProbe();
      sendResponse({ ok: true, ...probe });
      return;
    }

    if (msg?.type === "APPEND_LOG") {
      addExtLog(msg.level || "error", msg.source || "UI", msg.message || "", msg.detail || "");
      sendResponse({ ok: true });
      return;
    }

    if (msg?.type === "CLEAR_LOGS") {
      extLogs = [];
      scheduleLogsPersist(true);
      sendResponse({ ok: true, logs: [] });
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
    addExtLog("error", "Runtime", `Handler failed for ${msg?.type || "?"}`, err?.message || String(err));
    sendResponse({ ok: false, error: err?.message || String(err) });
  });

  return true;
});
