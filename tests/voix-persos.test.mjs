// Voix tunisiennes et personnages : node --test tests/
// L'index des extraits couvre tout le cours, chaque réplique joue son propre enregistrement,
// et chaque fichier mis en cache par le service worker existe.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, existsSync } from 'node:fs';

const root = new URL('../', import.meta.url);
const json = p => JSON.parse(readFileSync(new URL(p, root), 'utf8'));
const content = json('content.json');
const ix = json('audio/tn/index.json');
const words = content.units.flatMap(u => u.vocab || []).filter(w => w.tn);
const lines = content.units.flatMap(u => (u.dialogue || []).map((l, i) => ({ id: `${u.id}d${i}`, l })));

test('chaque mot tunisien a son enregistrement', () => {
  assert.ok(words.length > 100);
  for (const w of words) assert.ok(ix.byText[w.tn] || ix.byText[w.tn.trim()], w.id);
});

test('chaque réplique a son tunisien et joue son propre enregistrement', () => {
  assert.equal(lines.length, 59);
  for (const { id, l } of lines) {
    assert.ok(ix.lines[id], `${id} sans tunisien`);
    assert.equal(ix.lat[id], l.tnLat || '', `${id} : la réplique a changé depuis l'enregistrement`);
    assert.equal(ix.byText[ix.lines[id]], id, `${id} jouerait un autre extrait`);
  }
});

test('chaque extrait de l’index existe', () => {
  const ids = new Set(Object.values(ix.byText));
  assert.ok(ix.v && ids.size > 150);
  for (const id of ids) assert.ok(existsSync(new URL(`audio/tn/${id}.mp3`, root)), id);
});

test('les personnages du service worker existent et sont des animations Lottie', () => {
  const sw = readFileSync(new URL('sw.js', root), 'utf8');
  assert.match(sw, /'js\/persos\.js', 'js\/dual\.js', 'js\/alphabet\.js', 'js\/alphabet-data\.js', 'js\/vendor\/lottie\.min\.js'/);
  const states = ['repos', 'parle', 'content', 'fete', 'etonne', 'triste', 'reflechit', 'salut', 'niveau'];
  const files = states.flatMap(s => ['fennec', ...(s === 'niveau' ? [] : ['herisson'])].map(w => `persos/${w}_${s}.json`));
  assert.equal(files.length, 17);
  for (const f of files) {
    const a = json(f);
    assert.ok(Array.isArray(a.layers) && a.layers.length && a.fr === 30 && a.op > a.ip, f);
  }
});

test('le contenu du cours n’est pas modifié par les voix', () => {
  for (const { l } of lines) assert.ok(!('tn' in l));
});
