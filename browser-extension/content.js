const ext = typeof browser !== "undefined" ? browser : chrome;

const AAXION_ICON_URL = ext.runtime.getURL("icons/aaxion-48.png");
const ICON_DOWNLOAD = `<img class="aaxion-logo-img" src="${AAXION_ICON_URL}" alt="Aaxion" />`;
const ICON_ARROW_DL = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>`;
const ICON_SPINNER = `<svg class="aaxion-spin" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M21 12a9 9 0 1 1-6.219-8.56"/></svg>`;
const ICON_CHECK = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>`;
const ICON_ERROR = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><line x1="12" y1="8" x2="12" y2="12"/><line x1="12" y1="16" x2="12.01" y2="16"/></svg>`;

const latestDownloadsByUrl = new Map();
const latestDownloadsByVideoId = new Map();
const libraryVideoIds = new Set();
const libraryTitleKeys = new Set();
const dismissedToastIds = new Set();
const completedTimers = new Map();
let latestDownloadsList = [];
let scanScheduled = false;
let hiddenPillTrackKey = "";
let lastPillSignature = "";

function isYtMusic() {
  return location.hostname === "music.youtube.com";
}

function normalizeTargetUrl(rawUrl, forceSingleTrack = false) {
  if (!rawUrl) return "";
  try {
    const parsed = new URL(rawUrl, location.origin);
    const v = parsed.searchParams.get("v");
    const list = parsed.searchParams.get("list");

    if (forceSingleTrack && v) {
      return `${parsed.origin}/watch?v=${encodeURIComponent(v)}`;
    }
    if (!v && list && (parsed.pathname === "/playlist" || parsed.pathname === "/watch")) {
      return `${parsed.origin}/playlist?list=${encodeURIComponent(list)}`;
    }
    if (v) {
      return `${parsed.origin}/watch?v=${encodeURIComponent(v)}`;
    }
    if (list) {
      return `${parsed.origin}/playlist?list=${encodeURIComponent(list)}`;
    }
    return parsed.href;
  } catch (_) {
    return String(rawUrl);
  }
}

function extractVideoId(rawUrl) {
  if (!rawUrl) return "";
  try {
    const parsed = new URL(rawUrl, location.origin);
    const v = parsed.searchParams.get("v");
    if (v) return v;
    const pathMatch = parsed.pathname.match(/\/(?:shorts|embed|live)\/([A-Za-z0-9_-]{11})/);
    if (pathMatch) return pathMatch[1];
    if (parsed.hostname.includes("youtu.be")) {
      return parsed.pathname.replace(/^\/+/, "").split("/")[0] || "";
    }
  } catch (_) {}
  const m = String(rawUrl).match(/(?:v=|youtu\.be\/)([A-Za-z0-9_-]{11})/);
  return m ? m[1] : "";
}

function normalizeTitlePart(raw) {
  return String(raw || "")
    .replace(/\s*[\(\[](?:official|lyric|audio|video|hd|4k|visualizer|remastered)[^\)\]]*[\)\]]/gi, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

function resolveTrackStatus(targetUrl, title = "", artist = "") {
  const vid = extractVideoId(targetUrl);
  const activeOrRecent =
    (targetUrl && latestDownloadsByUrl.get(targetUrl)) ||
    (vid && latestDownloadsByVideoId.get(vid));
  if (activeOrRecent) return activeOrRecent;

  if (vid && libraryVideoIds.has(vid)) {
    return {
      status: "success",
      alreadyDownloaded: true,
      message: "Already in Aaxion library",
    };
  }

  const normTitle = normalizeTitlePart(title);
  if (normTitle.length >= 3) {
    const normArtist = normalizeTitlePart(artist);
    if (
      (normArtist && libraryTitleKeys.has(`${normTitle}::${normArtist}`)) ||
      libraryTitleKeys.has(normTitle)
    ) {
      return {
        status: "success",
        alreadyDownloaded: true,
        message: "Already in Aaxion library",
      };
    }
  }
  return null;
}

