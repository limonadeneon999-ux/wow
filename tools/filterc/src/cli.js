#!/usr/bin/env node
/**
 * filterc — compile VOID filter lists into Safari rulesets.
 *
 * Usage:
 *   node tools/filterc/src/cli.js --config VOID/Filters/filters.config.json
 *   node tools/filterc/src/cli.js --config ... --include-remote
 *   node tools/filterc/src/cli.js --config ... --check
 */

import { mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import process from 'node:process';

import { compileConfig } from './compile.js';

function parseArgs(argv) {
  const args = { config: 'VOID/Filters/filters.config.json', out: null, includeRemote: false, check: false, generatedAt: null };
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg === '--config') args.config = argv[++i];
    else if (arg === '--out') args.out = argv[++i];
    else if (arg === '--include-remote') args.includeRemote = true;
    else if (arg === '--check') args.check = true;
    else if (arg === '--generated-at') args.generatedAt = argv[++i];
    else if (arg === '--help' || arg === '-h') {
      console.log('filterc --config <file> [--out <dir>] [--include-remote] [--check] [--generated-at <iso>]');
      process.exit(0);
    } else {
      throw new Error(`unknown argument: ${arg}`);
    }
  }
  return args;
}

const args = parseArgs(process.argv.slice(2));
const root = process.cwd();
const configPath = path.resolve(root, args.config);
const config = JSON.parse(await readFile(configPath, 'utf8'));
const outDir = path.resolve(root, args.out ?? config.output?.directory ?? 'VOID/Filters/compiled');

const sources = config.sources.map((source) => {
  if (source.remote && !args.includeRemote) return { ...source, enabled: false };
  return source;
});

const result = await compileConfig({
  sources,
  budgets: config.budgets,
  generatedAt: args.generatedAt ?? new Date(0).toISOString(),
  root,
});

const outputs = {
  'void-content-blocker.json': result.files['void-content-blocker.json'],
  'void-dnr.json': result.files['void-dnr.json'],
  'void-filters-manifest.json': `${JSON.stringify(result.manifest, null, 2)}\n`,
};

if (args.check) {
  let drift = false;
  for (const [name, content] of Object.entries(outputs)) {
    const file = path.join(outDir, name);
    let existing = null;
    try {
      existing = await readFile(file, 'utf8');
    } catch {
      existing = null;
    }
    if (existing !== content) {
      console.error(`drift: ${path.relative(root, file)} is out of date`);
      drift = true;
    }
  }
  if (drift) {
    console.error('Run `npm run build:lists` and commit the result.');
    process.exit(1);
  }
  console.log('compiled filter output is up to date');
  process.exit(0);
}

await mkdir(outDir, { recursive: true });
for (const [name, content] of Object.entries(outputs)) {
  await writeFile(path.join(outDir, name), content);
}

console.log(
  `VOID filters: ${result.manifest.ruleCounts.contentBlocker} content blocker rules, ` +
  `${result.manifest.ruleCounts.dnr} DNR rules, ${result.diagnostics.total} diagnostics`,
);
const diagnostics = result.diagnostics.toJSON();
for (const [reason, count] of Object.entries(diagnostics)) {
  console.log(`  ${reason}: ${count}`);
}
