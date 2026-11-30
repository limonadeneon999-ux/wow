#!/usr/bin/env node
/**
 * Build the Safari web extension resources.
 *
 * Sources live in VOID/SafariExtension/Sources as ES modules so they can be
 * unit tested with Node. Safari content scripts cannot be ES modules, so this
 * script bundles each entry point into a self-contained IIFE and copies the
 * generated rulesets and stylesheets into Resources.
 *
 * Run with: npm run build:extension
 */

import { build } from 'esbuild';
import { cp, mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import process from 'node:process';

const root = process.cwd();
const sources = path.join(root, 'VOID/SafariExtension/Sources');
const resources = path.join(root, 'VOID/SafariExtension/Resources');
const compiled = path.join(root, 'VOID/Filters/compiled');

const bundles = [
  { entry: 'content-entry.js', out: 'content/void-content.js' },
  { entry: 'background/service.js', out: 'background/void-background.js' },
  { entry: 'ui/popup.js', out: 'popup/popup.js' },
  { entry: 'ui/options.js', out: 'options/options.js' },
];

for (const bundle of bundles) {
  await build({
    entryPoints: [path.join(sources, bundle.entry)],
    outfile: path.join(resources, bundle.out),
    bundle: true,
    format: 'iife',
    target: ['safari16', 'chrome110'],
    platform: 'browser',
    legalComments: 'none',
    logLevel: 'warning',
  });
}

await mkdir(path.join(resources, 'styles'), { recursive: true });
await cp(path.join(sources, 'ui/void.css'), path.join(resources, 'styles/void.css'));

await mkdir(path.join(resources, 'rules'), { recursive: true });
await cp(path.join(compiled, 'void-dnr.json'), path.join(resources, 'rules/void-dnr.json'));
await cp(
  path.join(compiled, 'void-content-blocker.json'),
  path.join(resources, 'rules/void-content-blocker.json')
);

const manifestPath = path.join(resources, 'manifest.json');
const manifest = JSON.parse(await readFile(manifestPath, 'utf8'));
const filtersManifest = JSON.parse(await readFile(path.join(compiled, 'void-filters-manifest.json'), 'utf8'));

const summary = {
  // Tied to the rule content, not to the clock: rebuilding without changing the
  // lists must not dirty the tree, so CI can assert the bundles are current.
  generatedAt: filtersManifest.generatedAt,
  ruleCounts: filtersManifest.ruleCounts,
  hashes: filtersManifest.hashes,
  sources: filtersManifest.sources.map((source) => ({
    id: source.id,
    name: source.name,
    license: source.license,
    category: source.category,
  })),
};
await writeFile(
  path.join(resources, 'rules/void-rules-manifest.json'),
  `${JSON.stringify(summary, null, 2)}\n`
);

// Keep the web extension version aligned with the macOS app version.
const appVersion = (await readFile(path.join(root, 'VOID/VERSION'), 'utf8')).trim();
if (manifest.version !== appVersion) {
  manifest.version = appVersion;
  await writeFile(manifestPath, `${JSON.stringify(manifest, null, 2)}\n`);
}

console.log(`VOID extension built: ${manifest.version}, ${filtersManifest.ruleCounts.dnr} DNR rules, ${filtersManifest.ruleCounts.contentBlocker} content blocker rules`);