function getPlayingTrackInfo() {
  const hostOrigin = isYtMusic()
    ? "https://music.youtube.com"
    : "https://www.youtube.com";

  // 1. Direct watch link in player bar, mini player, or active queue item
  const selectors = [
    "ytmusic-player-bar a.ytp-title-link[href*='watch?v=']",
    "ytmusic-player-bar a[href*='watch?v=']",
    "#movie_player a.ytp-title-link[href*='watch?v=']",
    "ytmusic-player-page a[href*='watch?v=']",
    "ytmusic-player-queue-item[selected] a[href*='watch?v=']",
    "ytmusic-player-queue-item[play-button-state='playing'] a[href*='watch?v=']",
    "ytmusic-player-queue-item[play-button-state='paused'] a[href*='watch?v=']",
  ];

  let resolvedUrl = "";
  for (const sel of selectors) {
    const el = document.querySelector(sel);
    if (el && el.href) {
      resolvedUrl = normalizeTargetUrl(el.href, true);
      if (resolvedUrl.includes("watch?v=")) break;
    }
  }

  // 2. Fallback to [video-id] attribute on YTM player components
  if (!resolvedUrl) {
    const vidEl = document.querySelector(
      "ytmusic-player[video-id], ytmusic-player-bar[video-id], [data-video-id]"
    );
    const vid =
      vidEl?.getAttribute("video-id") || vidEl?.getAttribute("data-video-id");
    if (vid) {
      resolvedUrl = `${hostOrigin}/watch?v=${encodeURIComponent(vid)}`;
    }
  }

  // 3. Fallback to i.ytimg.com thumbnail video ID in bottom player bar
  if (!resolvedUrl) {
    const imgEl = document.querySelector(
      "ytmusic-player-bar img#img, ytmusic-player-bar img.image"
    );
    const src = imgEl?.getAttribute("src") || "";
    const match = src.match(/\/vi\/([A-Za-z0-9_-]{11})\//);
    if (match) {
      resolvedUrl = `${hostOrigin}/watch?v=${encodeURIComponent(match[1])}`;
    }
  }

  // 4. Fallback to current URL ?v= query param
  if (!resolvedUrl) {
    const curV = new URLSearchParams(location.search).get("v");
    if (curV) {
      resolvedUrl = `${hostOrigin}/watch?v=${encodeURIComponent(curV)}`;
    }
  }

  // Title hint, artists, album, artworkUrl, and durationMs
  const titleEl = document.querySelector(
    "ytmusic-player-bar yt-formatted-string.title, h1.ytd-watch-metadata yt-formatted-string"
  );
  const title =
    titleEl?.textContent?.trim() ||
    navigator.mediaSession?.metadata?.title ||
    document.title.replace(/ - YouTube( Music)?$/, "").trim();

  const subtitleEl = document.querySelector(
    "ytmusic-player-bar .byline, ytmusic-player-bar span.subtitle yt-formatted-string, #owner ytd-channel-name yt-formatted-string"
  );
  const subtitleParts = (subtitleEl?.textContent || "")
    .split("•")
    .map((s) => s.trim())
    .filter(Boolean);

  const msArtist = navigator.mediaSession?.metadata?.artist?.trim() || "";
  const artist = msArtist || subtitleParts[0] || "";
  const artists = artist
    ? artist
        .split(/\s*(?:&|,|;|\/|×|\bfeat\b\.?|\bft\b\.?|\bvs\b\.?)\s*/i)
        .map((s) => s.trim())
        .filter(Boolean)
    : [];

  let album = navigator.mediaSession?.metadata?.album?.trim() || "";
  if (!album && isYtMusic()) {
    const albumLink = document.querySelector(
      "ytmusic-player-bar .byline a[href*='browse/MPREb_']"
    );
    album = albumLink?.textContent?.trim() || "";
    if (!album && subtitleParts.length >= 2) {
      const candidate = subtitleParts[1];
      if (!/^\d{4}$/.test(candidate) && !/\b(views|likes|plays)\b/i.test(candidate)) {
        album = candidate;
      }
    }
  }

  let artworkUrl = "";
  const msArtwork = navigator.mediaSession?.metadata?.artwork;
  if (Array.isArray(msArtwork) && msArtwork.length > 0) {
    const valid = msArtwork.filter(
      (a) => a?.src && !a.src.startsWith("data:")
    );
    if (valid.length > 0) {
      artworkUrl = valid[valid.length - 1].src;
    }
  }
  if (!artworkUrl) {
    const barImg = document.querySelector(
      "ytmusic-player-bar img#img, ytmusic-player-bar img.image"
    );
    const imgSrc = barImg?.getAttribute("src") || "";
    if (imgSrc && !imgSrc.startsWith("data:")) {
      artworkUrl = imgSrc.replace(/=w\d+-h\d+/, "=w544-h544");
    }
  }
  const vid = extractVideoId(resolvedUrl);
  if (!artworkUrl && vid) {
    artworkUrl = `https://i.ytimg.com/vi/${vid}/hqdefault.jpg`;
  }

  let durationMs = 0;
  const videoEl = document.querySelector("#movie_player video, video");
  if (videoEl && Number.isFinite(videoEl.duration) && videoEl.duration > 0) {
    durationMs = Math.round(videoEl.duration * 1000);
  } else if (isYtMusic()) {
    const timeText =
      document.querySelector("ytmusic-player-bar .time-info")?.textContent || "";
    const parts = timeText.split("/");
    if (parts.length === 2) {
      const segs = parts[1].trim().split(":").map(Number);
      if (segs.every((n) => Number.isFinite(n))) {
        let secs = 0;
        for (const s of segs) secs = secs * 60 + s;
        durationMs = secs * 1000;
      }
    }
  }

  return {
    url: resolvedUrl,
    videoId: vid,
    title,
    artist,
    artists,
    album,
    artworkUrl,
    durationMs,
    sourceApp: isYtMusic() ? "YouTube Music" : "YouTube",
  };
}

function getHeaderCollectionInfo(headerEl) {
  const linkEl = headerEl.querySelector(
    "a[href*='list='], a[href*='playlist?'], yt-button-renderer a[href]"
  );
  const rawHref = linkEl?.href || location.href;
  const normalized = normalizeTargetUrl(rawHref, false);
  const titleEl = headerEl.querySelector(
    "h1 yt-formatted-string, yt-formatted-string.title, h2.title"
  );
  const title = titleEl?.textContent?.trim() || "Playlist / Album";
  return { url: normalized, title };
}

function sendAddMusic(url, title) {
  if (!url) return;
  ext.runtime
    .sendMessage({
      type: "ADD_MUSIC",
      url,
      title,
    })
    .catch((err) => {
      console.warn("Aaxion ADD_MUSIC failed:", err);
    });
}

function createAaxionButton({
  role,
  pill = false,
  label = "",
  tooltip = "Add to Aaxion Music",
  onClick,
}) {
  const btn = document.createElement("button");
  btn.type = "button";
  btn.className = `aaxion-btn ${pill ? "aaxion-btn-pill" : "aaxion-btn-icon"} ${
    role === "row" ? "aaxion-row-btn" : ""
  } ${role === "player-bar" ? "aaxion-player-bar-btn" : ""}`.trim();
  btn.dataset.aaxionRole = role;
  btn.title = tooltip;
  btn.setAttribute("aria-label", tooltip);
  btn.innerHTML = pill ? `${ICON_DOWNLOAD}<span>${label}</span>` : ICON_DOWNLOAD;

  btn.addEventListener("click", (e) => {
    e.preventDefault();
    e.stopPropagation();
    onClick(btn);
  });

  return btn;
}

function applyButtonVisualState(btn, dlItem) {
  const isPill = btn.classList.contains("aaxion-btn-pill");
  const baseLabel = btn.dataset.aaxionBaseLabel || "Aaxion";

  if (!dlItem) {
    delete btn.dataset.aaxionState;
    btn.innerHTML = isPill
      ? `${ICON_DOWNLOAD}<span>${baseLabel}</span>`
      : ICON_DOWNLOAD;
    return;
  }

  const st = dlItem.status;
  if (st === "queued" || st === "starting" || st === "downloading") {
    btn.dataset.aaxionState = "downloading";
    const countText =
      dlItem.total > 1 ? ` ${dlItem.current}/${dlItem.total}` : "";
    btn.innerHTML = isPill
      ? `${ICON_SPINNER}<span>Adding${countText}</span>`
      : ICON_SPINNER;
    btn.title = dlItem.message || "Downloading to Aaxion...";
  } else if (st === "success" || st === "partial_success") {
    btn.dataset.aaxionState = "success";
    btn.innerHTML = isPill ? `${ICON_CHECK}<span>Added</span>` : ICON_CHECK;
    btn.title = dlItem.message || "Added to Aaxion";
  } else if (st === "error") {
    btn.dataset.aaxionState = "error";
    btn.innerHTML = isPill ? `${ICON_ERROR}<span>Retry</span>` : ICON_ERROR;
    btn.title = dlItem.message || "Failed — click to retry";
  }
}

function syncAllButtons() {
  const buttons = document.querySelectorAll(".aaxion-btn[data-aaxion-url]");
  const playingInfo = getPlayingTrackInfo();
  for (const btn of buttons) {
    let targetUrl = btn.dataset.aaxionUrl;
    let title = btn.dataset.aaxionTitle || "";
    let artist = "";
    if (btn.dataset.aaxionRole === "player-bar") {
      if (playingInfo.url) {
        targetUrl = playingInfo.url;
        btn.dataset.aaxionUrl = playingInfo.url;
      }
      title = playingInfo.title;
      artist = playingInfo.artist;
    }
    const dl = resolveTrackStatus(targetUrl, title, artist);
    applyButtonVisualState(btn, dl);
  }
  renderNowPlayingPill(playingInfo);
}

function isElementVisible(el) {
  if (!el) return false;
  const style = getComputedStyle(el);
  if (style.display === "none" || style.visibility === "hidden") return false;
  const rect = el.getBoundingClientRect();
  return rect.width > 0 && rect.height > 0;
}

function getVisiblePlayerBarContainer(bar) {
  const middleBtns = bar.querySelector(".middle-controls-buttons");
  if (isElementVisible(middleBtns)) return middleBtns;
  const rightBtns = bar.querySelector(".right-controls-buttons");
  if (isElementVisible(rightBtns)) return rightBtns;
  const middleControls = bar.querySelector(".middle-controls");
  if (isElementVisible(middleControls)) return middleControls;
  return middleBtns || rightBtns || middleControls || bar;
}

function injectPlayerBarButton() {
  if (!isYtMusic()) return;
  const bar = document.querySelector("ytmusic-player-bar");
  if (!bar) return;

  const container = getVisiblePlayerBarContainer(bar);
  if (!container) return;

  const existing = bar.querySelector(
    ".aaxion-btn[data-aaxion-role='player-bar']"
  );
  if (existing) {
    if (!isElementVisible(existing) && existing.parentElement !== container) {
      container.appendChild(existing);
    }
    return;
  }

  const info = getPlayingTrackInfo();
  const btn = createAaxionButton({
    role: "player-bar",
    pill: false,
    tooltip: "Download playing track to Aaxion",
    onClick: (clickedBtn) => {
      const fresh = getPlayingTrackInfo();
      if (!fresh.url) {
        alert("Start playing a track on YouTube Music first, or click a song row's Aaxion button.");
        return;
      }
      clickedBtn.dataset.aaxionUrl = fresh.url;
      sendAddMusic(fresh.url, fresh.title);
    },
  });
  if (info.url) btn.dataset.aaxionUrl = info.url;

  const likeEl = container.querySelector("#like-button-renderer");
  if (likeEl && likeEl.parentElement === container) {
    container.insertBefore(btn, likeEl.nextSibling);
  } else {
    container.appendChild(btn);
  }
}

function injectHeaderButton() {
  if (!isYtMusic()) return;
  const headers = document.querySelectorAll(
    "ytmusic-responsive-header-renderer, ytmusic-detail-header-renderer, ytmusic-editable-playlist-detail-header-renderer"
  );

  for (const header of headers) {
    const actions =
      header.querySelector("#action-buttons") ||
      header.querySelector(".action-buttons") ||
      header.querySelector("#buttons");
    if (!actions || actions.querySelector(".aaxion-btn[data-aaxion-role='header']")) {
      continue;
    }

    const info = getHeaderCollectionInfo(header);
    if (!info.url) continue;

    const btn = createAaxionButton({
      role: "header",
      pill: true,
      label: "Add to Aaxion",
      tooltip: "Add this playlist/album to Aaxion",
      onClick: (clickedBtn) => {
        const fresh = getHeaderCollectionInfo(header);
        clickedBtn.dataset.aaxionUrl = fresh.url;
        sendAddMusic(fresh.url, fresh.title);
      },
    });
    btn.dataset.aaxionBaseLabel = "Add to Aaxion";
    btn.dataset.aaxionUrl = info.url;
    actions.appendChild(btn);
  }
}

function injectRowButtons() {
  if (!isYtMusic()) return;
  const rows = document.querySelectorAll("ytmusic-responsive-list-item-renderer");

  for (const row of rows) {
    if (row.querySelector(".aaxion-btn[data-aaxion-role='row']")) continue;

    const link = row.querySelector(
      "a.yt-simple-endpoint[href*='watch?v='], a.yt-simple-endpoint[href*='playlist?list=']"
    );
    if (!link || !link.href) continue;

    const targetUrl = normalizeTargetUrl(link.href, link.href.includes("watch?v="));
    const title = link.textContent?.trim() || "Track";

    const menuEl = row.querySelector("ytmusic-menu-renderer");
    const fixedCols = row.querySelector(".fixed-columns");

    const btn = createAaxionButton({
      role: "row",
      pill: false,
      tooltip: `Download "${title}" to Aaxion`,
      onClick: () => sendAddMusic(targetUrl, title),
    });
    btn.dataset.aaxionUrl = targetUrl;
    btn.dataset.aaxionTitle = title;

    if (menuEl && menuEl.parentElement) {
      menuEl.parentElement.insertBefore(btn, menuEl);
    } else if (fixedCols) {
      fixedCols.appendChild(btn);
    } else {
      row.appendChild(btn);
    }
  }
}

function injectYouTubeWatchButton() {
  if (isYtMusic()) return;
  const actionsRow = document.querySelector(
    "ytd-watch-metadata #actions #top-level-buttons-computed, #above-the-fold #actions #top-level-buttons-computed"
  );
  if (!actionsRow || actionsRow.querySelector(".aaxion-btn[data-aaxion-role='yt-watch']")) {
    return;
  }

  const info = getPlayingTrackInfo();
  if (!info.url) return;

  const btn = createAaxionButton({
    role: "yt-watch",
    pill: true,
    label: "Aaxion",
    tooltip: "Add audio to Aaxion Music",
    onClick: (clickedBtn) => {
      const fresh = getPlayingTrackInfo();
      clickedBtn.dataset.aaxionUrl = fresh.url;
      sendAddMusic(fresh.url, fresh.title);
    },
  });
  btn.dataset.aaxionBaseLabel = "Aaxion";
  btn.dataset.aaxionUrl = info.url;
  btn.style.marginLeft = "8px";
  actionsRow.appendChild(btn);
}

function ensureDock() {
  let dock = document.getElementById("aaxion-progress-dock");
  if (!dock) {
    dock = document.createElement("div");
    dock.id = "aaxion-progress-dock";
    if (!isYtMusic()) {
      dock.classList.add("aaxion-dock-yt");
    }
    document.body.appendChild(dock);
  }
  return dock;
}

function renderProgressDock() {
  const now = Date.now();
  const visible = latestDownloadsList.filter((item) => {
    if (!item || dismissedToastIds.has(item.id)) return false;
    const isActive =
      item.status === "queued" ||
      item.status === "starting" ||
      item.status === "downloading";
    if (isActive) return true;
    // Show recently finished items (within 10s, or auth errors until dismissed)
    if (item.authError) return true;
    return now - (item.updatedAt || item.createdAt || 0) < 10000;
  });

  const existingDock = document.getElementById("aaxion-progress-dock");
  if (visible.length === 0) {
    if (existingDock) existingDock.innerHTML = "";
    return;
  }

  const dock = ensureDock();
  dock.innerHTML = "";

  for (const item of visible.slice(0, 3)) {
    const isActive =
      item.status === "queued" ||
      item.status === "starting" ||
      item.status === "downloading";

    if (!isActive && !item.authError && !completedTimers.has(item.id)) {
      const timer = setTimeout(() => {
        completedTimers.delete(item.id);
        renderProgressDock();
      }, 9500);
      completedTimers.set(item.id, timer);
    }

    const toast = document.createElement("div");
    toast.className = `aaxion-toast status-${item.status}`;

    const head = document.createElement("div");
    head.className = "aaxion-toast-head";

    const titleWrap = document.createElement("div");
    titleWrap.className = "aaxion-toast-title";
    const dot = document.createElement("span");
    dot.className = "aaxion-dot";
    const titleSpan = document.createElement("span");
    titleSpan.textContent = item.title || "Aaxion Music";
    titleWrap.append(dot, titleSpan);

    const countSpan = document.createElement("span");
    countSpan.className = "aaxion-toast-count";
    if (item.total > 1) {
      countSpan.textContent = `${item.current}/${item.total}`;
    } else if (item.status === "success") {
      countSpan.textContent = "Done";
    } else if (item.status === "error") {
      countSpan.textContent = "Failed";
    } else {
      countSpan.textContent = "Working";
    }

    const closeBtn = document.createElement("button");
    closeBtn.className = "aaxion-toast-close";
    closeBtn.type = "button";
    closeBtn.textContent = "×";
    closeBtn.title = "Dismiss";
    closeBtn.addEventListener("click", () => {
      dismissedToastIds.add(item.id);
      renderProgressDock();
    });

    head.append(titleWrap, countSpan, closeBtn);

    const msgEl = document.createElement("div");
    msgEl.className = "aaxion-toast-msg";
    msgEl.textContent = item.message || "";

    const track = document.createElement("div");
    track.className = "aaxion-progress-track";
    const fill = document.createElement("div");
    fill.className = "aaxion-progress-fill";

    if (isActive && (!item.total || item.total <= 1) && item.current === 0) {
      fill.classList.add("aaxion-progress-indeterminate");
    } else if (item.status === "success") {
      fill.style.width = "100%";
    } else if (item.status === "error") {
      fill.style.width = "100%";
    } else if (item.total > 0) {
      const pct = Math.min(100, Math.round((item.current / item.total) * 100));
      fill.style.width = `${Math.max(8, pct)}%`;
    } else {
      fill.style.width = "25%";
    }

    track.appendChild(fill);
    toast.append(head, msgEl, track);

    if (item.authError) {
      const authBtn = document.createElement("button");
      authBtn.type = "button";
      authBtn.className = "aaxion-auth-cta";
      authBtn.textContent = "Enter Master Token in Extension Popup";
      authBtn.addEventListener("click", () => {
        ext.runtime.sendMessage({ type: "OPEN_POPUP" }).catch(() => {});
      });
      toast.appendChild(authBtn);
    }

    dock.appendChild(toast);
  }
}

function renderNowPlayingPill(info = getPlayingTrackInfo()) {
  const existing = document.getElementById("aaxion-now-playing-pill");
  const trackKey = info.url || info.title || "";
  if (!trackKey || (!info.url && !isYtMusic()) || trackKey === hiddenPillTrackKey) {
    if (existing) existing.remove();
    lastPillSignature = "";
    return;
  }

  // On regular YouTube, only show top-right pill on watch pages with a video URL
  if (!isYtMusic() && !info.url.includes("watch?v=")) {
    if (existing) existing.remove();
    lastPillSignature = "";
    return;
  }

  const dl = resolveTrackStatus(info.url, info.title, info.artist);
  const status = dl?.status || "idle";
  const countStr = dl?.total > 1 ? `${dl.current}/${dl.total}` : "";
  const sig = `${trackKey}|${info.title}|${info.artist}|${status}|${countStr}`;
  if (existing && sig === lastPillSignature) return;
  lastPillSignature = sig;

  let pill = existing;
  if (!pill) {
    pill = document.createElement("div");
    pill.id = "aaxion-now-playing-pill";
    document.body.appendChild(pill);
  }

  const statusClass =
    status === "queued" || status === "starting" || status === "downloading"
      ? "status-downloading"
      : status === "success" || status === "partial_success"
      ? "status-success"
      : status === "error"
      ? "status-error"
      : "status-idle";
  pill.className = statusClass;
  pill.innerHTML = "";

  const logo = document.createElement("img");
  logo.className = "aaxion-np-logo";
  logo.src = AAXION_ICON_URL;
  logo.alt = "Aaxion";

  const infoBox = document.createElement("div");
  infoBox.className = "aaxion-np-info";

  const titleEl = document.createElement("div");
  titleEl.className = "aaxion-np-title";
  titleEl.textContent = info.title || "Current Track";
  titleEl.title = info.title || "";

  const subEl = document.createElement("div");
  subEl.className = "aaxion-np-sub";
  if (statusClass === "status-success") {
    subEl.textContent = info.artist
      ? `${info.artist} • In Aaxion`
      : "Already in Aaxion";
  } else if (statusClass === "status-downloading") {
    subEl.textContent = dl?.message || "Downloading...";
  } else if (statusClass === "status-error") {
    subEl.textContent = dl?.message || "Download failed";
  } else {
    subEl.textContent = info.artist || "Ready to add";
  }
  infoBox.append(titleEl, subEl);

  const actionBtn = document.createElement("button");
  actionBtn.type = "button";
  actionBtn.className = "aaxion-np-action";

  if (statusClass === "status-success") {
    actionBtn.innerHTML = `${ICON_CHECK}<span>Added</span>`;
    actionBtn.title = "Already downloaded in Aaxion";
  } else if (statusClass === "status-downloading") {
    actionBtn.innerHTML = `${ICON_SPINNER}<span>${countStr || "Adding"}</span>`;
    actionBtn.title = dl?.message || "Downloading to Aaxion...";
  } else if (statusClass === "status-error") {
    actionBtn.innerHTML = `${ICON_ERROR}<span>Retry</span>`;
    actionBtn.title = dl?.message || "Retry download";
    actionBtn.addEventListener("click", () => {
      if (info.url) sendAddMusic(info.url, info.title);
    });
  } else {
    actionBtn.innerHTML = `${ICON_ARROW_DL}<span>Download</span>`;
    actionBtn.title = "Download current track to Aaxion";
    actionBtn.addEventListener("click", () => {
      const fresh = getPlayingTrackInfo();
      if (fresh.url) sendAddMusic(fresh.url, fresh.title);
    });
  }

  const hideBtn = document.createElement("button");
  hideBtn.type = "button";
  hideBtn.className = "aaxion-np-hide";
  hideBtn.textContent = "×";
  hideBtn.title = "Hide until next track";
  hideBtn.addEventListener("click", () => {
    hiddenPillTrackKey = trackKey;
    pill.remove();
    lastPillSignature = "";
  });

  pill.append(logo, infoBox, actionBtn, hideBtn);
}

function handleDownloadsUpdate(downloads) {
  latestDownloadsList = Array.isArray(downloads) ? downloads : [];
  latestDownloadsByUrl.clear();
  latestDownloadsByVideoId.clear();
  for (const dl of latestDownloadsList) {
    if (!dl || !dl.url) continue;
    const norm = normalizeTargetUrl(dl.url, false);
    const vid = extractVideoId(dl.url);
    if (!latestDownloadsByUrl.has(dl.url)) latestDownloadsByUrl.set(dl.url, dl);
    if (norm && !latestDownloadsByUrl.has(norm)) latestDownloadsByUrl.set(norm, dl);
    if (vid && !latestDownloadsByVideoId.has(vid)) latestDownloadsByVideoId.set(vid, dl);
  }
  syncAllButtons();
  renderProgressDock();
}

function handleLibraryUpdate(library) {
  libraryVideoIds.clear();
  libraryTitleKeys.clear();
  if (Array.isArray(library?.videoIds)) {
    for (const id of library.videoIds) libraryVideoIds.add(id);
  }
  if (Array.isArray(library?.titleKeys)) {
    for (const key of library.titleKeys) libraryTitleKeys.add(key);
  }
  syncAllButtons();
}

function scanAndInject() {
  scanScheduled = false;
  injectPlayerBarButton();
  injectHeaderButton();
  injectRowButtons();
  injectYouTubeWatchButton();
  syncAllButtons();
}

function scheduleScan() {
  if (scanScheduled) return;
  scanScheduled = true;
  requestAnimationFrame(() => {
    setTimeout(scanAndInject, 180);
  });
}

ext.runtime.onMessage.addListener((msg) => {
  if (msg?.type === "DOWNLOADS_UPDATED") {
    handleDownloadsUpdate(msg.downloads);
  } else if (msg?.type === "LIBRARY_UPDATED") {
    handleLibraryUpdate(msg);
  } else if (msg?.type === "GET_PAGE_MEDIA") {
    const playing = getPlayingTrackInfo();
    return Promise.resolve({
      playingUrl: playing.url,
      playingTitle: playing.title,
      pageUrl: normalizeTargetUrl(location.href, false),
    });
  }
});

// Initial hydration from background state
ext.runtime
  .sendMessage({ type: "GET_STATE" })
  .then((res) => {
    if (res?.ok) {
      if (res.library) handleLibraryUpdate(res.library);
      handleDownloadsUpdate(res.downloads);
    }
  })
  .catch(() => {});

// Observe SPA navigation and dynamic DOM renders
const observer = new MutationObserver(() => {
  scheduleScan();
});
observer.observe(document.documentElement, {
  childList: true,
  subtree: true,
});

window.addEventListener("yt-navigate-finish", scheduleScan);
window.addEventListener("popstate", scheduleScan);
window.addEventListener("resize", scheduleScan);
scanAndInject();

// ============================================================
// Listening Time & Track Metadata Collector (Server-Synced Schema)
// ============================================================
let listenSession = null;

function flushListeningSession(flushNow = false, playbackStatus = "Playing") {
  if (!isYtMusic() || !listenSession || !listenSession.meta?.title) return;
  const deltaMs = Math.round(listenSession.pendingDeltaMs || 0);
  if (deltaMs <= 0 && !flushNow) return;

  const videoEl = document.querySelector("#movie_player video, video");
  const positionMs = videoEl && Number.isFinite(videoEl.currentTime)
    ? Math.max(0, Math.round(videoEl.currentTime * 1000))
    : 0;

  const payload = {
    type: "STATS_HEARTBEAT",
    sessionId: listenSession.sessionId,
    playedAtMs: listenSession.playedAtMs,
    deltaMs,
    flush: flushNow,
    playbackStatus,
    positionMs,
    rawPath: listenSession.meta.url,
    title: listenSession.meta.title,
    artists: listenSession.meta.artists,
    artist: listenSession.meta.artist,
    album: listenSession.meta.album,
    artworkUrl: listenSession.meta.artworkUrl,
    durationMs: listenSession.meta.durationMs,
    sourceApp: listenSession.meta.sourceApp,
  };

  listenSession.pendingDeltaMs = 0;
  listenSession.lastSentAtMs = Date.now();
  ext.runtime.sendMessage(payload).catch(() => {});
}

function tickListeningTracker() {
  if (!isYtMusic()) return;
  const videoEl = document.querySelector("#movie_player video, video");
  const adShowing = Boolean(document.querySelector(".ad-showing"));
  const isPlaying = Boolean(
    videoEl &&
      !videoEl.paused &&
      !videoEl.ended &&
      videoEl.readyState >= 2 &&
      !adShowing
  );

  const now = Date.now();
  const info = getPlayingTrackInfo();
  const trackKey = info.videoId || (info.title ? `${info.title}::${info.artist}` : "");

  if (listenSession && listenSession.trackKey !== trackKey) {
    flushListeningSession(true, "Stopped");
    listenSession = null;
  }

  if (!isPlaying || !info.title) {
    if (listenSession) {
      if (listenSession.wasPlaying) {
        const tailDelta = Math.min(2500, Math.max(0, now - listenSession.lastTickMs));
        listenSession.pendingDeltaMs += tailDelta;
        flushListeningSession(true, "Paused");
      }
      listenSession.wasPlaying = false;
      listenSession.lastTickMs = now;
    }
    return;
  }

  if (!listenSession) {
    listenSession = {
      sessionId: `${now}_${Math.random().toString(36).slice(2, 8)}`,
      trackKey,
      playedAtMs: now,
      lastTickMs: now,
      lastSentAtMs: 0,
      pendingDeltaMs: 0,
      wasPlaying: true,
      meta: info,
    };
    flushListeningSession(true, "Playing");
    return;
  }

  // Refresh metadata in case artwork/duration/album loaded asynchronously
  listenSession.meta = {
    ...listenSession.meta,
    ...info,
    durationMs: Math.max(listenSession.meta.durationMs || 0, info.durationMs || 0),
    artworkUrl: info.artworkUrl || listenSession.meta.artworkUrl,
    album: info.album || listenSession.meta.album,
    url: info.url || listenSession.meta.url,
  };

  if (listenSession.wasPlaying) {
    const delta = Math.min(2500, Math.max(0, now - listenSession.lastTickMs));
    listenSession.pendingDeltaMs += delta;
  }
  listenSession.wasPlaying = true;
  listenSession.lastTickMs = now;

  if (now - listenSession.lastSentAtMs >= 3000) {
    flushListeningSession(true, "Playing");
  }
}

if (isYtMusic()) {
  setInterval(tickListeningTracker, 1000);
  window.addEventListener("pagehide", () => {
    tickListeningTracker();
    flushListeningSession(true);
  });
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "hidden") {
      flushListeningSession(true);
    }
  });
}
