(() => {
  // VOID/SafariExtension/Sources/ui/options.js
  var el = (id) => document.getElementById(id);
  var SETTINGS_KEYS = ["protectionEnabled", "cosmeticFilteringEnabled", "heuristicDetectionEnabled", "cleanupContainersEnabled", "hideNotificationBadge"];
  function formatCount(value) {
    const number = Number(value) || 0;
    if (number >= 1e6) return `${(number / 1e6).toFixed(1)}M`;
    if (number >= 1e4) return `${Math.round(number / 1e3)}k`;
    return number.toLocaleString();
  }
  async function load() {
    const state = await browser.runtime.sendMessage({ type: "void:get-stats" });
    if (!state) return;
    const { stats, settings, exceptions } = state;
    const network = stats.network || 0;
    const cosmetic = (stats.cosmetic || 0) + (stats.heuristic || 0);
    const tracker = stats.tracker || 0;
    el("total").textContent = formatCount(network + cosmetic + tracker);
    el("network-total").textContent = formatCount(network);
    el("element-total").textContent = formatCount(cosmetic);
    el("protection").checked = settings.protectionEnabled !== false;
    el("cosmetic").checked = settings.cosmeticFilteringEnabled !== false;
    el("heuristic").checked = settings.heuristicDetectionEnabled !== false;
    el("cleanup").checked = settings.cleanupContainersEnabled !== false;
    el("badge").checked = settings.hideNotificationBadge !== true;
    el("aggressiveness").value = settings.aggressiveness || "balanced";
    el("custom-rules").value = settings.customRules || "";
    el("custom-status").textContent = `${(settings.customRules || "").split("\n").filter((line) => line.trim() && !line.trim().startsWith("!")).length} rule line(s)`;
    const supported = state.networkStats?.supported;
    const badge = el("measurement-badge");
    const dot = el("measurement-dot");
    if (supported === true) {
      dot.className = "dot";
      badge.textContent = "measured";
      el("measurement").textContent = "Safari reports which rules matched each request.";
    } else if (supported === false) {
      dot.className = "dot warn";
      badge.textContent = "partial";
      el("measurement").textContent = "Safari does not expose matched rules here; network counts are unavailable and element counts remain exact.";
    } else {
      dot.className = "dot warn";
      badge.textContent = "pending";
      el("measurement").textContent = "No measurement yet. Open a page to start.";
    }
    renderExceptions(exceptions || []);
    renderSites(stats.sites || {});
    drawChart(stats.days || {});
    el("version").textContent = browser.runtime.getManifest().version;
  }
  function renderExceptions(exceptions) {
    const body = el("exceptions");
    if (!exceptions.length) {
      body.innerHTML = '<tr><td colspan="2" class="empty">No paused sites.</td></tr>';
      return;
    }
    body.innerHTML = "";
    for (const domain of exceptions) {
      const row = document.createElement("tr");
      const cell = document.createElement("td");
      cell.textContent = domain;
      const actionCell = document.createElement("td");
      actionCell.style.textAlign = "right";
      const button = document.createElement("button");
      button.className = "ghost";
      button.textContent = "Resume";
      button.addEventListener("click", async () => {
        await browser.runtime.sendMessage({ type: "void:set-paused", domain, paused: false });
        load();
      });
      actionCell.appendChild(button);
      row.append(cell, actionCell);
      body.appendChild(row);
    }
  }
  function renderSites(sites) {
    const entries = Object.entries(sites).sort((a, b) => b[1].total - a[1].total).slice(0, 10);
    const body = el("sites");
    if (!entries.length) {
      body.innerHTML = '<tr><td colspan="3" class="empty">No data yet.</td></tr>';
      return;
    }
    body.innerHTML = "";
    for (const [domain, value] of entries) {
      const row = document.createElement("tr");
      const name = document.createElement("td");
      name.textContent = domain;
      const total = document.createElement("td");
      total.className = "num";
      total.textContent = formatCount(value.total);
      const last = document.createElement("td");
      last.className = "num";
      last.textContent = value.lastSeen ? new Date(value.lastSeen).toLocaleDateString() : "\u2014";
      row.append(name, total, last);
      body.appendChild(row);
    }
  }
  function drawChart(days) {
    const canvas = el("chart");
    const context = canvas.getContext("2d");
    if (!context) return;
    const width = canvas.width;
    const height = canvas.height;
    context.clearRect(0, 0, width, height);
    const keys = Object.keys(days).sort().slice(-14);
    const values = keys.map((key) => {
      const bucket = days[key];
      return (bucket.network || 0) + (bucket.cosmetic || 0) + (bucket.heuristic || 0) + (bucket.tracker || 0);
    });
    const max = Math.max(1, ...values);
    const barWidth = width / Math.max(1, values.length);
    const style = getComputedStyle(document.documentElement);
    const accent = style.getPropertyValue("--void-accent").trim() || "#7c6cff";
    const muted = style.getPropertyValue("--void-line").trim() || "rgba(255,255,255,0.08)";
    context.strokeStyle = muted;
    context.lineWidth = 1;
    context.beginPath();
    context.moveTo(0, height - 1);
    context.lineTo(width, height - 1);
    context.stroke();
    values.forEach((value, index) => {
      const barHeight = Math.max(2, value / max * (height - 12));
      const x = index * barWidth + barWidth * 0.2;
      const y = height - barHeight;
      context.fillStyle = accent;
      context.globalAlpha = index === values.length - 1 ? 1 : 0.55;
      context.fillRect(x, y, Math.max(3, barWidth * 0.6), barHeight);
    });
    context.globalAlpha = 1;
  }
  async function updateSettings(patch) {
    await browser.runtime.sendMessage({ type: "void:update-settings", settings: patch });
    load();
  }
  for (const key of SETTINGS_KEYS) {
    const map = {
      protectionEnabled: "protection",
      cosmeticFilteringEnabled: "cosmetic",
      heuristicDetectionEnabled: "heuristic",
      cleanupContainersEnabled: "cleanup",
      hideNotificationBadge: "badge"
    };
    el(map[key]).addEventListener("change", (event) => {
      updateSettings({ [key]: key === "hideNotificationBadge" ? !event.target.checked : event.target.checked });
    });
  }
  el("aggressiveness").addEventListener("change", (event) => updateSettings({ aggressiveness: event.target.value }));
  el("save-rules").addEventListener("click", async () => {
    const rules = el("custom-rules").value;
    await browser.runtime.sendMessage({ type: "void:update-settings", settings: { customRules: rules } });
    toast("Custom rules applied");
    load();
  });
  el("clear").addEventListener("click", async () => {
    await browser.runtime.sendMessage({ type: "void:clear-stats" });
    toast("Local statistics deleted");
    load();
  });
  function toast(message) {
    const node = document.createElement("div");
    node.className = "toast visible";
    node.textContent = message;
    document.body.appendChild(node);
    setTimeout(() => node.classList.remove("visible"), 2e3);
    setTimeout(() => node.remove(), 2400);
  }
  load().catch(() => {
    el("measurement").textContent = "Extension background is unavailable. Reload the page.";
  });
})();
