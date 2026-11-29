/**
 * Adblock Plus / uBlock Origin filter parser.
 *
 * Produces a small intermediate representation (IR) that both emitters
 * (Safari content blocker and Declarative Net Request) consume. Anything that
 * cannot be represented faithfully with Safari's APIs is reported as a
 * diagnostic instead of being silently dropped.
 */

const RESOURCE_TYPES = {
  script: 'script',
  image: 'image',
  stylesheet: 'stylesheet',
  css: 'stylesheet',
  object: 'object',
  'object-subrequest': 'object',
  xmlhttprequest: 'xmlhttprequest',
  xhr: 'xmlhttprequest',
  subdocument: 'subdocument',
  frame: 'subdocument',
  document: 'document',
  media: 'media',
  font: 'font',
  websocket: 'websocket',
  ping: 'ping',
  other: 'other',
  popup: 'popup',
};

/** Resource types Safari's content blocker understands. */
export const CB_RESOURCE_TYPES = [
  'document',
  'image',
  'style-sheet',
  'script',
  'font',
  'media',
  'raw',
  'svg-document',
  'popup',
];

/** Resource types Safari's Declarative Net Request understands. */
export const DNR_RESOURCE_TYPES = [
  'main_frame',
  'sub_frame',
  'stylesheet',
  'script',
  'image',
  'font',
  'object',
  'xmlhttprequest',
  'ping',
  'media',
  'websocket',
  'other',
];

const PARTY_OPTIONS = new Set(['third-party', '3p', 'first-party', '1p']);

/** AdGuard extended cosmetic syntax: no Safari equivalent exists. */
const EXTENDED_COSMETIC_MARKERS = ['#?#', '#$?#', '#@?#', '#$#', '#%#', '#@%#', '#@$#', '#@$?#'];

/**
 * @typedef {Object} NetworkRule
 * @property {number} line
 * @property {string} raw
 * @property {boolean} exception
 * @property {string} pattern       ABP pattern, options stripped
 * @property {boolean} isRegex
 * @property {Set<string>} includeTypes
 * @property {Set<string>} excludeTypes
 * @property {'any'|'third-party'|'first-party'} party
 * @property {string[]} includeDomains
 * @property {string[]} excludeDomains
 * @property {boolean} matchCase
 * @property {boolean} important
 * @property {string|null} unsupported
 */

/**
 * @typedef {Object} CosmeticRule
 * @property {number} line
 * @property {string} raw
 * @property {'hide'|'unhide'} kind
 * @property {string[]} includeDomains
 * @property {string[]} excludeDomains
 * @property {string} selector
 */

export class ParseDiagnostics {
  constructor() {
    /** @type {Map<string, number>} */
    this.counts = new Map();
  }

  add(reason) {
    this.counts.set(reason, (this.counts.get(reason) ?? 0) + 1);
  }

  toJSON() {
    return Object.fromEntries([...this.counts.entries()].sort((a, b) => a[0].localeCompare(b[0])));
  }

  get total() {
    let total = 0;
    for (const value of this.counts.values()) total += value;
    return total;
  }
}

/**
 * Parse an ABP list into network and cosmetic rules.
 *
 * @param {string} text
 * @param {{diagnostics?: ParseDiagnostics, source?: string}} [options]
 * @returns {{network: NetworkRule[], cosmetic: CosmeticRule[], metadata: Record<string,string>}}
 */
