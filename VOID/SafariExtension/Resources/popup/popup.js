(() => {
  // VOID/SafariExtension/Sources/core/constants.js
  var MESSAGE = {
    getState: "void:get-state",
    state: "void:state",
    recordEvents: "void:record-events",
    setPaused: "void:set-paused",
    reportIssue: "void:report-issue",
    refreshRules: "void:refresh-rules",
    statsUpdate: "void:stats-update",
    settingsChanged: "void:settings-changed"
  };

  // VOID/SafariExtension/Sources/ui/popup.js
  var el = (id) => document.getElementById(id);
  var currentTab = null;
  var currentHost = "";
  async function activeTab() {
    const tabs = await browser.tabs.query({ active: true, currentWindow: true });
    return tabs?.[0] ?? null;
  }
  function hostOf(url) {
    try {
      return new URL(url).hostname.toLowerCase();
    } catch {
      return "";
    }
  }
  function formatCount(value) {
    const number = Number(value) || 0;
    if (number >= 1e6) return `${(number / 1e6).toFixed(1)}M`;
    if (number >= 1e4) return `${Math.round(number / 1e3)}k`;
    return number.toLocaleString();
  }
  async function refresh() {
    currentTab = await activeTab();
    currentHost = hostOf(currentTab?.url || "");
    el("site").textContent = currentHost || "this page";
    const state = await browser.runtime.sendMessage({ type: MESSAGE.getState, domain: currentHost });
    if (!state) return;
    const totals = state.totals || {};
    const stats = await browser.runtime.sendMessage({ type: "void:get-stats" });
    const today = stats?.stats?.days?.[(/* @__PURE__ */ new Date()).toISOString().slice(0, 10)] || {};
    const todayTotal = (today.network || 0) + (today.cosmetic || 0) + (today.heuristic || 0) + (today.tracker || 0);
    el("today-total").textContent = formatCount(todayTotal);
    el("network").textContent = formatCount(today.network || 0);
    el("cosmetic").textContent = formatCount((today.cosmetic || 0) + (today.heuristic || 0));
    el("tracker").textContent = formatCount(today.tracker || 0);
    const paused = Boolean(state.paused);
    el("pause-toggle").checked = !paused;
    el("site-detail").textContent = paused ? "Paused \u2014 nothing is filtered on this site" : "All VOID rules apply";
    const supported = stats?.networkStats?.supported;
    const networkDot = el("network-dot");
    const networkBadge = el("network-badge");
    const networkStatus = el("network-status");
    if (supported === true) {
      networkDot.className = "dot";
      networkBadge.textContent = "measured";
      networkStatus.textContent = `${formatCount(stats.networkStats.matched || 0)} network requests matched by rule`;
    } else if (supported === false) {
      networkDot.className = "dot warn";
      networkBadge.textContent = "partial";
      networkStatus.textContent = "Safari did not expose matched rules; counts cover element blocking only";
    } else {
      networkDot.className = "dot warn";
      networkBadge.textContent = "pending";
      networkStatus.textContent = "Waiting for the first measurement";
    }
    el("rule-pack").textContent = state.activeVersion || "bundled pack";
    el("pause-toggle").dataset.host = currentHost;
    el("pause-toggle").dataset.total = String(totals.blocked || 0);
  }
  el("pause-toggle").addEventListener("change", async (event) => {
    const paused = !event.target.checked;
    await browser.runtime.sendMessage({ type: MESSAGE.setPaused, domain: currentHost, paused });
    el("site-detail").textContent = paused ? "Paused \u2014 nothing is filtered on this site" : "All VOID rules apply";
    if (currentTab?.id) {
      browser.tabs.reload(currentTab.id).catch(() => {
      });
    }
  });
  el("report").addEventListener("click", async () => {
    await browser.runtime.sendMessage({
      type: MESSAGE.reportIssue,
      domain: currentHost,
      note: "reported from popup"
    });
    toast("Saved locally. No data left your Mac.");
  });
  el("open-options").addEventListener("click", () => {
    browser.runtime.openOptionsPage();
  });
  el("safari-settings").addEventListener("click", (event) => {
    event.preventDefault();
    browser.tabs.create({ url: "x-apple.systempreferences:com.apple.Safari-Settings.extension" }).catch(() => {
    });
  });
  function toast(message) {
    const node = document.createElement("div");
    node.className = "toast visible";
    node.textContent = message;
    document.body.appendChild(node);
    setTimeout(() => node.classList.remove("visible"), 2200);
    setTimeout(() => node.remove(), 2600);
  }
  refresh().catch(() => {
    el("site").textContent = "unavailable";
  });
})();
