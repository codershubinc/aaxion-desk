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
  const candidates = buildCandidateServerUrls(settings.serverUrl);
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

