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
  var HEURISTIC_THRESHOLDS = {
    strict: 0.48,
    balanced: 0.62,
    conservative: 0.9
  };
  var PROTECTED_TAGS = /* @__PURE__ */ new Set([
    "HTML",
    "BODY",
    "MAIN",
    "ARTICLE",
    "HEADER",
    "FOOTER",
    "NAV",
    "FORM",
    "VIDEO",
    "AUDIO",
    "CANVAS",
    "INPUT",
    "BUTTON",
    "SELECT",
    "TEXTAREA"
  ]);
  var AD_HOSTS = [
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adnxs.com",
    "adsrvr.org",
    "rubiconproject.com",
    "pubmatic.com",
    "openx.net",
    "criteo.com",
    "criteo.net",
    "taboola.com",
    "outbrain.com",
    "amazon-adsystem.com",
    "adsafeprotected.com",
    "moatads.com",
    "teads.tv",
    "spotx.tv",
    "smartadserver.com",
    "casalemedia.com",
    "33across.com",
    "sharethrough.com",
    "mgid.com",
    "revcontent.com",
    "adform.net",
    "zedo.com",
    "gumgum.com",
    "triplelift.com",
    "indexexchange.com"
  ];
  var AD_PATH_PATTERNS = [
    "/ads/",
    "/adserver/",
    "/adservice/",
    "/pagead/",
    "/gampad/",
    "/pubads/",
    "/adframe/",
    "/adbox/",
    "/banner/",
    "/sponsored/",
    "/prebid",
    "/vast.xml",
    "/vmap.xml"
  ];
  var AD_TOKENS = [
    "advertisement",
    "advertising",
    "advert",
    "ad-slot",
    "ad_slot",
    "adslot",
    "adunit",
    "ad-unit",
    "adcontainer",
    "ad-container",
    "ad-wrapper",
    "adwrapper",
    "ad-banner",
    "adbanner",
    "ad-leaderboard",
    "ad-rectangle",
    "ad-skyscraper",
    "ad-placeholder",
    "adsbygoogle",
    "google-ads",
    "googlead",
    "dfp-ad",
    "gpt-ad",
    "div-gpt-ad",
    "native-ad",
    "sponsored",
    "sponsor",
    "promoted",
    "paid-content",
    "partner-content",
    "taboola",
    "outbrain",
    "zergnet",
    "revcontent",
    "adzone",
    "ad-zone",
    "adsense",
    "adserver",
    "promo",
    "promotion",
    "sponsored-content",
    "ad-rect",
    "adbox"
  ];
  var CONTENT_TOKENS = [
    "article",
    "content",
    "comment",
    "story",
    "post-body",
    "entry-content",
    "newsletter",
    "search-results",
    "product-gallery",
    "player",
    "video-player",
    "cookie",
    "consent",
    "login",
    "signin",
    "checkout",
    "cart"
  ];
  var SPONSORED_TEXT = [
    "sponsored",
    "advertisement",
    "advertising",
    "promoted",
    "paid post",
    "publicit\xE9",
    "annonce",
    "anzeige",
    "werbung",
    "publicidad",
    "anuncio",
    "sponsorizzato",
    "reclame",
    "advertorial"
  ];

  // VOID/SafariExtension/Sources/core/custom-rules.js
  var MAX_SELECTOR_LENGTH = 512;
  function compileCustomRules(text) {
    const dnr = [];
    const cosmetic = [];
    const issues = [];
    const lines = String(text ?? "").split("\n");
    for (let index = 0; index < lines.length; index += 1) {
      const line = lines[index].trim();
      if (!line || line.startsWith("!")) continue;
      if (line.includes("##") || line.includes("#@#")) {
        const parsed2 = parseCosmetic(line);
        if (typeof parsed2 === "string") issues.push({ line: index + 1, message: parsed2 });
        else cosmetic.push(parsed2);
        continue;
      }
      if (line.includes("$")) {
        issues.push({ line: index + 1, message: "rule options ($) are not supported" });
        continue;
      }
      const parsed = parseNetwork(line);
      if (typeof parsed === "string") issues.push({ line: index + 1, message: parsed });
      else dnr.push(parsed);
    }
    return { dnr, cosmetic, issues };
  }
  function parseNetwork(line) {
    let body = line;
    let exception = false;
    if (body.startsWith("@@")) {
      exception = true;
      body = body.slice(2);
    }
    if (!body) return "empty rule";
    let filter = null;
    if (body.startsWith("||")) {
      const host = body.slice(2).replace(/\^$/, "").toLowerCase();
      if (!isHost(host)) return "not a valid host";
      filter = `||${host}^`;
    } else if (body.startsWith("|")) {
      const url = body.slice(1);
      if (!url.includes("://")) return "a | rule needs a full URL";
      filter = `|${url}`;
    } else if (body.startsWith("/")) {
      if (body.length <= 2) return "empty path rule";
      if (body.endsWith("/")) return "regular expressions are not supported";
      filter = body;
    } else if (isHost(body.toLowerCase())) {
      filter = `||${body.toLowerCase()}^`;
    } else if (body.length >= 3 && body.includes(".")) {
      filter = body;
    } else {
      return "unrecognised rule syntax";
    }
    return {
      priority: exception ? 500 : 400,
      action: { type: exception ? "allow" : "block" },
      condition: { urlFilter: filter }
    };
  }
  function parseCosmetic(line) {
    const marker = line.includes("#@#") ? "#@#" : "##";
    const at = line.indexOf(marker);
    if (at === -1) return "not a cosmetic rule";
    const domainPart = line.slice(0, at).trim();
    const selector = line.slice(at + marker.length).trim();
    const exception = marker === "#@#" || domainPart.startsWith("@@");
    if (!selector) return "missing selector";
    if (selector.length > MAX_SELECTOR_LENGTH) return "selector too long";
    if (!isBalancedSelector(selector)) return "unbalanced selector";
    const domains = [];
    const exclude = [];
    const cleaned = domainPart.replace(/^@@/, "");
    for (const entry of cleaned.split(",")) {
      const domain = entry.trim().toLowerCase();
      if (!domain) continue;
      if (domain.startsWith("~")) exclude.push(domain.slice(1));
      else domains.push(domain);
    }
    return { selector, domains, exclude, exception };
  }
  function cosmeticRuleApplies(rule, hostname2) {
    const host = String(hostname2 || "").toLowerCase();
    const matches = (domain) => host === domain || host.endsWith(`.${domain}`);
    if (rule.exclude.some(matches)) return false;
    if (!rule.domains.length) return true;
    return rule.domains.some(matches);
  }
  function selectorsForCustomRules(text, hostname2) {
    const { cosmetic } = compileCustomRules(text);
    const exceptions = new Set(
      cosmetic.filter((rule) => rule.exception && cosmeticRuleApplies(rule, hostname2)).map((rule) => rule.selector)
    );
    return cosmetic.filter((rule) => !rule.exception && cosmeticRuleApplies(rule, hostname2)).map((rule) => rule.selector).filter((selector) => !exceptions.has(selector));
  }
  function isHost(value) {
    if (!value || value.length > 253 || !value.includes(".")) return false;
    return /^[a-z0-9.-]+$/.test(value);
  }
  function isBalancedSelector(selector) {
    if (selector.includes("\n")) return false;
    let depth = 0;
    let quote = null;
    for (const character of selector) {
      if (quote) {
        if (character === quote) quote = null;
        continue;
      }
      if (character === '"' || character === "'") quote = character;
      else if (character === "[" || character === "(") depth += 1;
      else if (character === "]" || character === ")") {
        depth -= 1;
        if (depth < 0) return false;
      }
    }
    return depth === 0 && quote === null;
  }

  // VOID/SafariExtension/Sources/engine/classifier.js
  var MAX_TEXT_LENGTH_FOR_AD = 400;
  var MIN_TEXT_LENGTH_FOR_CONTENT = 600;
  var TEXT_SCAN_LIMIT = MIN_TEXT_LENGTH_FOR_CONTENT + 1;
  var MAX_SCANNED_CHILDREN = 12;
  var STRONG_AD_TOKENS = /* @__PURE__ */ new Set([
    "advertisement",
    "adsbygoogle",
    "ad-slot",
    "ad_slot",
    "adslot",
    "adunit",
    "ad-unit",
    "adcontainer",
    "ad-container",
    "ad-wrapper",
    "adwrapper",
    "ad-banner",
    "adbanner",
    "ad-leaderboard",
    "ad-rectangle",
    "ad-skyscraper",
    "ad-placeholder",
    "dfp-ad",
    "gpt-ad",
    "div-gpt-ad",
    "adzone",
    "ad-zone",
    "adserver",
    "taboola",
    "outbrain",
    "zergnet",
    "revcontent",
    "native-ad",
    "partner-content",
    "paid-content"
  ]);
  function scoreElement(element) {
    if (!element || !element.tagName) return { score: 0, reasons: ["no-element"], hardMarker: false };
    const reasons = [];
    let score = 0;
    let negative = 0;
    let hardMarker = false;
    const tokens = new Set(identityTokens(element));
    const tag = element.tagName.toLowerCase();
    const adToken = AD_TOKENS.find((token) => tokens.has(token) || tokens.has(token.replace(/-/g, "")));
    if (adToken) {
      score += STRONG_AD_TOKENS.has(adToken) ? 0.7 : 0.45;
      reasons.push(`token:${adToken}`);
    }
    if (hasAdDataAttribute(element)) {
      score += 0.55;
      hardMarker = true;
      reasons.push("data-ad-attribute");
    }
    if (tag === "iframe") {
      const src = element.getAttribute("src") || "";
      const host = hostOf(src);
      if (host && AD_HOSTS.some((ad) => host === ad || host.endsWith(`.${ad}`))) {
        score += 0.75;
        hardMarker = true;
        reasons.push(`iframe-host:${host}`);
      } else if (AD_PATH_PATTERNS.some((path) => src.includes(path))) {
        score += 0.55;
        reasons.push("iframe-path");
      }
    }
    if (tag === "img") {
      const src = element.getAttribute("src") || "";
      const width = Number(element.getAttribute("width"));
      const height = Number(element.getAttribute("height"));
      if (width === 1 && height === 1 || /(^|\/)(1x1|pixel|beacon|track|spacer|clear)\.(gif|png|jpe?g)/i.test(src)) {
        score += 0.85;
        hardMarker = true;
        reasons.push("pixel-pattern");
      }
    }
    const inlineStyle = (element.getAttribute("style") || "").toLowerCase();
    if (/position\s*:\s*(fixed|sticky)/.test(inlineStyle)) {
      score += 0.1;
      reasons.push("positioned-overlay");
    }
    if (tokens.has("sticky") || tokens.has("floating") || tokens.has("fixed")) {
      score += 0.08;
      reasons.push("floating-token");
    }
    const label = `${element.getAttribute("aria-label") || ""} ${element.getAttribute("title") || ""}`.toLowerCase();
    if (label.trim() && SPONSORED_TEXT.some((word) => label.includes(word))) {
      score += 0.4;
      reasons.push("aria-label-sponsored");
    }
    const text = boundedText(element, TEXT_SCAN_LIMIT);
    if (text.length > 0 && text.length < MAX_TEXT_LENGTH_FOR_AD) {
      const lowered = text.text.toLowerCase();
      if (SPONSORED_TEXT.some((word) => lowered.startsWith(word) || lowered.includes(`${word}:`))) {
        score += 0.25;
        reasons.push("sponsored-text");
      }
    }
    if (score > 0 && (element.childElementCount || 0) <= MAX_SCANNED_CHILDREN) {
      const links = element.querySelectorAll("a[href]").length;
      const images = element.querySelectorAll("img").length;
      if (images === 1 && links === 1 && text.length < 80) {
        score += 0.08;
        reasons.push("single-image-link");
      }
    }
    if (parentHasAdToken(element)) {
      score += 0.2;
      reasons.push("ad-parent");
    }
    if (CONTENT_TOKENS.some((token) => tokens.has(token))) {
      negative += 0.25;
      reasons.push("content-token");
    }
    if (text.length > MIN_TEXT_LENGTH_FOR_CONTENT) {
      negative += 0.3;
      reasons.push("long-text");
    }
    if (score > 0 && element.querySelector("article, main, video[controls], form")) {
      negative += 0.35;
      reasons.push("contains-primary-content");
    }
    if (["main", "article", "nav", "header", "footer"].includes(tag)) {
      negative += 0.5;
      reasons.push("semantic-tag");
    }
    if (score > 0 && element.querySelector("input, textarea, select")) {
      negative += 0.15;
      reasons.push("contains-form-controls");
    }
    const finalScore = Math.max(0, Math.min(1, score - negative));
    return {
      score: Number(finalScore.toFixed(3)),
      reasons,
      hardMarker: hardMarker && negative < 0.5
    };
  }
  function classify(element, threshold) {
    const result = scoreElement(element);
    const hide = result.hardMarker ? result.score >= 0.5 : result.score >= threshold;
    return { ...result, hide };
  }
  function identityTokens(element) {
    let parts = `${element.id || ""} ${typeof element.className === "string" ? element.className : ""}`;
    const attributes = typeof element.getAttributeNames === "function" ? element.getAttributeNames() : [];
    for (const attribute of attributes) {
      if (attribute.startsWith("data-") && attribute !== "data-testid") {
        parts += ` ${attribute.slice(5)}`;
      }
    }
    const tokens = parts.toLowerCase().split(/[\s_:]+/).filter(Boolean);
    for (const token of [...tokens]) {
      if (token.includes("-")) {
        for (const segment of token.split("-")) {
          if (segment) tokens.push(segment);
        }
      }
    }
    return tokens;
  }
  function hasAdDataAttribute(element) {
    if (typeof element.hasAttribute !== "function") return false;
    return [
      "data-ad",
      "data-ads",
      "data-ad-slot",
      "data-ad-client",
      "data-ad-unit",
      "data-ad-unit-path",
      "data-advertisement",
      "data-adzone",
      "data-google-query-id",
      "data-ad-region",
      "data-ad-position"
    ].some((attribute) => element.hasAttribute(attribute));
  }
  function parentHasAdToken(element) {
    const parent = element.parentElement;
    if (!parent) return false;
    const tokens = new Set(identityTokens(parent));
    return AD_TOKENS.some((token) => tokens.has(token));
  }
  function boundedText(element, limit = TEXT_SCAN_LIMIT) {
    const document2 = element.ownerDocument;
    if (!document2 || typeof document2.createTreeWalker !== "function") {
      const fallback = element.textContent || "";
      return { text: fallback.slice(0, limit), length: fallback.length };
    }
    const walker = document2.createTreeWalker(element, 4, null);
    let collected = "";
    let length = 0;
    let node = walker.nextNode();
    while (node) {
      const value = node.nodeValue;
      if (value) {
        length += value.length;
        if (collected.length < limit) collected += value;
        if (length > limit) break;
      }
      node = walker.nextNode();
    }
    return { text: collected.slice(0, limit).replace(/\s+/g, " ").trim(), length };
  }
  function hostOf(url) {
    try {
      return new URL(url, "https://placeholder.invalid").hostname.toLowerCase();
    } catch {
      return "";
    }
  }

  // VOID/SafariExtension/Sources/engine/cosmetic.js
  var STYLE_ID = "void-cosmetic-style";
  function ensureStylesheet(document2) {
    if (document2.getElementById(STYLE_ID)) return;
    const style = document2.createElement("style");
    style.id = STYLE_ID;
    style.textContent = `
    [data-void-hidden="1"] {
      display: none !important;
      visibility: hidden !important;
      pointer-events: none !important;
    }
    [data-void-collapsed="1"] {
      display: none !important;
      margin: 0 !important;
      padding: 0 !important;
      border: 0 !important;
      min-height: 0 !important;
    }
  `;
    (document2.head || document2.documentElement).appendChild(style);
  }
  function selectorsForHost(rules, hostname2) {
    const selectors = [];
    const excluded = [];
    if (!Array.isArray(rules)) return { selectors, excluded };
    for (const rule of rules) {
      if (!rule || !rule.action || rule.action.type !== "css-display-none") continue;
      const selector = rule.action.selector;
      if (!selector) continue;
      const ifDomain = rule.trigger?.["if-domain"] ?? rule.trigger?.ifDomain;
      const unlessDomain = rule.trigger?.["unless-domain"] ?? rule.trigger?.unlessDomain;
      if (Array.isArray(ifDomain) && !ifDomain.some((domain) => matchDomain(hostname2, domain))) continue;
      if (Array.isArray(unlessDomain) && unlessDomain.some((domain) => matchDomain(hostname2, domain))) continue;
      selectors.push(selector);
    }
    return { selectors, excluded };
  }
  function matchDomain(hostname2, pattern) {
    const domain = String(pattern).toLowerCase().replace(/^\*/, "");
    const host = hostname2.toLowerCase();
    return host === domain || host.endsWith(`.${domain}`);
  }
  function buildSelectorIndex(selectors) {
    const byHint = /* @__PURE__ */ new Map();
    const generic = [];
    for (const selector of selectors) {
      const hint = hintOf(selector);
      if (!hint) {
        generic.push(selector);
        continue;
      }
      const list = byHint.get(hint);
      if (list) list.push(selector);
      else byHint.set(hint, [selector]);
    }
    return { byHint, generic };
  }
  function hintOf(selector) {
    const match = /[.#]([A-Za-z0-9_-]+)|\[\s*([A-Za-z0-9_-]+)/.exec(String(selector));
    if (!match) return null;
    return (match[1] || match[2] || "").toLowerCase() || null;
  }
  function collectIdentity(root, limit = 4e3) {
    let text = "";
    let visited = 0;
    const pending = [];
    if (root && root.nodeType === 1) {
      pending.push(root);
    } else if (root?.children) {
      for (const child of root.children) pending.push(child);
    }
    while (pending.length && visited < limit) {
      const element = pending.pop();
      if (!element || element.nodeType !== 1) continue;
      visited += 1;
      text += ` ${element.id || ""} ${typeof element.className === "string" ? element.className : ""}`;
      if (typeof element.getAttributeNames === "function") {
        for (const name of element.getAttributeNames()) text += ` ${name}`;
      }
      const children = element.children;
      if (children) {
        for (let i = children.length - 1; i >= 0; i -= 1) pending.push(children[i]);
      }
    }
    return text.toLowerCase();
  }
  function selectorsMatching(identity, index) {
    const result = index.generic.slice();
    for (const [hint, selectors] of index.byHint) {
      if (identity.includes(hint)) result.push(...selectors);
    }
    return result;
  }
  function applySelectors(root, selectors) {
    let hidden = 0;
    const matchedSelectors = [];
    const hiddenElements = [];
    for (const selector of selectors) {
      let elements;
      try {
        elements = root.querySelectorAll(selector);
      } catch {
        continue;
      }
      let matched = false;
      if (root.nodeType === 1 && typeof root.matches === "function" && root.matches(selector)) {
        if (!shouldSkip(root) && root.getAttribute("data-void-hidden") !== "1") {
          hideElement(root);
          hiddenElements.push(root);
          hidden += 1;
          matched = true;
        }
      }
      for (const element of elements) {
        if (shouldSkip(element)) continue;
        if (element.getAttribute("data-void-hidden") === "1") continue;
        hideElement(element);
        hiddenElements.push(element);
        matched = true;
        hidden += 1;
      }
      if (matched) matchedSelectors.push(selector);
    }
    return { hidden, matchedSelectors, hiddenElements };
  }
  function shouldSkip(element) {
    if (!element || !element.tagName) return true;
    if (PROTECTED_TAGS.has(element.tagName)) return true;
    if (element.tagName === "IFRAME") {
      const src = element.getAttribute("src") || "";
      if (!src) return true;
    }
    if (element.getAttribute("role") === "main" || element.getAttribute("role") === "navigation") return true;
    if (element.querySelector("video, audio")) return true;
    return false;
  }
  function hideElement(element) {
    element.setAttribute("data-void-hidden", "1");
    if (element.style && element.style.setProperty) {
      element.style.setProperty("display", "none", "important");
    }
  }

  // VOID/SafariExtension/Sources/engine/cleanup.js
  var MAX_LEVELS = 3;
  var MIN_MEANINGFUL_TEXT = 40;
  function cleanupAround(element, options = {}) {
    const maxLevels = options.maxLevels ?? MAX_LEVELS;
    let collapsed = 0;
    let current = element.parentElement;
    for (let level = 0; level < maxLevels && current; level += 1) {
      if (!canCollapse(current)) break;
      if (!isEffectivelyEmpty(current)) break;
      current.setAttribute("data-void-collapsed", "1");
      if (current.style && current.style.setProperty) {
        current.style.setProperty("display", "none", "important");
      }
      collapsed += 1;
      current = current.parentElement;
    }
    return collapsed;
  }
  function canCollapse(element) {
    if (!element || !element.tagName) return false;
    if (PROTECTED_TAGS.has(element.tagName)) return false;
    if (element === element.ownerDocument?.documentElement) return false;
    if (element.getAttribute("role") === "main" || element.getAttribute("role") === "navigation") return false;
    if (element.hasAttribute && element.hasAttribute("data-void-collapsed")) return false;
    return true;
  }
  function isEffectivelyEmpty(element) {
    const text = (element.textContent || "").replace(/\s+/g, " ").trim();
    if (text.length >= MIN_MEANINGFUL_TEXT) return false;
    const children = Array.from(element.children || []);
    for (const child of children) {
      if (child.getAttribute && child.getAttribute("data-void-hidden") === "1") continue;
      if (child.getAttribute && child.getAttribute("data-void-collapsed") === "1") continue;
      if (isMeaningful(child)) return false;
    }
    if (element.querySelector && element.querySelector('input, textarea, select, button[type="submit"], video, audio')) {
      return false;
    }
    return true;
  }
  function isMeaningful(element) {
    const tag = element.tagName;
    if (PROTECTED_TAGS.has(tag)) return true;
    if (tag === "IMG" || tag === "VIDEO" || tag === "IFRAME" || tag === "CANVAS") return true;
    if (element.querySelector && element.querySelector("img, video, iframe, canvas, form")) return true;
    const text = (element.textContent || "").replace(/\s+/g, " ").trim();
    return text.length >= MIN_MEANINGFUL_TEXT;
  }

  // VOID/SafariExtension/Sources/engine/scheduler.js
  var ScanScheduler = class {
    /**
     * @param {{
     *   document: Document,
     *   onBatch: (nodes: Element[]) => void,
     *   maxNodesPerBatch?: number,
     *   maxScansPerSecond?: number,
     *   now?: () => number,
     *   requestFrame?: (cb: () => void) => void,
     * }} options
     */
    constructor(options) {
      this.document = options.document;
      this.onBatch = options.onBatch;
      this.maxNodesPerBatch = options.maxNodesPerBatch ?? 250;
      this.maxScansPerSecond = options.maxScansPerSecond ?? 8;
      this.now = options.now ?? (() => Date.now());
      this.requestFrame = options.requestFrame ?? ((cb) => this.document.defaultView?.requestAnimationFrame ? this.document.defaultView.requestAnimationFrame(cb) : setTimeout(cb, 16));
      this.pending = [];
      this.pendingSet = /* @__PURE__ */ new Set();
      this.scheduled = false;
      this.observer = null;
      this.budget = this.maxScansPerSecond;
      this.lastRefill = this.now();
      this.scans = 0;
      this.dropped = 0;
    }
    start() {
      if (this.observer) return;
      const Observer = this.document.defaultView?.MutationObserver ?? (typeof MutationObserver !== "undefined" ? MutationObserver : null);
      if (!Observer) return;
      this.observer = new Observer((records) => this.handleRecords(records));
      this.observer.observe(this.document.documentElement || this.document, {
        childList: true,
        subtree: true
      });
    }
    stop() {
      if (this.observer) {
        this.observer.disconnect();
        this.observer = null;
      }
      this.pending = [];
      this.pendingSet.clear();
    }
    handleRecords(records) {
      for (const record of records) {
        for (const node of record.addedNodes || []) {
          if (node.nodeType === 1) this.enqueue(node);
        }
      }
      this.schedule();
    }
    /** Queue an element for scanning, de-duplicated by identity. */
    enqueue(element) {
      if (!element || element.nodeType !== 1) return;
      if (this.pendingSet.has(element)) return;
      if (this.pending.length >= this.maxNodesPerBatch * 4) {
        this.dropped += 1;
        return;
      }
      this.pending.push(element);
      this.pendingSet.add(element);
    }
    schedule() {
      if (this.scheduled) return;
      this.scheduled = true;
      this.requestFrame(() => {
        this.scheduled = false;
        this.flush();
      });
    }
    flush() {
      if (this.document.hidden) {
        this.pending = [];
        this.pendingSet.clear();
        return;
      }
      if (!this.takeToken()) {
        this.dropped += this.pending.length;
        this.pending = [];
        this.pendingSet.clear();
        return;
      }
      const batch = this.pending.splice(0, this.maxNodesPerBatch);
      for (const element of batch) this.pendingSet.delete(element);
      this.scans += 1;
      if (batch.length) {
        this.onBatch(batch);
      }
      if (this.pending.length) this.schedule();
    }
    takeToken() {
      const now = this.now();
      const elapsed = Math.max(0, now - this.lastRefill);
      this.lastRefill = now;
      this.budget = Math.min(this.maxScansPerSecond, this.budget + elapsed / 1e3 * this.maxScansPerSecond);
      if (this.budget < 1) return false;
      this.budget -= 1;
      return true;
    }
    stats() {
      return { scans: this.scans, dropped: this.dropped, queued: this.pending.length };
    }
  };

  // VOID/SafariExtension/Sources/engine/controller.js
  var SWEEP_DELAYS = [600, 2e3, 5e3, 12e3];
  var MAX_CHILDREN_PER_CANDIDATE = 12;
  var MAX_SCROLL_SWEEPS = 12;
  var WALK_CHUNK = 600;
  var WALK_TIME_BUDGET_MS = 8;
  var MAX_WALKED_ELEMENTS = 2e4;
  var MAX_BURST_MS = 4e3;
  var VoidEngine = class {
    /**
     * @param {{
     *   document: Document,
     *   hostname: string,
     *   settings: object,
     *   cosmeticRules?: Array<object>,
     *   customSelectors?: string[],
     *   onEvents?: (events: object[]) => void,
     *   now?: () => number,
     * }} options
     */
    constructor(options) {
      this.document = options.document;
      this.hostname = options.hostname;
      this.settings = options.settings || {};
      this.cosmeticRules = options.cosmeticRules || [];
      this.customSelectors = options.customSelectors || [];
      this.onEvents = options.onEvents || (() => {
      });
      this.now = options.now || (() => Date.now());
      this.threshold = HEURISTIC_THRESHOLDS[this.settings.aggressiveness] ?? HEURISTIC_THRESHOLDS.balanced;
      this.selectors = [];
      this.selectorIndex = null;
      this.pendingEvents = [];
      this.timers = [];
      this.scrollSweeps = 0;
      this.running = false;
      this.counters = { cosmetic: 0, heuristic: 0, collapsed: 0, inspected: 0 };
      this.scheduler = null;
      this.judged = /* @__PURE__ */ new WeakMap();
      this.walkChunks = 0;
      this.burstStartedAt = 0;
      this.walker = null;
      this.pendingWalkHandle = null;
    }
    start() {
      if (this.running) return;
      this.running = true;
      this.walkChunks = 0;
      this.walker = null;
      if (this.settings.cosmeticFilteringEnabled !== false) {
        ensureStylesheet(this.document);
        const { selectors } = selectorsForHost(this.cosmeticRules, this.hostname);
        this.selectors = [.../* @__PURE__ */ new Set([...selectors, ...this.customSelectors])];
        this.selectorIndex = buildSelectorIndex(this.selectors);
        this.applyKnownSelectors(this.document, 2e4);
      }
      this.scheduler = new ScanScheduler({
        document: this.document,
        onBatch: (nodes) => this.scanBatch(nodes),
        maxNodesPerBatch: 250,
        maxScansPerSecond: 8
      });
      this.scheduler.start();
      if (this.settings.heuristicDetectionEnabled !== false) {
        this.sweepInitialDocument();
        for (const delay of SWEEP_DELAYS) {
          this.timers.push(setTimeout(() => this.sweepViewport(), delay));
        }
        this.attachScrollListener();
      }
      this.flushEvents();
    }
    stop() {
      this.running = false;
      this.walker = null;
      if (this.pendingWalkHandle !== null) {
        const view = this.document.defaultView;
        if (typeof view?.cancelIdleCallback === "function") view.cancelIdleCallback(this.pendingWalkHandle);
        clearTimeout(this.pendingWalkHandle);
        this.pendingWalkHandle = null;
      }
      this.scheduler?.stop();
      this.scheduler = null;
      for (const timer of this.timers) clearTimeout(timer);
      this.timers = [];
      this.document.removeEventListener?.("scroll", this.scrollHandler);
      this.restore();
    }
    /**
     * Undo every change made to the page.
     *
     * Pausing a site has to mean "this page looks like it would without VOID".
     * Without this, a pause left the ads hidden until the user reloaded, which
     * reads as a broken switch.
     */
    restore() {
      const document2 = this.document;
      if (!document2?.querySelectorAll) return;
      for (const element of document2.querySelectorAll('[data-void-hidden="1"]')) {
        element.removeAttribute("data-void-hidden");
        element.style?.removeProperty?.("display");
      }
      for (const element of document2.querySelectorAll('[data-void-collapsed="1"]')) {
        element.removeAttribute("data-void-collapsed");
        element.style?.removeProperty?.("display");
      }
      this.judged = /* @__PURE__ */ new WeakMap();
      this.selectorIndex = null;
    }
    /**
     * Hide everything the compiled selector list matches inside `root`.
     *
     * Runs for the document once, then for every subtree the mutation observer
     * reports. The selector index keeps that affordable: only selectors whose
     * token actually appears in the subtree are executed.
     *
     * @param {ParentNode} root
     * @param {number} [identityLimit]
     */
    applyKnownSelectors(root, identityLimit = 800) {
      if (!this.selectors.length) return;
      if (!this.selectorIndex) this.selectorIndex = buildSelectorIndex(this.selectors);
      const identity = collectIdentity(root, identityLimit);
      const candidates = selectorsMatching(identity, this.selectorIndex);
      if (!candidates.length) return;
      const { hidden, matchedSelectors, hiddenElements } = applySelectors(root, candidates);
      if (!hidden) return;
      this.counters.cosmetic += hidden;
      for (const selector of matchedSelectors) {
        this.queueEvent("cosmetic", 1, `selector:${selector}`);
      }
      if (this.settings.cleanupContainersEnabled !== false) {
        for (const element of hiddenElements) {
          this.counters.collapsed += cleanupAround(element);
        }
      }
    }
    sweepInitialDocument() {
      this.walkPage();
    }
    sweepViewport() {
      if (!this.running || this.document.hidden) return;
      this.walkChunks = 0;
      this.walker = null;
      this.walkPage();
      this.flushEvents();
    }
    /**
     * Walk the document in bounded chunks.
     *
     * Each call starts a fresh tree walk, but elements already judged with an
     * unchanged subtree are skipped, so successive sweeps only pay for new
     * content. This is what lets an ad that appears 8 000 nodes deep still be
     * inspected without ever doing 8 000 classifications in one task.
     */
    walkPage() {
      if (!this.running) return;
      if (this.settings.heuristicDetectionEnabled === false) return;
      const root = this.document.body || this.document.documentElement;
      if (!root || typeof this.document.createTreeWalker !== "function") return;
      if (!this.walker) {
        this.walker = this.document.createTreeWalker(root, 1, null);
        this.burstStartedAt = this.clock()();
      }
      const walker = this.walker;
      const clock = this.clock();
      const started = clock();
      let visited = 0;
      let inspected = 0;
      let complete = false;
      while (visited < WALK_CHUNK && visited < MAX_WALKED_ELEMENTS) {
        const node = walker.nextNode();
        if (!node) {
          complete = true;
          break;
        }
        visited += 1;
        if (this.isAlreadyJudged(node)) continue;
        this.judged.set(node, node.childElementCount || 0);
        inspected += 1;
        this.inspect(node);
        if (clock() - started > WALK_TIME_BUDGET_MS) break;
      }
      this.counters.inspected += inspected;
      this.flushEvents();
      if (complete) {
        this.walker = null;
        return;
      }
      if (this.clock()() - this.burstStartedAt < MAX_BURST_MS) {
        this.scheduleWalkChunk();
      } else {
        this.walker = null;
      }
    }
    scheduleWalkChunk() {
      if (this.pendingWalkHandle) return;
      this.walkChunks += 1;
      const view = this.document.defaultView;
      const run = () => {
        this.pendingWalkHandle = null;
        if (this.running && !this.document.hidden) this.walkPage();
      };
      this.pendingWalkHandle = typeof view?.requestIdleCallback === "function" ? view.requestIdleCallback(run, { timeout: 1e3 }) : setTimeout(run, 32);
    }
    /** High-resolution clock when the page provides one, millisecond otherwise. */
    clock() {
      const perf = this.document.defaultView?.performance;
      return perf && typeof perf.now === "function" ? () => perf.now() : this.now;
    }
    /**
     * @param {Element} element
     * @returns {boolean} true when the element was judged and has not changed
     */
    isAlreadyJudged(element) {
      const previous = this.judged.get(element);
      if (previous === void 0) return false;
      return previous === (element.childElementCount || 0);
    }
    attachScrollListener() {
      const view = this.document.defaultView;
      if (!view) return;
      this.scrollHandler = () => {
        if (this.scrollSweeps >= MAX_SCROLL_SWEEPS) return;
        this.scrollSweeps += 1;
        setTimeout(() => {
          this.walkChunks = 0;
          this.walker = null;
          this.sweepViewport();
        }, 250);
      };
      view.addEventListener("scroll", this.scrollHandler, { passive: true });
    }
    /**
     * Inspect a batch of newly added nodes.
     *
     * @param {Element[]} nodes
     * @param {{deep?: boolean}} [options]
     */
    scanBatch(nodes, options = {}) {
      if (!this.running) return;
      if (this.settings.cosmeticFilteringEnabled !== false) {
        for (const node of nodes) this.applyKnownSelectors(node);
      }
      if (this.settings.heuristicDetectionEnabled === false) return;
      let inspected = 0;
      for (const node of nodes) {
        if (!node || node.nodeType !== 1) continue;
        const candidates = options.deep ? this.expandCandidates(node) : [node, ...Array.from(node.children || []).slice(0, MAX_CHILDREN_PER_CANDIDATE)];
        for (const candidate of candidates) {
          if (inspected >= 400) break;
          if (this.isAlreadyJudged(candidate)) continue;
          this.judged.set(candidate, candidate.childElementCount || 0);
          inspected += 1;
          this.inspect(candidate);
        }
      }
      this.counters.inspected += inspected;
      this.flushEvents();
    }
    expandCandidates(root) {
      const candidates = [root];
      if (!root.querySelectorAll) return candidates;
      const children = root.querySelectorAll("*");
      const limit = Math.min(children.length, 120);
      for (let i = 0; i < limit; i += 1) candidates.push(children[i]);
      return candidates;
    }
    /**
     * @param {Element} element
     */
    inspect(element) {
      if (!element || element.getAttribute?.("data-void-hidden") === "1") return;
      if (shouldSkip(element)) return;
      if (!isVisibleCandidate(element)) return;
      const verdict = classify(element, this.threshold);
      if (!verdict.hide) return;
      hideElement(element);
      this.counters.heuristic += 1;
      this.queueEvent("heuristic", 1, verdict.reasons.join("+") || "heuristic");
      if (this.settings.cleanupContainersEnabled !== false) {
        this.counters.collapsed += cleanupAround(element);
      }
    }
    queueEvent(kind, count, reason) {
      this.pendingEvents.push({ kind, count, reason, domain: this.hostname });
      if (this.pendingEvents.length >= 50) this.flushEvents();
    }
    flushEvents() {
      if (!this.pendingEvents.length) return;
      const events = this.pendingEvents;
      this.pendingEvents = [];
      try {
        this.onEvents(events);
      } catch {
      }
    }
    /**
     * Replace the user's custom selectors and re-apply them to the document.
     * Called when the user edits custom rules while a page is open.
     *
     * @param {string[]} selectors
     */
    setCustomSelectors(selectors) {
      const next = [...new Set(selectors)];
      const unchanged = next.length === this.customSelectors.length && next.every((selector, index) => selector === this.customSelectors[index]);
      if (unchanged) return;
      this.customSelectors = next;
      if (!this.running || this.settings.cosmeticFilteringEnabled === false) return;
      const { selectors: compiled } = selectorsForHost(this.cosmeticRules, this.hostname);
      this.selectors = [.../* @__PURE__ */ new Set([...compiled, ...next])];
      this.selectorIndex = buildSelectorIndex(this.selectors);
      this.applyKnownSelectors(this.document, 2e4);
      this.flushEvents();
    }
    updateSettings(settings2) {
      const wasHeuristic = this.settings.heuristicDetectionEnabled !== false;
      this.settings = settings2;
      this.threshold = HEURISTIC_THRESHOLDS[settings2.aggressiveness] ?? HEURISTIC_THRESHOLDS.balanced;
      if (settings2.protectionEnabled === false) {
        this.stop();
        return;
      }
      if (!this.running) {
        this.start();
        return;
      }
      if (!wasHeuristic && settings2.heuristicDetectionEnabled !== false) {
        this.sweepInitialDocument();
      }
    }
    stats() {
      return { ...this.counters, scheduler: this.scheduler?.stats() ?? null };
    }
  };
  function isVisibleCandidate(element) {
    const tag = element.tagName;
    if (tag === "SCRIPT" || tag === "STYLE" || tag === "LINK" || tag === "META" || tag === "NOSCRIPT") return false;
    const rect = typeof element.getBoundingClientRect === "function" ? element.getBoundingClientRect() : null;
    if (rect && rect.width === 0 && rect.height === 0) {
      if (!hasAdIdentity(element)) return false;
    }
    return true;
  }
  var AD_IDENTITY_TOKENS = /* @__PURE__ */ new Set([
    "ad",
    "ads",
    "adv",
    "advert",
    "adverts",
    "advertisement",
    "advertising",
    "adslot",
    "adunit",
    "adsbygoogle",
    "sponsor",
    "sponsored",
    "promo",
    "promotion",
    "promoted",
    "banner",
    "dfp",
    "gpt",
    "taboola",
    "outbrain"
  ]);
  function hasAdIdentity(element) {
    const parts = `${element.id || ""} ${typeof element.className === "string" ? element.className : ""}`.toLowerCase().split(/[\s_:]+/).filter(Boolean);
    for (const part of parts) {
      if (AD_IDENTITY_TOKENS.has(part)) return true;
      for (const segment of part.split("-")) {
        if (segment && AD_IDENTITY_TOKENS.has(segment)) return true;
      }
    }
    if (typeof element.hasAttribute === "function") {
      if (element.hasAttribute("data-ad") || element.hasAttribute("data-ad-slot") || element.hasAttribute("data-ad-unit")) {
        return true;
      }
    }
    return false;
  }

  // VOID/SafariExtension/Sources/content-entry.js
  var BATCH_INTERVAL_MS = 1500;
  var engine = null;
  var settings = null;
  var paused = false;
  var outbox = [];
  var flushTimer = null;
  var cosmeticRules = [];
  function hostname() {
    return location.hostname.toLowerCase();
  }
  function send(message) {
    try {
      return browser.runtime.sendMessage(message);
    } catch {
      return Promise.resolve(null);
    }
  }
  function flushEvents() {
    if (!outbox.length) return;
    const events = outbox;
    outbox = [];
    send({
      type: MESSAGE.recordEvents,
      domain: hostname(),
      events: events.map((event) => ({
        kind: event.kind,
        count: event.count,
        resourceHost: null,
        reason: event.reason,
        timestamp: (/* @__PURE__ */ new Date()).toISOString()
      }))
    });
  }
  function enqueue(events) {
    outbox.push(...events);
    if (outbox.length > 200) outbox = outbox.slice(-200);
    if (flushTimer) return;
    flushTimer = setTimeout(() => {
      flushTimer = null;
      flushEvents();
    }, BATCH_INTERVAL_MS);
  }
  function startEngine() {
    if (engine) return;
    engine = new VoidEngine({
      document,
      hostname: hostname(),
      settings,
      cosmeticRules,
      customSelectors: selectorsForCustomRules(settings?.customRules || "", hostname()),
      onEvents: enqueue
    });
    engine.start();
  }
  function stopEngine() {
    if (!engine) return;
    engine.stop();
    engine = null;
  }
  async function initialise() {
    const state = await send({ type: MESSAGE.getState, domain: hostname() });
    settings = state?.settings ?? null;
    paused = Boolean(state?.paused);
    cosmeticRules = state?.cosmeticRules ?? [];
    if (!settings || settings.protectionEnabled === false || paused) return;
    if (settings.cosmeticFilteringEnabled === false && settings.heuristicDetectionEnabled === false) return;
    startEngine();
  }
  browser.runtime.onMessage.addListener((message) => {
    if (!message || typeof message !== "object") return void 0;
    if (message.type === MESSAGE.settingsChanged || message.type === MESSAGE.state) {
      settings = message.settings ?? settings;
      paused = Boolean(message.paused);
      cosmeticRules = message.cosmeticRules ?? cosmeticRules;
      if (paused || settings?.protectionEnabled === false) {
        stopEngine();
      } else {
        if (engine) {
          engine.updateSettings(settings);
          engine.setCustomSelectors(selectorsForCustomRules(settings?.customRules || "", hostname()));
        } else startEngine();
      }
    }
    if (message.type === "void:ping") {
      return Promise.resolve({ ok: true, running: Boolean(engine), stats: engine?.stats() ?? null });
    }
    return void 0;
  });
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) flushEvents();
  });
  window.addEventListener("pagehide", flushEvents, { capture: true });
  initialise().catch(() => {
  });
})();
