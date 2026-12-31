const ext = typeof browser !== "undefined" ? browser : chrome;

const authPill = document.getElementById("authPill");
const authPillText = document.getElementById("authPillText");
const detectedHint = document.getElementById("detectedHint");
const urlInput = document.getElementById("urlInput");
const clearUrlBtn = document.getElementById("clearUrlBtn");
const addBtn = document.getElementById("addBtn");
const clearDoneBtn = document.getElementById("clearDoneBtn");
const downloadsList = document.getElementById("downloadsList");

const toggleSettingsBtn = document.getElementById("toggleSettingsBtn");
const settingsBody = document.getElementById("settingsBody");
const serverUrlInput = document.getElementById("serverUrlInput");
const masterTokenInput = document.getElementById("masterTokenInput");
const toggleTokenVisBtn = document.getElementById("toggleTokenVisBtn");
const saveAuthBtn = document.getElementById("saveAuthBtn");
const refreshTokenBtn = document.getElementById("refreshTokenBtn");
const autoDetectBtn = document.getElementById("autoDetectBtn");
const pairConnectBtn = document.getElementById("pairConnectBtn");
const disconnectBtn = document.getElementById("disconnectBtn");
const pairedSummary = document.getElementById("pairedSummary");
const pairingBox = document.getElementById("pairingBox");
const pairingStatusText = document.getElementById("pairingStatusText");
const openPairLinkBtn = document.getElementById("openPairLinkBtn");
const cancelPairBtn = document.getElementById("cancelPairBtn");
const authFeedback = document.getElementById("authFeedback");
let currentPairUrl = "";
const statsTodayLabel = document.getElementById("statsTodayLabel");
const statsUnsyncedLabel = document.getElementById("statsUnsyncedLabel");
const statsList = document.getElementById("statsList");
const statsFeedback = document.getElementById("statsFeedback");
const openFullStatsBtn = document.getElementById("openFullStatsBtn");
const openLogsBtn = document.getElementById("openLogsBtn");
const copyStatsBtn = document.getElementById("copyStatsBtn");

window.addEventListener("error", (ev) => {
  ext.runtime.sendMessage({
    type: "APPEND_LOG",
    level: "error",
    source: "Popup",
    message: ev?.message || "Uncaught popup error",
    detail: `${ev?.filename || ""}:${ev?.lineno || 0}`,
  }).catch(() => {});
});

window.addEventListener("unhandledrejection", (ev) => {
  ext.runtime.sendMessage({
    type: "APPEND_LOG",
    level: "error",
    source: "Popup",
    message: ev?.reason?.message || String(ev?.reason || "Unhandled rejection"),
  }).catch(() => {});
});

openLogsBtn?.addEventListener("click", () => {
  ext.tabs.create({ url: ext.runtime.getURL("logs.html") });
});
const syncStatsBtn = document.getElementById("syncStatsBtn");
const clearStatsBtn = document.getElementById("clearStatsBtn");
const liveWsToggle = document.getElementById("liveWsToggle");
const liveWsStatus = document.getElementById("liveWsStatus");
const autoSyncToggle = document.getElementById("autoSyncToggle");
const autoSyncInterval = document.getElementById("autoSyncInterval");

function renderWsStatus(ws) {
  if (!liveWsStatus) return;
  const st = ws?.status || "disconnected";
  liveWsStatus.title = ws?.error || ws?.url || "";
  if (st === "connected") {
    liveWsStatus.textContent = "(live)";
    liveWsStatus.style.color = "#34d399";
    liveWsStatus.style.cursor = "default";
  } else if (st === "connecting") {
    liveWsStatus.textContent = "(connecting...)";
    liveWsStatus.style.color = "#fbbf24";
    liveWsStatus.style.cursor = "default";
  } else if (st === "disabled") {
    liveWsStatus.textContent = "(disabled)";
    liveWsStatus.style.color = "var(--muted)";
    liveWsStatus.style.cursor = "default";
  } else {
    liveWsStatus.textContent = ws?.error ? "(offline ↻)" : "(offline ↻)";
    liveWsStatus.style.color = "#fca5a5";
    liveWsStatus.style.cursor = "pointer";
  }
}

