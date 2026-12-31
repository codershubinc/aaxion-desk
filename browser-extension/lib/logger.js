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

