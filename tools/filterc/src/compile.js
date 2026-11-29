/**
 * VOID filter pipeline: ABP lists in, Safari content blocker + DNR rulesets out.
 *
 * The pipeline is deterministic: the same inputs always produce byte-identical
 * output, so the generated files can be committed and diffed in review.
 */

import { createHash } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import path from 'node:path';

import { ParseDiagnostics, parseList } from './abp.js';
import { contentBlockerKey, cosmeticRuleToContentBlocker, networkRuleToContentBlocker } from './to-content-blocker.js';
import { dnrKey, networkRuleToDNR } from './to-dnr.js';

export const DEFAULT_BUDGETS = {
  contentBlocker: 60_000,
  dnr: 12_000,
};

/**
 * @typedef {Object} SourceSpec
 * @property {string} id
 * @property {string} name
 * @property {string} [url]
 * @property {string} [file]
 * @property {string} license
 * @property {string} [homepage]
 * @property {'ads'|'privacy'|'regional'|'annoyances'|'custom'} [category]
 * @property {boolean} [enabled]
 * @property {number} [priority]
 */

/**
 * @param {{sources: SourceSpec[], budgets?: typeof DEFAULT_BUDGETS, generatedAt?: string, root?: string}} options
 */
export async function compileConfig(options) {
  const root = options.root ?? process.cwd();
  const budgets = { ...DEFAULT_BUDGETS, ...(options.budgets ?? {}) };
  const diagnostics = new ParseDiagnostics();

  /** @type {{spec: SourceSpec, text: string, sha256: string}[]} */
  const loaded = [];

  for (const spec of options.sources) {
    if (spec.enabled === false) continue;
    let text;
    if (spec.file) {
      text = await readFile(path.resolve(root, spec.file), 'utf8');
    } else if (spec.url) {
      text = await fetchText(spec.url);
    } else {
      throw new Error(`source ${spec.id} needs a file or url`);
    }
    loaded.push({ spec, text, sha256: sha256(text) });
  }

  return compileSources(loaded, { budgets, diagnostics, generatedAt: options.generatedAt });
}

/**
 * @param {{spec: SourceSpec, text: string, sha256: string}[]} sources
 * @param {{budgets: typeof DEFAULT_BUDGETS, diagnostics: ParseDiagnostics, generatedAt?: string}} options
 */
export function compileSources(sources, options) {
  const { budgets, diagnostics } = options;

  /** @type {Map<string, {rule: object, source: string, priority: number}>} */
  const contentBlockerRules = new Map();
  /** @type {Map<string, {rule: object, source: string, priority: number}>} */
  const dnrRules = new Map();

  /** @type {Record<string, {network: number, cosmetic: number, dropped: number}>} */
  const perSource = {};

  for (const { spec, text } of sources) {
    const priority = spec.priority ?? 0;
    const parsed = parseList(text, { diagnostics, source: spec.id });
    perSource[spec.id] = { network: parsed.network.length, cosmetic: parsed.cosmetic.length, dropped: 0 };

    for (const rule of parsed.network) {
      const cb = networkRuleToContentBlocker(rule);
      if (cb) addRule(contentBlockerRules, contentBlockerKey(cb), cb, spec.id, priority);
      else perSource[spec.id].dropped += 1;

      const dnr = networkRuleToDNR(rule, 1);
      if (dnr) addRule(dnrRules, dnrKey(dnr), dnr, spec.id, priority);
    }

    for (const rule of parsed.cosmetic) {
      const cb = cosmeticRuleToContentBlocker(rule);
      if (cb) addRule(contentBlockerRules, contentBlockerKey(cb), cb, spec.id, priority);
      else if (rule.kind === 'hide') perSource[spec.id].dropped += 1;
    }
  }

  // Block rules first, then ignore-previous-rules: a content blocker evaluates
  // rules in order, so exceptions must trail the rules they exempt.
  const orderedContentBlocker = [...contentBlockerRules.values()].sort((a, b) => {
    const aException = a.rule.action.type === 'ignore-previous-rules' ? 1 : 0;
    const bException = b.rule.action.type === 'ignore-previous-rules' ? 1 : 0;
    if (aException !== bException) return aException - bException;
    if (a.priority !== b.priority) return b.priority - a.priority;
    return 0;
  });

  const contentBlocker = orderedContentBlocker
    .slice(0, budgets.contentBlocker)
    .map((entry) => entry.rule);

  const droppedForBudget = Math.max(0, orderedContentBlocker.length - contentBlocker.length);
  if (droppedForBudget > 0) diagnostics.add('dropped-over-content-blocker-budget');

  const orderedDNR = [...dnrRules.values()].sort((a, b) => {
    if (a.priority !== b.priority) return b.priority - a.priority;
    return 0;
  });

  const dnr = orderedDNR.slice(0, budgets.dnr).map((entry, index) => ({ ...entry.rule, id: index + 1 }));
  if (orderedDNR.length > dnr.length) diagnostics.add('dropped-over-dnr-budget');

  const manifest = {
    schemaVersion: 1,
    identifier: 'void-core',
    displayName: 'VOID Core',
    generatedAt: options.generatedAt ?? new Date(0).toISOString(),
    ruleCounts: {
      contentBlocker: contentBlocker.length,
      dnr: dnr.length,
    },
    budgets,
    sources: sources.map(({ spec, sha256: sourceHash }) => ({
      id: spec.id,
      name: spec.name,
      license: spec.license,
      homepage: spec.homepage ?? null,
      category: spec.category ?? 'ads',
      priority: spec.priority ?? 0,
      sha256: sourceHash,
      rules: perSource[spec.id],
    })),
    diagnostics: diagnostics.toJSON(),
  };

  const contentBlockerJSON = JSON.stringify(contentBlocker);
  const dnrJSON = JSON.stringify(dnr);

  return {
    contentBlocker,
    dnr,
    manifest: {
      ...manifest,
      hashes: {
        contentBlocker: sha256(contentBlockerJSON),
        dnr: sha256(dnrJSON),
      },
    },
    files: {
      'void-content-blocker.json': contentBlockerJSON,
      'void-dnr.json': dnrJSON,
    },
    diagnostics,
  };
}

function addRule(map, key, rule, source, priority) {
  const existing = map.get(key);
  if (existing && existing.priority >= priority) return;
  map.set(key, { rule, source, priority });
}

export function sha256(text) {
  return createHash('sha256').update(text, 'utf8').digest('hex');
}

async function fetchText(url) {
  const response = await fetch(url, {
    headers: { 'user-agent': 'VOID-FilterCompiler/1.0 (+https://github.com/limonadeneon999-ux/wow)' },
    redirect: 'follow',
  });
  if (!response.ok) throw new Error(`failed to fetch ${url}: HTTP ${response.status}`);
  return await response.text();
}
