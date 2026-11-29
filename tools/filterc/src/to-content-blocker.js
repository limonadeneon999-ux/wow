/**
 * Convert parsed ABP network rules into Safari content blocker rules.
 *
 * Safari's content blocker format matches regular expressions against the URL
 * and can only express: block, ignore-previous-rules, css-display-none and
 * make-https. Everything else is dropped with a diagnostic.
 *
 * Reference: WebKit "Content Blocker JSON" documentation.
 */

const SEPARATOR = '[^a-zA-Z0-9_\\-.%]';
const ANY_SCHEME = '^[a-z][a-z0-9+.\\-]*://';

const TYPE_MAP = {
  document: 'document',
  subdocument: 'document',
  image: 'image',
  stylesheet: 'style-sheet',
  script: 'script',
  font: 'font',
  media: 'media',
  xmlhttprequest: 'raw',
  websocket: 'raw',
  ping: 'raw',
  other: 'raw',
  object: 'raw',
  popup: 'popup',
};

/**
 * @param {import('./abp.js').NetworkRule} rule
 * @returns {{trigger: object, action: object}|null}
 */
export function networkRuleToContentBlocker(rule) {
  if (rule.unsupported) return null;

  const regex = rule.isRegex ? rule.pattern : patternToRegex(rule.pattern);
  if (!regex) return null;
  if (regex.length > 1024) return null;

  /** @type {object} */
  const trigger = { 'url-filter': regex };
  if (rule.matchCase) trigger['url-filter-is-case-sensitive'] = true;

  const types = new Set();
  for (const type of rule.includeTypes) {
    const mapped = TYPE_MAP[type];
    if (mapped) types.add(mapped);
  }
  for (const type of rule.excludeTypes) {
    const mapped = TYPE_MAP[type];
    if (mapped) types.delete(mapped);
  }
  if (types.size > 0) trigger['resource-type'] = [...types].sort();

  if (rule.party === 'third-party') trigger['load-type'] = ['third-party'];
  if (rule.party === 'first-party') trigger['load-type'] = ['first-party'];

  if (rule.includeDomains.length) trigger['if-domain'] = rule.includeDomains.map((d) => `*${d}`);
  if (rule.excludeDomains.length) trigger['unless-domain'] = rule.excludeDomains.map((d) => `*${d}`);

  const action = rule.exception ? { type: 'ignore-previous-rules' } : { type: 'block' };
  return { trigger, action };
}

/**
 * Convert a cosmetic rule into a css-display-none content blocker rule.
 *
 * @param {import('./abp.js').CosmeticRule} rule
 * @returns {{trigger: object, action: object}|null}
 */
export function cosmeticRuleToContentBlocker(rule) {
  if (rule.kind !== 'hide') return null;

  const trigger = { 'url-filter': '.*' };
  if (rule.includeDomains.length) trigger['if-domain'] = rule.includeDomains.map((d) => `*${d}`);
  if (rule.excludeDomains.length) trigger['unless-domain'] = rule.excludeDomains.map((d) => `*${d}`);

  return {
    trigger,
    action: { type: 'css-display-none', selector: rule.selector },
  };
}

/**
 * Translate an ABP URL pattern into a regular expression understood by the
 * content blocker matcher.
 *
 * @param {string} pattern
 * @returns {string|null}
 */
export function patternToRegex(pattern) {
  let source = pattern;
  let prefix = '';
  let suffix = '';

  if (source.startsWith('||')) {
    prefix = ANY_SCHEME + '([^/?#]*\\.)?';
    source = source.slice(2);
  } else if (source.startsWith('|')) {
    prefix = '^';
    source = source.slice(1);
  }

  if (source.endsWith('|')) {
    suffix = '$';
    source = source.slice(0, -1);
  }

  let out = '';
  for (let i = 0; i < source.length; i += 1) {
    const char = source[i];
    switch (char) {
      case '*':
        out += '.*';
        break;
      case '^':
        out += `(${SEPARATOR}|$)`;
        break;
      case '\\':
        if (i + 1 < source.length) {
          out += escapeRegexChar(source[i + 1]);
          i += 1;
        } else {
          out += '\\\\';
        }
        break;
      default:
        out += escapeRegexChar(char);
    }
  }

  // A bare hostname pattern ("ads.example.com") should match any URL on that
  // host without matching a lookalike domain such as "ads.example.com.evil".
  if (!prefix && !suffix && /^[a-z0-9.-]+\.[a-z]{2,}$/i.test(source)) {
    prefix = ANY_SCHEME + '([^/?#]*\\.)?';
    suffix = `(${SEPARATOR}|$)`;
  }

  return prefix + out + suffix;
}

function escapeRegexChar(char) {
  return /[.*+?^${}()|[\]\\]/.test(char) ? `\\${char}` : char;
}

/**
 * Stable identity for a content blocker rule, used for de-duplication.
 *
 * @param {{trigger: object, action: object}} rule
 */
export function contentBlockerKey(rule) {
  return JSON.stringify([rule.trigger, rule.action]);
}
