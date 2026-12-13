// Hors ligne : chaque module de l'appli est dans la copie du service worker. node --test tests/
// Un module oublié = une appli qui ne démarre plus sans connexion (import en échec).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';

const root = new URL('../', import.meta.url);
const sw = readFileSync(new URL('sw.js', root), 'utf8');

test('chaque module importé est mis en cache par le service worker', () => {
  const mods = new Set(['app.js']);
  for (const f of readdirSync(new URL('js/', root)).filter(f => f.endsWith('.js'))) {
    const src = readFileSync(new URL(`js/${f}`, root), 'utf8');
    for (const m of src.matchAll(/(?:from|import) '\.\/([\w-]+\.js)'/g)) mods.add(m[1]);
  }
  for (const m of mods) assert.ok(sw.includes(`'js/${m}'`), `js/${m} absent de SHELL dans sw.js`);
});