export function parseList(text, options = {}) {
  const diagnostics = options.diagnostics ?? new ParseDiagnostics();
  /** @type {NetworkRule[]} */
  const network = [];
  /** @type {CosmeticRule[]} */
  const cosmetic = [];
  /** @type {Record<string,string>} */
  const metadata = {};

  const lines = text.split(/\r?\n/);

  for (let index = 0; index < lines.length; index += 1) {
    const raw = lines[index].trim();
    const line = index + 1;

    if (!raw) continue;

    if (raw.startsWith('!')) {
      const header = /^!\s*([A-Za-z ]+?):\s*(.+)$/.exec(raw);
      if (header) {
        const key = header[1].trim().toLowerCase().replace(/\s+/g, '-');
        if (!(key in metadata)) metadata[key] = header[2].trim();
      }
      continue;
    }

    if (raw.startsWith('[') && raw.endsWith(']')) {
      // AdGuard-style metadata header.
      const header = /^\[\s*(.+?)\s*\]$/.exec(raw);
      if (header) metadata[header[1].toLowerCase()] = 'true';
      continue;
    }

    if (EXTENDED_COSMETIC_MARKERS.some((marker) => raw.includes(marker))) {
      diagnostics.add('unsupported-extended-selector');
      continue;
    }

    const cosmeticRule = parseCosmetic(raw, line, diagnostics);
    if (cosmeticRule) {
      cosmetic.push(cosmeticRule);
      continue;
    }

    if (/#[@?$%]?#|\$#/.test(raw) && raw.includes('##')) {
      diagnostics.add('unsupported-cosmetic-syntax');
      continue;
    }

    const networkRule = parseNetwork(raw, line, diagnostics);
    if (networkRule) network.push(networkRule);
  }

  return { network, cosmetic, metadata };
}

/**
 * @param {string} raw
 * @param {number} line
 * @param {ParseDiagnostics} diagnostics
 * @returns {CosmeticRule|null}
 */
function parseCosmetic(raw, line, diagnostics) {
  const unhide = raw.includes('#@#');
  const marker = unhide ? '#@#' : '##';
  const position = raw.indexOf(marker);
  if (position === -1) return null;

  const domainPart = raw.slice(0, position).trim();
  const selector = raw.slice(position + marker.length).trim();
  if (!selector) return null;

  // Scriptlet injection (##+js(...)), extended selectors (#?#) and
  // procedural selectors (:has-text, :-abp-has ...) are not supported by
  // Safari's css-display-none action.
  if (selector.startsWith('+js(') || selector.startsWith('^script')) {
    diagnostics.add('unsupported-scriptlet');
    return null;
  }
  if (/\#\?#|\#\$\?#/.test(raw)) {
    diagnostics.add('unsupported-extended-selector');
    return null;
  }
  if (/:(-abp-|-webkit-any|has-text|matches-css|min-text-length|others|watch-attr|remove|remove-attr|style)\b/.test(selector)) {
    diagnostics.add('unsupported-procedural-selector');
    return null;
  }
  if (!isSupportedCssSelector(selector)) {
    diagnostics.add('invalid-css-selector');
    return null;
  }

  const includeDomains = [];
  const excludeDomains = [];
  if (domainPart) {
    for (const entry of domainPart.split(',')) {
      const value = entry.trim();
      if (!value) continue;
      if (value.startsWith('~')) excludeDomains.push(normalizeDomain(value.slice(1)));
      else includeDomains.push(normalizeDomain(value));
    }
  }

  return { line, raw, kind: unhide ? 'unhide' : 'hide', includeDomains, excludeDomains, selector };
}

/**
 * Cheap structural validation so obviously broken selectors never reach
 * Safari, where a single invalid rule can reject an entire ruleset.
 *
 * @param {string} selector
 */
