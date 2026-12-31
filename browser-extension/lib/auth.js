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

