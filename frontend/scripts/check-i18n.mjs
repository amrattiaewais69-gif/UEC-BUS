// Checks that every literal t('key') used in src exists in en.json and ar.json,
// and that en.json / ar.json have identical key sets.
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const en = JSON.parse(readFileSync(join(root, 'src/i18n/locales/en.json'), 'utf8'));
const ar = JSON.parse(readFileSync(join(root, 'src/i18n/locales/ar.json'), 'utf8'));

function flat(obj, prefix = '', out = new Set()) {
  for (const [k, v] of Object.entries(obj)) {
    const key = prefix ? `${prefix}.${k}` : k;
    if (v && typeof v === 'object' && !Array.isArray(v)) flat(v, key, out);
    else out.add(key);
  }
  return out;
}

const enKeys = flat(en);
const arKeys = flat(ar);

const missingInAr = [...enKeys].filter((k) => !arKeys.has(k));
const missingInEn = [...arKeys].filter((k) => !enKeys.has(k));

function walk(dir, files = []) {
  for (const entry of readdirSync(dir)) {
    const full = join(dir, entry);
    if (statSync(full).isDirectory()) walk(full, files);
    else if (/\.(ts|tsx)$/.test(entry)) files.push(full);
  }
  return files;
}

const used = new Set();
for (const file of walk(join(root, 'src'))) {
  const text = readFileSync(file, 'utf8');
  const re = /\bt\(\s*'([^']+)'/g;
  let m;
  while ((m = re.exec(text))) used.add(m[1]);
  const re2 = /\bt\(\s*"([^"]+)"/g;
  while ((m = re2.exec(text))) used.add(m[1]);
}

function has(key) {
  let node = en;
  for (const part of key.split('.')) {
    if (!node || typeof node !== 'object' || !(part in node)) return false;
    node = node[part];
  }
  return typeof node === 'string';
}

const missingUsed = [...used].filter((k) => !has(k)).sort();

console.log('en keys:', enKeys.size, '| ar keys:', arKeys.size);
console.log('literal t() keys used:', used.size);
console.log('missing in ar.json:', missingInAr.length ? missingInAr : 'none');
console.log('missing in en.json:', missingInEn.length ? missingInEn : 'none');
console.log('used but missing in en.json:', missingUsed.length ? missingUsed : 'none');
