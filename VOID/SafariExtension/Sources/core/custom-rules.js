/**
 * The custom-rule subset VOID accepts, in one place.
 *
 * The app compiles the same text with `VOIDCore/CustomRuleCompiler.swift`, and
 * the two must agree: a rule the app reports as valid and the extension ignores
 * is worse than no rule at all. Anything outside this grammar is reported as an
 * issue instead of being guessed at.
 *
 * Grammar:
 *   ||host^                  block a host and its subdomains
 *   @@||host^                exempt a host
 *   |https://prefix          block a URL prefix
 *   /substring               block a URL substring
 *   domain##selector         hide an element on a site
 *   ##selector               hide an element everywhere
 *   a.example,~b.example##s  hide on a.example except b.example
 *   @@domain##selector       never hide on that site
 *   ! comment                ignored
 */

const MAX_SELECTOR_LENGTH = 512;

/**
 * @param {string} text
 * @returns {{
 *   dnr: {priority: number, action: {type: string}, condition: {urlFilter: string}}[],
 *   cosmetic: {selector: string, domains: string[], exclude: string[], exception: boolean}[],
 *   issues: {line: number, message: string}[],
 * }}
 */
export function compileCustomRules(text) {
  const dnr = [];
  const cosmetic = [];
  const issues = [];

  const lines = String(text ?? '').split('\n');
  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index].trim();
    if (!line || line.startsWith('!')) continue;

    if (line.includes('##') || line.includes('#@#')) {
      const parsed = parseCosmetic(line);
      if (typeof parsed === 'string') issues.push({ line: index + 1, message: parsed });
      else cosmetic.push(parsed);
      continue;
    }

    if (line.includes('$')) {
      issues.push({ line: index + 1, message: 'rule options ($) are not supported' });
      continue;
    }

    const parsed = parseNetwork(line);
    if (typeof parsed === 'string') issues.push({ line: index + 1, message: parsed });
    else dnr.push(parsed);
  }

  return { dnr, cosmetic, issues };
}

/**
 * @param {string} line
 * @returns {{priority: number, action: {type: string}, condition: {urlFilter: string}} | string}
 */
export function parseNetwork(line) {
  let body = line;
  let exception = false;
  if (body.startsWith('@@')) {
    exception = true;
    body = body.slice(2);
  }
  if (!body) return 'empty rule';

  let filter = null;
  if (body.startsWith('||')) {
    const host = body.slice(2).replace(/\^$/, '').toLowerCase();
    if (!isHost(host)) return 'not a valid host';
    filter = `||${host}^`;
  } else if (body.startsWith('|')) {
    const url = body.slice(1);
    if (!url.includes('://')) return 'a | rule needs a full URL';
    filter = `|${url}`;
  } else if (body.startsWith('/')) {
    if (body.length <= 2) return 'empty path rule';
    if (body.endsWith('/')) return 'regular expressions are not supported';
    filter = body;
  } else if (isHost(body.toLowerCase())) {
    filter = `||${body.toLowerCase()}^`;
  } else if (body.length >= 3 && body.includes('.')) {
    filter = body;
  } else {
    return 'unrecognised rule syntax';
  }

  return {
    priority: exception ? 500 : 400,
    action: { type: exception ? 'allow' : 'block' },
    condition: { urlFilter: filter },
  };
}

/**
 * @param {string} line
 * @returns {{selector: string, domains: string[], exclude: string[], exception: boolean} | string}
 */
export function parseCosmetic(line) {
  const marker = line.includes('#@#') ? '#@#' : '##';
  const at = line.indexOf(marker);
  if (at === -1) return 'not a cosmetic rule';

  const domainPart = line.slice(0, at).trim();
  const selector = line.slice(at + marker.length).trim();
  const exception = marker === '#@#' || domainPart.startsWith('@@');

  if (!selector) return 'missing selector';
  if (selector.length > MAX_SELECTOR_LENGTH) return 'selector too long';
  if (!isBalancedSelector(selector)) return 'unbalanced selector';

  const domains = [];
  const exclude = [];
  const cleaned = domainPart.replace(/^@@/, '');
  for (const entry of cleaned.split(',')) {
    const domain = entry.trim().toLowerCase();
    if (!domain) continue;
    if (domain.startsWith('~')) exclude.push(domain.slice(1));
    else domains.push(domain);
  }

  return { selector, domains, exclude, exception };
}

/**
 * @param {string} hostname
 * @param {{domains: string[], exclude: string[]}} rule
 */
export function cosmeticRuleApplies(rule, hostname) {
  const host = String(hostname || '').toLowerCase();
  const matches = (domain) => host === domain || host.endsWith(`.${domain}`);
  if (rule.exclude.some(matches)) return false;
  if (!rule.domains.length) return true;
  return rule.domains.some(matches);
}

/**
 * The selectors a host should hide, given the user's custom rule text.
 *
 * `@@domain##selector` and `#@#selector` remove the same selector for that host.
 *
 * @param {string} text
 * @param {string} hostname
 * @returns {string[]}
 */
export function selectorsForCustomRules(text, hostname) {
  const { cosmetic } = compileCustomRules(text);
  const exceptions = new Set(
    cosmetic
      .filter((rule) => rule.exception && cosmeticRuleApplies(rule, hostname))
      .map((rule) => rule.selector)
  );
  return cosmetic
    .filter((rule) => !rule.exception && cosmeticRuleApplies(rule, hostname))
    .map((rule) => rule.selector)
    .filter((selector) => !exceptions.has(selector));
}

function isHost(value) {
  if (!value || value.length > 253 || !value.includes('.')) return false;
  return /^[a-z0-9.-]+$/.test(value);
}

function isBalancedSelector(selector) {
  if (selector.includes('\n')) return false;
  let depth = 0;
  let quote = null;
  for (const character of selector) {
    if (quote) {
      if (character === quote) quote = null;
      continue;
    }
    if (character === '"' || character === "'") quote = character;
    else if (character === '[' || character === '(') depth += 1;
    else if (character === ']' || character === ')') {
      depth -= 1;
      if (depth < 0) return false;
    }
  }
  return depth === 0 && quote === null;
}
