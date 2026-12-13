// Arabe littéraire enregistré : tout ce que l'appli lit en arabe standard a son extrait. node --test tests/
// (mots, répliques, mots isolés des phrases, noms des lettres et mots exemples de l'alphabet)
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, existsSync } from 'node:fs';
import { LETTERS } from '../js/alphabet-data.js';

const root = new URL('../', import.meta.url);
const json = p => JSON.parse(readFileSync(new URL(p, root), 'utf8'));
const content = json('content.json'), ar = json('audio/ar/index.json'), tn = json('audio/tn/index.json');
const has = t => !!(ar.byText[t.trim()] || tn.byText[t.trim()]);
const tokensAr = s => s.split(/\s+/).map(t => t.replace(/[.,،؟!:]+$/g, '')).filter(t => t && !/^[.,،؟!:?]+$/.test(t));
const suffix = t => /^\s*ـ|ـ\s*$/.test(t);

test('chaque mot du cours a son enregistrement en arabe littéraire', () => {
  for (const w of content.units.flatMap(u => u.vocab || [])) if (!suffix(w.ar)) assert.ok(has(w.ar), `${w.id} ${w.ar}`);
});
test('chaque réplique et chaque mot des phrases ont leur enregistrement', () => {
  for (const l of content.units.flatMap(u => u.dialogue || [])) {
    assert.ok(has(l.ar), l.ar);
    for (const t of tokensAr(l.ar)) if (!suffix(t)) assert.ok(has(t), t);
  }
});
test('les noms des lettres et leurs mots exemples sont enregistrés', () => {
  for (const L of LETTERS) { assert.ok(has(L.name), L.nameLat); assert.ok(has(L.word), L.word); }
});
test('chaque extrait de l\u2019index existe', () => {
  assert.ok(ar.v);
  for (const id of new Set(Object.values(ar.byText))) assert.ok(existsSync(new URL(`audio/ar/${id}.mp3`, root)), id);
});
