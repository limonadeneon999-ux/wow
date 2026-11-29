/**
 * Convert parsed ABP network rules into Declarative Net Request rules for the
 * Safari web extension.
 *
 * Safari's DNR implementation accepts the Chrome-compatible urlFilter syntax,
 * which is close enough to ABP that we can keep the pattern verbatim and only
 * translate options. Rules that rely on options Safari cannot express are
 * dropped with a diagnostic rather than silently over-blocking.
 */

const TYPE_MAP = {
  document: 'main_frame',
  subdocument: 'sub_frame',
  image: 'image',
  stylesheet: 'stylesheet',
  script: 'script',
  font: 'font',
  media: 'media',
  xmlhttprequest: 'xmlhttprequest',
  websocket: 'websocket',
  ping: 'ping',
  other: 'other',
  object: 'object',
};

const PRIORITY_BLOCK = 10;
const PRIORITY_ALLOW = 20;
const PRIORITY_IMPORTANT = 100;

/**
 * @param {import('./abp.js').NetworkRule} rule
 * @param {number} id
 * @returns {object|null}
 */
export function networkRuleToDNR(rule, id) {
  if (rule.unsupported) return null;
  if (!rule.pattern) return null;

  /** @type {Record<string, unknown>} */
  const condition = {};
  if (rule.isRegex) {
    if (rule.pattern.length > 512) return null;
    condition.regexFilter = rule.pattern;
  } else {
    if (rule.pattern.length > 2048) return null;
    condition.urlFilter = rule.pattern;
  }

  if (rule.matchCase) condition.isUrlFilterCaseSensitive = true;

  const types = new Set();
  for (const type of rule.includeTypes) {
    const mapped = TYPE_MAP[type];
    if (mapped) types.add(mapped);
  }
  for (const type of rule.excludeTypes) {
    const mapped = TYPE_MAP[type];
    if (mapped) types.delete(mapped);
  }
  if (types.size > 0) condition.resourceTypes = [...types].sort();

  if (rule.party === 'third-party') condition.domainType = 'thirdParty';
  if (rule.party === 'first-party') condition.domainType = 'firstParty';

  if (rule.includeDomains.length) condition.domains = rule.includeDomains;
  if (rule.excludeDomains.length) condition.excludedDomains = rule.excludeDomains;

  const priority = rule.important ? PRIORITY_IMPORTANT : rule.exception ? PRIORITY_ALLOW : PRIORITY_BLOCK;

  return {
    id,
    priority,
    action: { type: rule.exception ? 'allow' : 'block' },
    condition,
  };
}

/**
 * Stable identity for a DNR rule, ignoring the numeric id.
 *
 * @param {object} rule
 */
export function dnrKey(rule) {
  return JSON.stringify([rule.priority, rule.action, rule.condition]);
}

export { PRIORITY_ALLOW, PRIORITY_BLOCK, PRIORITY_IMPORTANT };
