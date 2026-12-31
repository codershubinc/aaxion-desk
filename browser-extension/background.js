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