export function isSupportedCssSelector(selector) {
  if (!selector || selector.length > 512) return false;
  if (/[\n\r\0]/.test(selector)) return false;
  // Balance brackets and quotes.
  const pairs = { '[': ']', '(': ')', '{': '}' };
  const closers = new Set(Object.values(pairs));
  const stack = [];
  let quote = null;
  for (let i = 0; i < selector.length; i += 1) {
    const char = selector[i];
    if (char === '\\') {
      i += 1;
      continue;
    }
    if (quote) {
      if (char === quote) quote = null;
      continue;
    }
    if (char === '"' || char === "'") {
      quote = char;
      continue;
    }
    if (pairs[char]) stack.push(pairs[char]);
    else if (closers.has(char)) {
      if (stack.pop() !== char) return false;
    }
  }
  if (stack.length || quote) return false;
  // A selector must contain at least one identifier character.
  return /[A-Za-z0-9_*.#\[\]:>-]/.test(selector);
}

/**
 * @param {string} raw
 * @param {number} line
 * @param {ParseDiagnostics} diagnostics
 * @returns {NetworkRule|null}
 */
export function parseNetwork(raw, line, diagnostics) {
  if (raw.startsWith('#') || raw.startsWith('!')) return null;

  let body = raw;
  let exception = false;
  if (body.startsWith('@@')) {
    exception = true;
    body = body.slice(2);
  }

  /** @type {Set<string>} */
  const includeTypes = new Set();
  /** @type {Set<string>} */
  const excludeTypes = new Set();
  const includeDomains = [];
  const excludeDomains = [];
  let party = /** @type {'any'|'third-party'|'first-party'} */ ('any');
  let matchCase = false;
  let important = false;
  let unsupported = null;

  // Options are the trailing $... group. The pattern itself may contain a
  // literal '$' only when escaped, so the last unescaped '$' starts options.
  const dollar = findOptionSeparator(body);
  if (dollar !== -1) {
    const optionText = body.slice(dollar + 1);
    body = body.slice(0, dollar);
    for (const rawOption of optionText.split(',')) {
      const option = rawOption.trim();
      if (!option) continue;
      const negated = option.startsWith('~');
      const name = (negated ? option.slice(1) : option).toLowerCase();
      const optionName = name.split('=')[0];

      if (name.startsWith('domain=')) {
        for (const domain of name.slice('domain='.length).split('|')) {
          const value = domain.trim();
          if (!value) continue;
          if (value.startsWith('~')) excludeDomains.push(normalizeDomain(value.slice(1)));
          else includeDomains.push(normalizeDomain(value));
        }
        continue;
      }

      if (PARTY_OPTIONS.has(name)) {
        if (negated) continue;
        if (name === 'third-party' || name === '3p') party = 'third-party';
        else party = 'first-party';
        continue;
      }

      if (name === 'match-case') {
        matchCase = true;
        continue;
      }
      if (name === 'important') {
        important = true;
        continue;
      }
      if (name === 'all') {
        continue;
      }

      const type = RESOURCE_TYPES[name];
      if (type) {
        if (negated) excludeTypes.add(type);
        else includeTypes.add(type);
        continue;
      }

      // Options that change semantics in ways Safari cannot express. The rule
      // is still usable when the option only *narrows* matching; otherwise it
      // must be dropped to avoid over-blocking.
      if (['popup', 'generichide', 'elemhide', 'specifichide', 'genericblock', 'csp', 'redirect',
        'redirect-rule', 'removeparam', 'rewrite', 'replace', 'inline-script', 'inline-font',
        'permissions', 'urltransform', 'method', 'to', 'from', 'header', 'denyallow',
        'app', 'sitekey', 'webrtc', 'empty', 'mp4', 'ghide', 'ehide', 'shide'].includes(optionName)) {
        diagnostics.add(`unsupported-option:${optionName}`);
        unsupported = unsupported ?? `option:${optionName}`;
        continue;
      }

      diagnostics.add(`unknown-option:${optionName}`);
      unsupported = unsupported ?? `option:${optionName}`;
    }
  }

  if (!body) {
    diagnostics.add('empty-pattern');
    return null;
  }

  let isRegex = false;
  if (body.length > 1 && body.startsWith('/') && body.endsWith('/')) {
    isRegex = true;
    body = body.slice(1, -1);
  }

  if (!isRegex && body.length < 3) {
    diagnostics.add('pattern-too-short');
    return null;
  }

  if (includeTypes.size === 0 && excludeTypes.size === 0) {
    // "document" catches popups and top-level navigations, the widest useful set.
    for (const type of ['script', 'image', 'stylesheet', 'xmlhttprequest', 'subdocument', 'media', 'font', 'object', 'websocket', 'ping', 'other']) {
      includeTypes.add(type);
    }
  }

  return {
    line,
    raw,
    exception,
    pattern: body,
    isRegex,
    includeTypes,
    excludeTypes,
    party,
    includeDomains,
    excludeDomains,
    matchCase,
    important,
    unsupported,
  };
}

function findOptionSeparator(body) {
  for (let i = body.length - 1; i > 0; i -= 1) {
    if (body[i] === '$' && body[i - 1] !== '\\') return i;
  }
  return -1;
}

/** @param {string} value */
export function normalizeDomain(value) {
  let domain = value.trim().toLowerCase();
  domain = domain.replace(/^\|\|/, '').replace(/\^$/, '');
  domain = domain.replace(/^https?:\/\//, '');
  domain = domain.replace(/\/.*$/, '');
  domain = domain.replace(/^\*\./, '');
  return domain;
}
