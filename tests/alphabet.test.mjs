// Alphabet : données cohérentes et identifiants de progression uniques. node --test tests/
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { LETTERS, GROUPS } from '../js/alphabet-data.js';

const core = LETTERS.filter(L => !L.extra);

test('28 lettres et 3 signes, chacun avec son identifiant à lui', () => {
  assert.equal(core.length, 28);
  assert.equal(LETTERS.length, 31);
  const ids = LETTERS.map(L => L.id);
  assert.equal(new Set(ids).size, ids.length, 'identifiant en double : ' + ids.filter((x, i) => ids.indexOf(x) !== i));
  for (const id of ids) assert.match(id, /^ab:[a-z0-9]+$/);
  assert.equal(LETTERS.find(L => L.l === 'ت').id, 'ab:ta');
  assert.equal(LETTERS.find(L => L.l === 'ط').id, 'ab:tta');
});

test('les paquets de la récitation reprennent les 28 lettres, dans l\u2019ordre', () => {
  assert.equal(GROUPS.join(''), core.map(L => L.l).join(''));
});

test('noms courts des enfants : jamais de hamza finale (« râ », pas « râ\u2019 »)', () => {
  for (const L of core) assert.doesNotMatch(L.name, /ء$|اء$/, L.nameLat);
});

test('chaque mot exemple contient sa lettre', () => {
  const plain = s => s.replace(/[\u064B-\u065F\u0670]/g, '').replace(/[أإآ]/g, 'ا');
  for (const L of LETTERS) assert.ok(plain(L.word).includes(L.l === 'لا' ? 'لا' : L.l), `${L.nameLat} : ${L.word}`);
});
