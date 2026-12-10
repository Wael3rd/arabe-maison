// Harnais différentiel PWA <-> appli native.
//
// Recopie À L'IDENTIQUE les fonctions de fusion de la PWA : le texte de js/cloud.js (de `const maxMap`
// jusqu'à `const sameJson` : maxMap, maxCounter, clone, recompute, fromRemote, mergeInto, toRemote, norm,
// applyRemote) et de js/store.js (zeroCounter, normalizeProfile) est lu tel quel et exécuté, avec de
// petits remplaçants pour `store`, `ls`, `deviceId` et `syncedKey`. Aucune ligne de fusion n'est réécrite.
//
// Génère des scénarios aléatoires à graine fixe et écrit ce que la PWA en fait dans
// app/src/test/resources/sync/pwa-scenarios.json.gz (compressé). Le test Kotlin PwaDifferentialTest rejoue chaque
// scénario avec SyncMerge et compare.
//
// Lancer depuis android/ : node tools/sync/pwa-harness.mjs [nombre] [graine]
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(here, '..', '..', '..');
const OUT = path.resolve(here, '..', '..', 'app', 'src', 'test', 'resources', 'sync', 'pwa-scenarios.json.gz');
const COUNT = +(process.argv[2] || 400);
const SEED = +(process.argv[3] || 20261210);

// ---------- code de la PWA, lu tel quel ----------
function slice(src, from, to, file) {
  const a = src.indexOf(from), b = src.indexOf(to, a);
  if (a < 0 || b < 0) throw new Error(`${file} : repères « ${from} » / « ${to} » introuvables`);
  return src.slice(a, b);
}
const cloudSrc = fs.readFileSync(path.join(repoRoot, 'js', 'cloud.js'), 'utf8');
const storeSrc = fs.readFileSync(path.join(repoRoot, 'js', 'store.js'), 'utf8');
const mergeSrc = slice(cloudSrc, 'const maxMap', 'const sameJson', 'js/cloud.js');
const helpersSrc = slice(storeSrc, 'export const zeroCounter', 'export const DEFAULT_SETTINGS', 'js/store.js').replace(/^export /gm, '');
for (const fn of ['maxMap', 'maxCounter', 'recompute', 'fromRemote', 'mergeInto', 'toRemote', 'applyRemote'])
  if (!new RegExp(`(function ${fn}\\b|const ${fn}\\b)`).test(mergeSrc)) throw new Error('fonction absente du texte copié : ' + fn);
const pwaSource = helpersSrc + '\n' + mergeSrc;
const pwaHash = crypto.createHash('sha256').update(pwaSource).digest('hex').slice(0, 16);

// eslint-disable-next-line no-new-func
const factory = new Function('store', 'ls', 'deviceId', 'syncedKey',
  pwaSource + '\nreturn { zeroCounter, normalizeProfile, maxMap, maxCounter, clone, recompute, fromRemote, mergeInto, toRemote, norm, applyRemote };');

