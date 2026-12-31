const ext = typeof browser !== "undefined" ? browser : chrome;

const metaLine = document.getElementById("metaLine");
const wsPill = document.getElementById("wsPill");
const countPill = document.getElementById("countPill");
const levelFilter = document.getElementById("levelFilter");
const sourceFilter = document.getElementById("sourceFilter");
const searchInput = document.getElementById("searchInput");
const grantWsBtn = document.getElementById("grantWsBtn");
const probeBtn = document.getElementById("probeBtn");
const reconnectBtn = document.getElementById("reconnectBtn");
const refreshBtn = document.getElementById("refreshBtn");
const copyBtn = document.getElementById("copyBtn");
const downloadBtn = document.getElementById("downloadBtn");
const clearBtn = document.getElementById("clearBtn");
const permBanner = document.getElementById("permBanner");
const feedback = document.getElementById("feedback");
const logsTbody = document.getElementById("logsTbody");

let allLogs = [];

function showFeedback(msg, isErr = false) {
  if (!msg) {
    feedback.className = "feedback";
    feedback.textContent = "";
    return;
  }
  feedback.textContent = msg;
  feedback.className = `feedback visible ${isErr ? "err" : "ok"}`;
}

function fmtTs(ts) {
  try {
    return new Date(ts).toISOString().replace("T", " ").slice(0, 23);
  } catch (_) {
    return String(ts || "");
  }
}

function updateWsPill(ws) {
  const st = ws?.status || "unknown";
  wsPill.title = ws?.error || ws?.url || "";
  if (st === "connected") {
    wsPill.className = "pill ok";
    wsPill.textContent = "WS: live";
  } else if (st === "connecting") {
    wsPill.className = "pill warn";
    wsPill.textContent = "WS: connecting";
  } else if (st === "disabled") {
    wsPill.className = "pill";
    wsPill.textContent = "WS: disabled";
  } else {
    wsPill.className = "pill err";
    wsPill.textContent = `WS: offline${ws?.error ? " (" + ws.error + ")" : ""}`;
  }
}

function getFilteredLogs() {
  const lvl = levelFilter.value;
  const src = sourceFilter.value;
  const q = searchInput.value.trim().toLowerCase();
  return allLogs
    .slice()
    .reverse()
    .filter((entry) => {
      if (lvl === "error" && entry.level !== "error") return false;
      if (lvl === "warn" && entry.level !== "warn" && entry.level !== "error") return false;
      if (lvl === "info" && entry.level !== "info") return false;
      if (src !== "all" && entry.source !== src) return false;
      if (!q) return true;
      return `${entry.source} ${entry.message} ${entry.detail || ""}`.toLowerCase().includes(q);
    });
}

function formatAsText(entries) {
  return entries
    .slice()
    .reverse()
    .map((e) => {
      const base = `[${fmtTs(e.ts)}] [${String(e.level || "info").toUpperCase()}] [${e.source || "Runtime"}] ${e.message || ""}`;
      return e.detail ? `${base}\n    ${e.detail}` : base;
    })
    .join("\n");
}

function renderLogs() {
  const filtered = getFilteredLogs();
  countPill.textContent = `${filtered.length} / ${allLogs.length} entries`;
  logsTbody.innerHTML = "";
  if (filtered.length === 0) {
    logsTbody.innerHTML = '<tr><td colspan="4" class="empty">No matching log entries yet.</td></tr>';
    return;
  }
  for (const e of filtered) {
    const tr = document.createElement("tr");

    const tdTime = document.createElement("td");
    tdTime.textContent = fmtTs(e.ts);

    const tdLvl = document.createElement("td");
    const badge = document.createElement("span");
    const lvl = e.level === "error" || e.level === "warn" ? e.level : "info";
    badge.className = `lvl lvl-${lvl}`;
    badge.textContent = lvl;
    tdLvl.appendChild(badge);

    const tdSrc = document.createElement("td");
    tdSrc.textContent = e.source || "Runtime";

    const tdMsg = document.createElement("td");
    const msgDiv = document.createElement("div");
    msgDiv.textContent = e.message || "";
    tdMsg.appendChild(msgDiv);
    if (e.detail) {
      const dDiv = document.createElement("div");
      dDiv.className = "detail";
      dDiv.textContent = e.detail;
      tdMsg.appendChild(dDiv);
    }

    tr.append(tdTime, tdLvl, tdSrc, tdMsg);
    logsTbody.appendChild(tr);
  }
}

