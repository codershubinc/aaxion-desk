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