liveWsStatus?.addEventListener("click", async (e) => {
  e.preventDefault();
  e.stopPropagation();
  if (!liveWsToggle?.checked) return;
  liveWsStatus.textContent = "(connecting...)";
  const res = await ext.runtime.sendMessage({ type: "RECONNECT_WS" });
  if (res?.ok) {
    renderWsStatus(res.ws);
    if (res.ws?.error) showStatsFeedback(`WS: ${res.ws.error}`, true);
  }
});

async function saveSyncPrefs() {
  const res = await ext.runtime.sendMessage({
    type: "SAVE_SYNC_SETTINGS",
    enableLiveWs: Boolean(liveWsToggle?.checked),
    autoSyncEnabled: Boolean(autoSyncToggle?.checked),
    autoSyncIntervalSec: Number(autoSyncInterval?.value || 30),
  });
  if (res?.ok) {
    renderWsStatus(res.ws);
  }
}

liveWsToggle?.addEventListener("change", saveSyncPrefs);
autoSyncToggle?.addEventListener("change", saveSyncPrefs);
autoSyncInterval?.addEventListener("change", saveSyncPrefs);

async function requestHostPermissionFor(url) {
  try {
    if (!ext.permissions?.request || !url) return;
    const parsed = new URL(/^https?:\/\//i.test(url) ? url : `http://${url}`);
    const origins = [
      `${parsed.origin}/*`,
      "http://127.0.0.1:8080/*",
      "http://localhost:8080/*",
      "https://aaxioncdn.codershubinc.com/*",
      "ws://*/*",
      "wss://*/*",
    ];
    if (ext.permissions.contains) {
      const already = await ext.permissions.contains({ origins });
      if (already) return;
    }
    await ext.permissions.request({ origins });
  } catch (_) {}
}

let settingsExpanded = true;

function setSettingsExpanded(expanded) {
  settingsExpanded = expanded;
  settingsBody.classList.toggle("collapsed", !expanded);
  toggleSettingsBtn.textContent = expanded ? "Hide" : "Configure";
}

function showAuthFeedback(msg, isError = false) {
  if (!msg) {
    authFeedback.className = "feedback";
    authFeedback.textContent = "";
    return;
  }
  authFeedback.textContent = msg;
  authFeedback.className = `feedback visible ${isError ? "err" : "ok"}`;
}

function updateAuthPill(settings) {
  if (!settings) return;
  if (settings.hasAccessToken && settings.authMode === "extension") {
    authPill.className = "auth-pill ok";
    authPillText.textContent = settings.pairedUsername
      ? `@${settings.pairedUsername}`
      : "Paired";
    pairedSummary.className = "feedback visible ok";
    const scopeText = Array.isArray(settings.tokenScopes) && settings.tokenScopes.length > 0
      ? settings.tokenScopes.join(", ")
      : "music & stats";
    pairedSummary.textContent = `Connected${settings.pairedUsername ? ` as @${settings.pairedUsername}` : ""} · scopes: ${scopeText}`;
    disconnectBtn.style.display = "inline-block";
  } else if (settings.hasAccessToken && settings.hasMasterToken) {
    authPill.className = "auth-pill ok";
    authPillText.textContent = "Connected";
    pairedSummary.className = "feedback";
    disconnectBtn.style.display = "inline-block";
  } else if (settings.hasAccessToken) {
    authPill.className = "auth-pill ok";
    authPillText.textContent = "Token Ready";
    pairedSummary.className = "feedback";
    disconnectBtn.style.display = "inline-block";
  } else if (settings.hasMasterToken) {
    authPill.className = "auth-pill warn";
    authPillText.textContent = "Needs Refresh";
    pairedSummary.className = "feedback";
    disconnectBtn.style.display = "none";
  } else {
    authPill.className = "auth-pill err";
    authPillText.textContent = "Not Connected";
    pairedSummary.className = "feedback";
    disconnectBtn.style.display = "none";
  }
}

function renderPairing(pairing) {
  if (!pairing) {
    currentPairUrl = "";
    pairingBox.style.display = "none";
    return;
  }
  currentPairUrl = pairing.approveUrl || "";
  pairingBox.style.display = "block";
  if (pairing.status === "pending") {
    pairingBox.className = "feedback visible ok";
    pairingStatusText.textContent = "Waiting for approval in the opened browser tab...";
    openPairLinkBtn.style.display = currentPairUrl ? "inline-block" : "none";
  } else {
    pairingBox.className = "feedback visible err";
    pairingStatusText.textContent = pairing.error || `Pairing ${pairing.status}`;
    openPairLinkBtn.style.display = "none";
  }
}

function renderDownloads(downloads) {
  if (!Array.isArray(downloads) || downloads.length === 0) {
    downloadsList.innerHTML =
      '<div class="empty-state">Click any Aaxion button on YouTube Music or paste a link above.</div>';
    return;
  }

  downloadsList.innerHTML = "";
  for (const item of downloads) {
    const isActive =
      item.status === "queued" ||
      item.status === "starting" ||
      item.status === "downloading";

    const card = document.createElement("div");
    card.className = `dl-item status-${item.status || "queued"}`;

    const top = document.createElement("div");
    top.className = "dl-top";

    const titleEl = document.createElement("div");
    titleEl.className = "dl-title";
    titleEl.textContent = item.title || item.url;

    const badgeEl = document.createElement("span");
    badgeEl.className = "dl-badge";
    if (item.total > 1) {
      badgeEl.textContent = `${item.current || 0}/${item.total}`;
    } else if (item.status === "success") {
      badgeEl.textContent = "Done";
    } else if (item.status === "partial_success") {
      badgeEl.textContent = `${item.downloaded}/${item.total}`;
    } else if (item.status === "error") {
      badgeEl.textContent = "Failed";
    } else {
      badgeEl.textContent = "Working";
    }

    top.append(titleEl, badgeEl);

    const msgEl = document.createElement("div");
    msgEl.className = "dl-msg";
    msgEl.textContent = item.message || "";
    msgEl.title = item.message || "";

    const track = document.createElement("div");
    track.className = "progress-track";
    const fill = document.createElement("div");
    fill.className = "progress-fill";

    if (isActive && (!item.total || item.total <= 1) && !item.current) {
      fill.classList.add("progress-indeterminate");
    } else if (item.status === "success" || item.status === "error") {
      fill.style.width = "100%";
    } else if (item.total > 0) {
      const pct = Math.min(100, Math.round((item.current / item.total) * 100));
      fill.style.width = `${Math.max(8, pct)}%`;
    } else {
      fill.style.width = "20%";
    }

    track.appendChild(fill);
    card.append(top, msgEl, track);
    downloadsList.appendChild(card);
  }
}

async function detectActiveTabMedia() {
  try {
    const tabs = await ext.tabs.query({ active: true, currentWindow: true });
    const tab = tabs?.[0];
    if (!tab) return;

    if (tab.id != null) {
      try {
        const pageInfo = await ext.tabs.sendMessage(tab.id, {
          type: "GET_PAGE_MEDIA",
        });
        if (pageInfo?.playingUrl) {
          urlInput.value = pageInfo.playingUrl;
          urlInput.dataset.titleHint = pageInfo.playingTitle || "";
          detectedHint.textContent = pageInfo.playingTitle
            ? `Detected: ${pageInfo.playingTitle}`
            : "Detected playing track";
          return;
        }
        if (pageInfo?.pageUrl) {
          urlInput.value = pageInfo.pageUrl;
          detectedHint.textContent = "Detected page URL";
          return;
        }
      } catch (_) {
        // Content script may not be loaded on non-YT pages
      }
    }

    if (
      tab.url &&
      (tab.url.includes("youtube.com") || tab.url.includes("youtu.be"))
    ) {
      urlInput.value = tab.url;
      urlInput.dataset.titleHint = tab.title || "";
      detectedHint.textContent = "Current tab";
    }
  } catch (_) {}
}

function formatDurationCompact(ms) {
  const totalSec = Math.max(0, Math.round((Number(ms) || 0) / 1000));
  const hrs = Math.floor(totalSec / 3600);
  const mins = Math.floor((totalSec % 3600) / 60);
  const secs = totalSec % 60;
  if (hrs > 0) return `${hrs}h ${mins}m`;
  if (mins > 0) return `${mins}m ${secs}s`;
  return `${secs}s`;
}

function showStatsFeedback(msg, isError = false) {
  if (!msg) {
    statsFeedback.className = "feedback";
    statsFeedback.textContent = "";
    return;
  }
  statsFeedback.textContent = msg;
  statsFeedback.className = `feedback visible ${isError ? "err" : "ok"}`;
}

function renderStats(stats) {
  if (!stats) return;
  const todayMs = stats.today?.totalListenMs || 0;
  const todayPlays = stats.today?.playCount || 0;
  statsTodayLabel.textContent = `Today: ${formatDurationCompact(todayMs)} · ${todayPlays} play${todayPlays === 1 ? "" : "s"}`;
  statsUnsyncedLabel.textContent = `${stats.unsyncedCount || 0} pending`;

  const events = Array.isArray(stats.recentEvents) ? stats.recentEvents : [];
  if (events.length === 0) {
    statsList.innerHTML =
      '<div class="empty-state">Play tracks on YouTube Music to record local stats.</div>';
    return;
  }

  statsList.innerHTML = "";
  for (const ev of events.slice(0, 12)) {
    const row = document.createElement("div");
    row.className = "stat-row";

    const img = document.createElement("img");
    img.className = "stat-art";
    img.src = ev.artworkUrl || "icons/aaxion-48.png";
    img.alt = "";

    const info = document.createElement("div");
    info.className = "stat-info";

    const titleEl = document.createElement("div");
    titleEl.className = "stat-title";
    titleEl.textContent = ev.title || "Track";

    const metaEl = document.createElement("div");
    metaEl.className = "stat-meta";
    const artistText = Array.isArray(ev.artists) ? ev.artists.join(", ") : "";
    metaEl.textContent = `${artistText || "Unknown"} · ${ev.countedPlay ? "Counted" : "<30s"}${ev.syncedAtMs ? " · Synced" : ""}`;

    info.append(titleEl, metaEl);

    const timeEl = document.createElement("span");
    timeEl.className = "stat-time";
    timeEl.textContent = formatDurationCompact(ev.listenedMs);

    const delBtn = document.createElement("button");
    delBtn.type = "button";
    delBtn.className = "stat-del";
    delBtn.textContent = "×";
    delBtn.title = `Remove "${ev.title || "track"}" from stats`;
    delBtn.addEventListener("click", async () => {
      const res = await ext.runtime.sendMessage({
        type: "DELETE_STATS_ITEM",
        eventId: ev.eventId,
      });
      if (res?.ok && res.stats) {
        renderStats(res.stats);
      }
    });

    row.append(img, info, timeEl, delBtn);
    statsList.appendChild(row);
  }
}

async function hydrateState() {
  const [res, statsRes] = await Promise.all([
    ext.runtime.sendMessage({ type: "GET_STATE" }),
    ext.runtime.sendMessage({ type: "GET_STATS" }),
  ]);
  if (statsRes?.ok && statsRes.stats) {
    renderStats(statsRes.stats);
  }
  if (!res?.ok) return;

  const s = res.settings || {};
  serverUrlInput.value = s.serverUrl || "http://127.0.0.1:8080";
  if (s.masterToken && !masterTokenInput.value) {
    masterTokenInput.value = s.masterToken;
  }

  updateAuthPill(s);
  if (liveWsToggle) liveWsToggle.checked = s.enableLiveWs !== false;
  if (autoSyncToggle) autoSyncToggle.checked = s.autoSyncEnabled !== false;
  if (autoSyncInterval) autoSyncInterval.value = String(s.autoSyncIntervalSec || 30);
  renderWsStatus(res.ws || null);
  renderPairing(res.pairing || null);
  setSettingsExpanded(!s.hasAccessToken || Boolean(res.pairing));
  renderDownloads(res.downloads || []);
}

authPill.addEventListener("click", () => {
  setSettingsExpanded(!settingsExpanded);
});

toggleSettingsBtn.addEventListener("click", () => {
  setSettingsExpanded(!settingsExpanded);
});

toggleTokenVisBtn.addEventListener("click", () => {
  const isPwd = masterTokenInput.type === "password";
  masterTokenInput.type = isPwd ? "text" : "password";
  toggleTokenVisBtn.textContent = isPwd ? "Hide" : "Show";
});

clearUrlBtn.addEventListener("click", () => {
  urlInput.value = "";
  delete urlInput.dataset.titleHint;
  detectedHint.textContent = "";
  urlInput.focus();
});

addBtn.addEventListener("click", async () => {
  const url = urlInput.value.trim();
  if (!url) {
    urlInput.focus();
    return;
  }
  addBtn.disabled = true;
  addBtn.textContent = "Queueing...";
  try {
    const res = await ext.runtime.sendMessage({
      type: "ADD_MUSIC",
      url,
      title: urlInput.dataset.titleHint || "",
    });
    if (!res?.ok) {
      showAuthFeedback(res?.error || "Failed to start download", true);
      setSettingsExpanded(true);
    }
  } catch (err) {
    showAuthFeedback(err?.message || "Failed to queue download", true);
  } finally {
    addBtn.disabled = false;
    addBtn.textContent = "Add to Aaxion";
  }
});

clearDoneBtn.addEventListener("click", async () => {
  const res = await ext.runtime.sendMessage({ type: "CLEAR_COMPLETED" });
  if (res?.ok) {
    renderDownloads(res.downloads);
  }
});

document.querySelectorAll(".preset-chip[data-url]").forEach((chip) => {
  chip.addEventListener("click", () => {
    serverUrlInput.value = chip.dataset.url || "";
    showAuthFeedback("");
  });
});

autoDetectBtn?.addEventListener("click", async () => {
  autoDetectBtn.disabled = true;
  autoDetectBtn.textContent = "Probing...";
  showAuthFeedback("");
  await requestHostPermissionFor(serverUrlInput.value.trim());
  try {
    const res = await ext.runtime.sendMessage({
      type: "AUTO_DETECT_SERVER",
      preferredUrl: serverUrlInput.value.trim(),
    });
    if (!res?.ok) {
      showAuthFeedback(res?.error || "Could not reach any server", true);
      return;
    }
    serverUrlInput.value = res.serverUrl;
    showAuthFeedback(`Connected to ${res.serverUrl}`, false);
  } catch (err) {
    showAuthFeedback(err?.message || "Auto-detect failed", true);
  } finally {
    autoDetectBtn.disabled = false;
    autoDetectBtn.textContent = "Auto-Detect";
  }
});

saveAuthBtn.addEventListener("click", async () => {
  const serverUrl = serverUrlInput.value.trim();
  const masterToken = masterTokenInput.value.trim();
  saveAuthBtn.disabled = true;
  saveAuthBtn.textContent = masterToken ? "Generating..." : "Saving...";
  showAuthFeedback("");
  await requestHostPermissionFor(serverUrl);

  try {
    const res = await ext.runtime.sendMessage({
      type: "SAVE_AUTH",
      serverUrl,
      masterToken,
      generateToken: Boolean(masterToken),
    });
    if (!res?.ok) {
      showAuthFeedback(res?.error || "Failed to save auth settings", true);
      return;
    }
    if (res.serverUrl) {
      serverUrlInput.value = res.serverUrl;
    }
    updateAuthPill(res);
    showAuthFeedback(
      res.hasAccessToken
        ? `Access token generated via ${res.serverUrl || serverUrl}.`
        : "Server URL saved. Enter Master Token to authenticate.",
      false
    );
  } catch (err) {
    showAuthFeedback(err?.message || "Connection error", true);
  } finally {
    saveAuthBtn.disabled = false;
    saveAuthBtn.textContent = "Save & Generate Token";
  }
});

refreshTokenBtn.addEventListener("click", async () => {
  refreshTokenBtn.disabled = true;
  refreshTokenBtn.textContent = "...";
  showAuthFeedback("");
  try {
    const res = await ext.runtime.sendMessage({ type: "REFRESH_TOKEN" });
    if (!res?.ok) {
      showAuthFeedback(res?.error || "Refresh failed", true);
      return;
    }
    updateAuthPill(res);
    showAuthFeedback("Access token refreshed.", false);
  } catch (err) {
    showAuthFeedback(err?.message || "Refresh failed", true);
  } finally {
    refreshTokenBtn.disabled = false;
    refreshTokenBtn.textContent = "Refresh";
  }
});

openFullStatsBtn?.addEventListener("click", () => {
  ext.tabs.create({ url: ext.runtime.getURL("stats.html") });
});

copyStatsBtn?.addEventListener("click", async () => {
  showStatsFeedback("");
  try {
    const res = await ext.runtime.sendMessage({ type: "GET_STATS" });
    if (!res?.ok || !res.syncPayload) {
      showStatsFeedback("No stats payload available", true);
      return;
    }
    await navigator.clipboard.writeText(JSON.stringify(res.syncPayload, null, 2));
    showStatsFeedback(
      `Copied ${res.syncPayload.events.length} server-schema event(s) JSON.`,
      false
    );
  } catch (err) {
    showStatsFeedback(err?.message || "Failed to copy JSON", true);
  }
});

syncStatsBtn?.addEventListener("click", async () => {
  syncStatsBtn.disabled = true;
  syncStatsBtn.textContent = "Syncing...";
  showStatsFeedback("");
  try {
    const res = await ext.runtime.sendMessage({ type: "SYNC_STATS_TO_SERVER" });
    if (!res?.ok) {
      showStatsFeedback(res?.error || "Stats sync failed", true);
      return;
    }
    if (res.stats) renderStats(res.stats);
    showStatsFeedback(
      res.synced > 0
        ? `Synced ${res.synced} event(s)${res.artworksUploaded ? ` + ${res.artworksUploaded} artwork(s)` : ""}.`
        : "All stats already synced.",
      false
    );
  } catch (err) {
    showStatsFeedback(err?.message || "Sync failed", true);
  } finally {
    syncStatsBtn.disabled = false;
    syncStatsBtn.textContent = "Sync";
  }
});

clearStatsBtn?.addEventListener("click", async () => {
  const res = await ext.runtime.sendMessage({ type: "CLEAR_STATS" });
  if (res?.ok && res.stats) {
    renderStats(res.stats);
    showStatsFeedback("Local listening stats cleared.", false);
  }
});

pairConnectBtn?.addEventListener("click", async () => {
  const serverUrl = serverUrlInput.value.trim();
  pairConnectBtn.disabled = true;
  pairConnectBtn.textContent = "Opening Link...";
  showAuthFeedback("");
  await requestHostPermissionFor(serverUrl);
  try {
    const res = await ext.runtime.sendMessage({
      type: "START_PAIRING",
      serverUrl,
    });
    if (!res?.ok) {
      showAuthFeedback(res?.error || "Could not start browser pairing.", true);
      return;
    }
    if (res.serverUrl) serverUrlInput.value = res.serverUrl;
    renderPairing({ status: "pending", approveUrl: res.approveUrl, expiresAtMs: res.expiresAtMs });
  } catch (err) {
    showAuthFeedback(err?.message || "Failed to start pairing", true);
  } finally {
    pairConnectBtn.disabled = false;
    pairConnectBtn.textContent = "Connect via Browser (Magic Link)";
  }
});

openPairLinkBtn?.addEventListener("click", () => {
  if (currentPairUrl) ext.tabs.create({ url: currentPairUrl });
});

cancelPairBtn?.addEventListener("click", async () => {
  await ext.runtime.sendMessage({ type: "CANCEL_PAIRING" });
  renderPairing(null);
});

disconnectBtn?.addEventListener("click", async () => {
  await ext.runtime.sendMessage({ type: "DISCONNECT_AUTH" });
  masterTokenInput.value = "";
  showAuthFeedback("Disconnected extension.", false);
  await hydrateState();
});

ext.runtime.onMessage.addListener((msg) => {
  if (msg?.type === "DOWNLOADS_UPDATED") {
    renderDownloads(msg.downloads);
    hydrateState();
  } else if (msg?.type === "STATS_UPDATED") {
    renderStats(msg.stats);
  } else if (msg?.type === "WS_STATUS_UPDATED") {
    renderWsStatus(msg.ws || null);
  } else if (msg?.type === "PAIRING_UPDATED") {
    renderPairing(msg.pairing || null);
    if (msg.connected) {
      showAuthFeedback("Connected with scoped extension API key!", false);
      hydrateState();
    }
  }
});

hydrateState();
detectActiveTabMedia();