// ---------- hasard à graine fixe ----------
function mulberry32(a) { return () => { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
const rnd = mulberry32(SEED);
const ri = (a, b) => a + Math.floor(rnd() * (b - a + 1));
const pick = arr => arr[Math.floor(rnd() * arr.length)];
const chance = p => rnd() < p;
const subset = (arr, p) => arr.filter(() => chance(p));
const clone = o => JSON.parse(JSON.stringify(o));

const DAYS = ['2026-11-30', '2026-12-01', '2026-12-02', '2026-12-05', '2026-12-07', '2026-12-08', '2026-12-09'];
const weekOf = d => (d < '2026-12-07' ? '2026-11-30' : '2026-12-07');
const NODES = ['u1-learn1', 'u1-learn2', 'u1-quiz', 'u2-learn1', 'u3-review', 'u5-learn2'];
const WORDS = ['u1w1', 'u1w2', 'u1w3', 'u2w1', 'u2w3', 'u5w3', 'u7w2'];
const CHECKS = ['u10', 'u11', 'u12', 'u20', 'u21', 'u120'];
const NAMES = ['Yasmine', 'Adam', 'Inès', 'ines', ' Ines ', 'Sarah', 'Zayd', 'Éléa', 'elea', 'Adam'];
const DEVICES = ['dpwa0001', 'dpwa0002', 'dnat0001', 'dnat0002', 'dold'];
const T0 = 1765000000000;
const ts = () => T0 + ri(0, 25) * 60000; // petites plages : des égalités de dates arrivent
let idSeq = 0;
const newId = () => 'p' + (T0 + (idSeq++) * 7919).toString(36);

function counter(scale = 1) {
  const c = { xp: 0, days: {}, weeks: {} };
  for (const d of subset(DAYS, 0.4)) {
    const v = ri(1, 40) * scale; c.days[d] = v; c.weeks[weekOf(d)] = (c.weeks[weekOf(d)] || 0) + v; c.xp += v;
  }
  if (chance(0.2)) c.xp += ri(1, 30); // XP d'avant le suivi par jour
  return c;
}
/** Version plus ancienne d'un compteur (moins de progrès). */
function stale(c) {
  if (!c || chance(0.4)) return clone(c);
  const o = clone(c);
  for (const k of Object.keys(o.days)) if (chance(0.5)) o.days[k] = ri(0, o.days[k]);
  for (const k of Object.keys(o.weeks)) if (chance(0.5)) o.weeks[k] = ri(0, o.weeks[k]);
  o.xp = ri(0, o.xp);
  return o;
}
/** Version plus récente d'un compteur (plus de progrès). */
function ahead(c) {
  const o = clone(c || { xp: 0, days: {}, weeks: {} });
  const d = pick(DAYS), v = ri(1, 25);
  o.days[d] = (o.days[d] || 0) + v; o.weeks[weekOf(d)] = (o.weeks[weekOf(d)] || 0) + v; o.xp += v;
  return o;
}
function sumCounters(list) {
  const t = { xp: 0, days: {}, weeks: {} };
  for (const c of list) {
    t.xp += c.xp || 0;
    for (const k in c.days) t.days[k] = (t.days[k] || 0) + c.days[k];
    for (const k in c.weeks) t.weeks[k] = (t.weeks[k] || 0) + c.weeks[k];
  }
  return t;
}

function baseProfile(name) {
  return {
    id: newId(), name: name ?? pick(NAMES), avatar: pick(['🐱', '🦁', '🐼', '🦊']), color: pick(['#e76f51', '#2a9d8f', '#264653']),
    xp: 0, days: {}, weeks: {}, hearts: ri(0, 5), heartsTs: ts(),
    done: Object.fromEntries(subset(NODES, 0.4).map(n => [n, { n: ri(1, 4), at: ts() }])),
    words: Object.fromEntries(subset(WORDS, 0.4).map(w => [w, { s: ri(0, 5), n: ri(1, 9), t: ts() }])),
    freezes: ri(0, 2), freezeWeek: pick(['2026-11-30', '2026-12-07']),
    frozen: Object.fromEntries(subset(DAYS, 0.15).map(d => [d, true])),
    checks: Object.fromEntries(subset(CHECKS, 0.4).map(k => [k, chance(0.7)])),
    created: pick(['2026-11-01', '2026-11-15', '2026-12-01']),
    rev: pick([0, 0, 0, 1, 2]), imt: ts(), hmt: ts(),
  };
}

/** Une variante d'un profil (ce qu'un appareil en a fait depuis). */
function mutate(b) {
  const p = clone(b);
  if (chance(0.5)) for (const n of subset(NODES, 0.3)) { const d = p.done[n] || { n: 0, at: 0 }; p.done[n] = { n: d.n + ri(0, 2), at: Math.max(d.at, ts()) }; }
  if (chance(0.6)) for (const w of subset(WORDS, 0.3)) p.words[w] = { s: ri(0, 5), n: ri(1, 12), t: ts() };
  if (chance(0.4)) for (const k of subset(CHECKS, 0.3)) p.checks[k] = chance(0.6);
  if (chance(0.3)) for (const d of subset(DAYS, 0.2)) p.frozen[d] = true;
  if (chance(0.3)) { p.hearts = ri(0, 5); p.heartsTs = ts(); p.hmt = ts(); }
  if (chance(0.25)) { p.name = pick(NAMES); p.avatar = pick(['🐯', '🐸']); p.imt = ts(); }
  if (chance(0.25)) { p.freezeWeek = pick(['2026-11-30', '2026-12-07']); p.freezes = ri(0, 2); }
  if (chance(0.15)) p.created = pick(['2026-10-20', '2026-11-15', '2026-12-03']);
  return p;
}
function wipe(p) { // remise à zéro (store.resetProfile)
  Object.assign(p, { xp: 0, days: {}, weeks: {}, hearts: 5, done: {}, words: {}, frozen: {}, checks: {}, rev: (p.rev || 0) + 1 });
  if (chance(0.5)) mutate(p);
  return p;
}

/** Profil au format local (store) vu par l'appareil `me`. */
function asLocal(p, me, mine, devs, sloppy) {
  const o = clone(p);
  o.mine = clone(mine);
  o.dev = clone(devs);
  if (chance(0.05)) o.dev[me] = stale(mine); // reliquat improbable : recompute doit l'ignorer
  const t = sumCounters([o.mine, ...Object.entries(o.dev).filter(([d]) => d !== me).map(([, c]) => c)]);
  Object.assign(o, t);
  if (sloppy && chance(0.5)) o.xp += ri(1, 9); // total incohérent : doit être recalculé ou gardé pareil
  return o;
}
/** Profil au format distant (toRemote d'un autre appareil). */
function asRemote(p, devs) {
  const o = clone(p);
  o.dev = clone(devs);
  Object.assign(o, sumCounters(Object.values(o.dev)));
  return o;
}
/** Profil d'avant la synchro (sans mine, dev, rev, imt, hmt) : normalizeProfile le complète. */
function oldFormat(p) {
  const o = clone(p);
  for (const k of ['mine', 'dev', 'rev', 'imt', 'hmt']) delete o[k];
  return o;
}

function scenario(i) {
  const me = pick(DEVICES);
  const others = DEVICES.filter(d => d !== me);
  const unknownFields = i % 10 === 7;
  const sloppy = chance(0.1);
  const local = [], remote = {};
  const ids = [];

  // Profils présents des deux côtés.
  for (let k = ri(0, 3); k > 0; k--) {
    const b = baseProfile();
    ids.push(b.id);
    const truth = Object.fromEntries([me, ...subset(others, 0.5)].map(d => [d, counter()]));
    let L = mutate(b), R = mutate(b);
    const lr = chance(0.12), rr = !lr && chance(0.12);
    if (lr) wipe(L); if (rr) wipe(R);
    const localDevs = {}, remoteDevs = {};
    for (const [d, c] of Object.entries(truth)) {
      if (d === me) continue;
      if (chance(0.8)) localDevs[d] = lr ? { xp: 0, days: {}, weeks: {} } : stale(c);
      if (chance(0.9)) remoteDevs[d] = rr ? { xp: 0, days: {}, weeks: {} } : (chance(0.3) ? ahead(c) : stale(c));
    }
    let mine = lr ? (chance(0.5) ? counter() : { xp: 0, days: {}, weeks: {} }) : (chance(0.5) ? ahead(truth[me]) : clone(truth[me]));
    if (chance(0.7)) remoteDevs[me] = rr ? { xp: 0, days: {}, weeks: {} } : (chance(0.15) ? ahead(truth[me]) : stale(truth[me]));
    if (chance(0.1)) { R.rev = L.rev; } // remise à zéro faite des deux côtés
    local.push(asLocal(L, me, mine, localDevs, sloppy));
    remote[b.id] = asRemote(R, remoteDevs);
  }
  // Profils seulement ici.
  for (let k = ri(0, 2); k > 0; k--) {
    const b = baseProfile();
    ids.push(b.id);
    const devs = chance(0.3) ? { [pick(others)]: counter() } : {};
    const L = asLocal(b, me, counter(), devs, sloppy);
    local.push(chance(0.08) ? oldFormat(L) : L);
  }
  // Profils seulement dans le compte.
  for (let k = ri(0, 2); k > 0; k--) {
    const b = baseProfile();
    ids.push(b.id);
    const devs = Object.fromEntries(subset(others, 0.6).map(d => [d, counter()]));
    if (chance(0.3)) devs[me] = counter(); // cet appareil y avait déjà écrit (réinstallation...)
    remote[b.id] = asRemote(b, devs);
  }
  const firstSync = chance(0.45);
  // Premier jumelage : un profil local du même prénom (casse, accents, espaces) qu'un profil du compte.
  if (firstSync && chance(0.7)) {
    const rv = Object.values(remote);
    for (let k = ri(1, 2); k > 0 && rv.length; k--) {
      const r = pick(rv);
      const variants = { 'Inès': ['ines', ' INÈS', 'Ines'], 'ines': ['Inès'], ' Ines ': ['inès'], 'Éléa': ['elea', 'ELEA '], 'elea': ['Éléa'] };
      const name = chance(0.5) && variants[r.name] ? pick(variants[r.name]) : r.name;
      const b = baseProfile(name);
      ids.push(b.id);
      local.push(asLocal(b, me, counter(), chance(0.3) ? { [pick(others)]: counter() } : {}, sloppy));
    }
  }
  const allIds = [...ids, 'pinconnu'];
  const localGone = Object.fromEntries(subset(allIds, 0.12).map(id => [id, ts()]));
  const remoteGone = Object.fromEntries(subset(allIds, 0.12).map(id => [id, ts()]));
  const currentId = chance(0.15) ? null : (chance(0.1) ? 'pinconnu' : (local.length ? pick(local).id : null));

  if (unknownFields) {
    for (const r of Object.values(remote)) if (chance(0.8)) r.futur = { badge: ri(1, 9), parent: 'x' };
    for (const p of local) if (chance(0.5)) p.ici = ri(1, 9);
  }
  // Ordre des profils dans le compte : mélangé (l'ordre de lecture de Firestore n'est pas garanti).
  const remoteOrdered = Object.fromEntries(Object.entries(remote).sort(() => rnd() - 0.5));
  // Pour la transaction : une autre version du compte, relue au moment d'écrire.
  const txRemote = {};
  for (const [id, r] of Object.entries(remoteOrdered)) if (chance(0.5)) {
    const t = mutate(r);
    t.dev = clone(r.dev);
    for (const d of subset(Object.keys(t.dev), 0.5)) t.dev[d] = ahead(t.dev[d]);
    if (chance(0.08)) wipe(t), t.dev = {};
    Object.assign(t, sumCounters(Object.values(t.dev)));
    txRemote[id] = t;
  }
  return { i, me, firstSync, unknownFields, local, localGone, currentId, remote: remoteOrdered, remoteGone, txRemote };
}

function runPwa(sc) {
  const store = {
    profiles: null, gone: clone(sc.localGone), currentId: sc.currentId,
    saveGone() {}, select(id) { this.currentId = id; },
  };
  const ls = { get: () => !sc.firstSync, set() {}, del() {} };
  const m = factory(store, ls, sc.me, () => 'ar.syncedOnce:u1');
  store.profiles = clone(sc.local).map(m.normalizeProfile); // comme store.js au chargement
  const changed = m.applyRemote({ gone: clone(sc.remoteGone), profiles: clone(sc.remote) });
  const out = { profiles: clone(store.profiles), gone: clone(store.gone), currentId: store.currentId, changed };
  out.toRemote = store.profiles.map(p => m.toRemote(p));
  // Transaction (syncNow étape 2) : relire le compte, fusionner, écrire toRemote(p).
  out.tx = {};
  for (const p of store.profiles) {
    const r = sc.txRemote[p.id];
    if (!r) continue;
    const q = clone(p);
    m.mergeInto(q, clone(r));
    out.tx[p.id] = { profile: q, toRemote: m.toRemote(q) };
  }
  return out;
}

const scenarios = [];
for (let i = 0; i < COUNT; i++) {
  const sc = scenario(i);
  sc.expected = runPwa(sc);
  scenarios.push(sc);
}
const stats = {
  scenarios: scenarios.length,
  profiles: scenarios.reduce((n, s) => n + s.expected.profiles.length, 0),
  firstSync: scenarios.filter(s => s.firstSync).length,
  withUnknownFields: scenarios.filter(s => s.unknownFields).length,
  transactions: scenarios.reduce((n, s) => n + Object.keys(s.expected.tx).length, 0),
};
fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, zlib.gzipSync(JSON.stringify({ seed: SEED, pwaHash, stats, scenarios }), { level: 9 }));
console.log('PWA', pwaHash, JSON.stringify(stats), '->', path.relative(process.cwd(), OUT), (fs.statSync(OUT).size / 1024).toFixed(0) + ' Ko');