async function loadLogs() {
  try {
    const res = await ext.runtime.sendMessage({ type: "GET_LOGS" });
    if (!res?.ok) {
      showFeedback(res?.error || "Failed to load logs", true);
      return;
    }
    allLogs = Array.isArray(res.logs) ? res.logs : [];
    const s = res.settings || {};
    const scopes = Array.isArray(s.tokenScopes) && s.tokenScopes.length ? s.tokenScopes.join(", ") : "none";
    const origins = Array.isArray(res.grantedOrigins) ? res.grantedOrigins : [];
    const hasWsPerm = origins.includes("ws://*/*") || origins.includes("<all_urls>");
    const hasWssPerm = origins.includes("wss://*/*") || origins.includes("<all_urls>");
    metaLine.textContent = `Server: ${s.serverUrl || "?"} · Auth: ${s.authMode || "none"} · User: ${s.pairedUsername || "-"} · Scopes: ${scopes} · WS perm: ${hasWsPerm && hasWssPerm ? "yes" : "MISSING"}`;
    if (!hasWsPerm || !hasWssPerm) {
      permBanner.style.display = "block";
      permBanner.textContent = `Missing WebSocket host permission (${!hasWsPerm ? "ws://*/*" : ""}${!hasWsPerm && !hasWssPerm ? ", " : ""}${!hasWssPerm ? "wss://*/*" : ""}) — Zen/Firefox MV3 does not auto-grant new host_permissions on update. Click "Grant WS Perm" above, then reconnect.`;
      grantWsBtn.style.display = "inline-block";
    } else {
      permBanner.style.display = "none";
      grantWsBtn.style.display = "none";
    }
    updateWsPill(res.ws);
    renderLogs();
  } catch (err) {
    showFeedback(err?.message || "Failed to load logs", true);
  }
}

levelFilter.addEventListener("change", renderLogs);
sourceFilter.addEventListener("change", renderLogs);
searchInput.addEventListener("input", renderLogs);
refreshBtn.addEventListener("click", loadLogs);

grantWsBtn.addEventListener("click", async () => {
  try {
    if (!ext.permissions?.request) {
      showFeedback("Browser permissions API unavailable.", true);
      return;
    }
    const granted = await ext.permissions.request({ origins: ["ws://*/*", "wss://*/*"] });
    if (granted) {
      showFeedback("Granted ws://*/* & wss://*/*. Reconnecting WebSocket...", false);
      await ext.runtime.sendMessage({ type: "RECONNECT_WS" });
    } else {
      showFeedback("WebSocket host permission was declined.", true);
    }
    setTimeout(loadLogs, 500);
  } catch (err) {
    showFeedback(err?.message || "Failed to request WS permission", true);
  }
});

probeBtn.addEventListener("click", async () => {
  probeBtn.disabled = true;
  showFeedback("Running ping + WebSocket probe across candidate hosts...", false);
  try {
    const res = await ext.runtime.sendMessage({ type: "DIAG_WS_PROBE" });
    if (res?.ok && Array.isArray(res.results)) {
      const okOne = res.results.find((r) => r.wsOk);
      if (okOne) {
        showFeedback(`WS reachable via ${okOne.base} (${okOne.wsDetail}).`, false);
      } else {
        const summary = res.results.map((r) => `${r.base}: ping=${r.pingOk ? "OK" : "FAIL"}, ws=${r.wsDetail}`).join(" | ");
        showFeedback(`Probe failed — ${summary}`, true);
      }
    } else {
      showFeedback(res?.error || "Probe failed.", true);
    }
    setTimeout(loadLogs, 300);
  } catch (err) {
    showFeedback(err?.message || "Probe failed.", true);
  } finally {
    probeBtn.disabled = false;
  }
});

reconnectBtn.addEventListener("click", async () => {
  reconnectBtn.disabled = true;
  try {
    const res = await ext.runtime.sendMessage({ type: "RECONNECT_WS" });
    if (res?.ok) {
      updateWsPill(res.ws);
      showFeedback(res.ws?.error ? `Reconnect error: ${res.ws.error}` : "Triggered WebSocket reconnect.", Boolean(res.ws?.error));
    }
    setTimeout(loadLogs, 800);
  } finally {
    reconnectBtn.disabled = false;
  }
});

copyBtn.addEventListener("click", async () => {
  const txt = formatAsText(getFilteredLogs());
  try {
    await navigator.clipboard.writeText(txt || "(empty log)");
    showFeedback("Copied filtered logs to clipboard.", false);
  } catch (err) {
    showFeedback(err?.message || "Failed to copy logs", true);
  }
});

downloadBtn.addEventListener("click", () => {
  const txt = formatAsText(allLogs) || "(no logs recorded)";
  const blob = new Blob([txt + "\n"], { type: "text/plain;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = `aaxion-extension-${new Date().toISOString().slice(0, 10)}.log`;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  showFeedback("Downloaded extension .log file.", false);
});

clearBtn.addEventListener("click", async () => {
  const res = await ext.runtime.sendMessage({ type: "CLEAR_LOGS" });
  if (res?.ok) {
    allLogs = [];
    renderLogs();
    showFeedback("Cleared extension logs.", false);
  }
});

ext.runtime.onMessage.addListener((msg) => {
  if (msg?.type === "LOGS_UPDATED" && msg.entry) {
    allLogs.push(msg.entry);
    if (allLogs.length > 400) allLogs = allLogs.slice(-400);
    renderLogs();
  } else if (msg?.type === "WS_STATUS_UPDATED") {
    updateWsPill(msg.ws);
  }
});

loadLogs();
