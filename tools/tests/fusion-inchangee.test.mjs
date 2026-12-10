// Le correctif de la boucle ne change la fusion que pour les cœurs à hmt égal.
//
// 1. Fusion : des scénarios aléatoires (graine fixe) passent dans applyRemote, puis dans la transaction
//    (mergeInto + toRemote), avec le code de production et avec le code du dépôt. Tous les champs autres que le
//    couple cœurs (XP, jours, semaines, compteurs par appareil, done, words, frozen, checks, gels, rev, gone,
//    identité, profil courant) doivent être identiques au caractère près. Le couple cœurs est le même qu'avant
//    quand hmt diffère ; à hmt égal c'est le couple le plus avancé des deux, jamais un mélange.
// 2. Décision d'écrire : le nouveau code ne saute une écriture que si le compte a déjà tout ce que le profil
//    apprendrait aux autres (seuls l'ordre des clés, les cases décochées ou la recharge naturelle diffèrent).
//
//   node tools/tests/fusion-inchangee.test.mjs [nombre de scénarios] [graine] [commit de référence]
import { pwaSources } from './pwa-sim.mjs';

const COUNT = +(process.argv[2] || 3000), SEED = +(process.argv[3] || 20261210), OLD_REF = process.argv[4] || '62d762f';

// ---------- fonctions de fusion de la PWA, lues telles quelles ----------
function load(src) {
  const cut = (s, a, b) => { const i = s.indexOf(a), j = s.indexOf(b, i); if (i < 0 || j < 0) throw new Error('repère introuvable : ' + a); return s.slice(i, j); };
  const merge = cut(src['cloud.js'], 'const maxMap', '/* ---------------- boucle de synchro');
  const helpers = cut(src['store.js'], 'export const zeroCounter', 'export const DEFAULT_SETTINGS').replace(/^export /gm, '');
  // eslint-disable-next-line no-new-func
  return new Function('store', 'ls', 'deviceId', 'syncedKey', helpers + merge +
    '\nreturn { normalizeProfile, mergeInto, toRemote, applyRemote, sameJson, sameProfile: typeof sameProfile === "function" ? sameProfile : null };');
}
const OLD = load(pwaSources(OLD_REF)), NEW = load(pwaSources());

// ---------- hasard à graine fixe ----------
function mulberry32(a) { return () => { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
const rnd = mulberry32(SEED);
const ri = (a, b) => a + Math.floor(rnd() * (b - a + 1));
const pick = arr => arr[Math.floor(rnd() * arr.length)];
const chance = p => rnd() < p;
const subset = (arr, p) => arr.filter(() => chance(p));
const clone = o => JSON.parse(JSON.stringify(o));
const shuffleKeys = o => Object.fromEntries(Object.entries(o).sort(() => rnd() - 0.5));

const DAYS = ['2026-11-30', '2026-12-01', '2026-12-02', '2026-12-05', '2026-12-07', '2026-12-08', '2026-12-09'];
const weekOf = d => (d < '2026-12-07' ? '2026-11-30' : '2026-12-07');
const NODES = ['u1-learn1', 'u1-learn2', 'u1-quiz', 'u2-learn1', 'u3-review', 'u5-learn2'];
const WORDS = ['u1w1', 'u1w2', 'u1w3', 'u2w1', 'u2w3', 'u5w3', 'u7w2'];
const CHECKS = ['u10', 'u11', 'u12', 'u20', 'u21', 'u120'];
const NAMES = ['Yasmine', 'Adam', 'Inès', 'ines', ' Ines ', 'Sarah', 'Zayd', 'Éléa', 'elea'];
const DEVICES = ['dpwa0001', 'dpwa0002', 'dpwa0003', 'dold'];
const R30 = 30 * 60e3;
const NOW = Date.now();
const T0 = NOW - 6 * 3600e3;
const ts = () => T0 + ri(0, 25) * 60000; // petites plages : des égalités arrivent
let idSeq = 0;
const newId = () => 'p' + (T0 + (idSeq++) * 7919).toString(36);

function counter() {
  const c = { xp: 0, days: {}, weeks: {} };
  for (const d of subset(DAYS, 0.4)) { const v = ri(1, 40); c.days[d] = v; c.weeks[weekOf(d)] = (c.weeks[weekOf(d)] || 0) + v; c.xp += v; }
  if (chance(0.2)) c.xp += ri(1, 30);
  return c;
}
const stale = c => { if (!c || chance(0.4)) return clone(c); const o = clone(c); for (const k in o.days) if (chance(0.5)) o.days[k] = ri(0, o.days[k]); o.xp = ri(0, o.xp); return o; };
const ahead = c => { const o = clone(c || { xp: 0, days: {}, weeks: {} }); const d = pick(DAYS), v = ri(1, 25); o.days[d] = (o.days[d] || 0) + v; o.weeks[weekOf(d)] = (o.weeks[weekOf(d)] || 0) + v; o.xp += v; return o; };
function sum(list) {
  const t = { xp: 0, days: {}, weeks: {} };
  for (const c of list) { t.xp += c.xp || 0; for (const k in c.days) t.days[k] = (t.days[k] || 0) + c.days[k]; for (const k in c.weeks) t.weeks[k] = (t.weeks[k] || 0) + c.weeks[k]; }
  return t;
}
/** Recharge naturelle (store.hearts) vue à l'instant t. */
function refill(h, hts, t) {
  if (h < 5) { const g = Math.floor((t - hts) / R30); return g > 0 ? [Math.min(5, h + g), hts + g * R30] : [h, hts]; }
  return [5, t];
}

function baseProfile(name) {
  return {
    id: newId(), name: name ?? pick(NAMES), avatar: pick(['🐱', '🦁', '🐼']), color: pick(['#e76f51', '#2a9d8f']),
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
function mutate(b) {
  const p = clone(b);
  if (chance(0.5)) for (const n of subset(NODES, 0.3)) { const d = p.done[n] || { n: 0, at: 0 }; p.done[n] = { n: d.n + ri(0, 2), at: Math.max(d.at, ts()) }; }
  if (chance(0.6)) for (const w of subset(WORDS, 0.3)) p.words[w] = { s: ri(0, 5), n: ri(1, 12), t: ts() };
  if (chance(0.4)) for (const k of subset(CHECKS, 0.3)) p.checks[k] = chance(0.6);
  if (chance(0.3)) for (const d of subset(DAYS, 0.2)) p.frozen[d] = true;
  if (chance(0.3)) { p.hearts = ri(0, 5); p.heartsTs = ts(); p.hmt = ts(); }
  if (chance(0.25)) { p.name = pick(NAMES); p.imt = ts(); }
  if (chance(0.25)) { p.freezeWeek = pick(['2026-11-30', '2026-12-07']); p.freezes = ri(0, 2); }
  if (chance(0.15)) p.created = pick(['2026-10-20', '2026-11-15', '2026-12-03']);
  if (chance(0.3)) for (const k of ['done', 'words', 'checks', 'frozen']) p[k] = shuffleKeys(p[k]);
  return p;
}
/** Les deux côtés partent du même dernier changement des cœurs ; la recharge a avancé chacun à son heure. */
function sameHmt(L, R) {
  R.hmt = L.hmt;
  if (chance(0.15)) { R.hearts = ri(0, 5); R.heartsTs = ts(); return; }          // couples sans lien (cas limite)
  const h0 = ri(0, 5), t0 = L.hmt;
  [L.hearts, L.heartsTs] = refill(h0, t0, t0 + ri(0, 200) * 60000);
  [R.hearts, R.heartsTs] = chance(0.2) ? [L.hearts, L.heartsTs] : refill(h0, t0, t0 + ri(0, 200) * 60000);
}
function wipe(p) { Object.assign(p, { xp: 0, days: {}, weeks: {}, hearts: 5, done: {}, words: {}, frozen: {}, checks: {}, rev: (p.rev || 0) + 1 }); return p; }
function asLocal(p, me, mine, devs) {
  const o = clone(p); o.mine = clone(mine); o.dev = clone(devs);
  Object.assign(o, sum([o.mine, ...Object.entries(o.dev).filter(([d]) => d !== me).map(([, c]) => c)]));
  return o;
}
function asRemote(p, devs) { const o = clone(p); o.dev = shuffleKeys(clone(devs)); Object.assign(o, sum(Object.values(o.dev))); return o; }

function scenario() {
  const me = pick(DEVICES), others = DEVICES.filter(d => d !== me);
  const local = [], remote = {}, ids = [];
  for (let k = ri(1, 3); k > 0; k--) {           // profils des deux côtés
    const b = baseProfile(); ids.push(b.id);
    const truth = Object.fromEntries([me, ...subset(others, 0.6)].map(d => [d, counter()]));
    const L = mutate(b), R = mutate(b);
    if (chance(0.5)) sameHmt(L, R);
    const lr = chance(0.1), rr = !lr && chance(0.1);
    if (lr) wipe(L); if (rr) wipe(R);
    const ld = {}, rd = {};
    for (const [d, c] of Object.entries(truth)) {
      if (d === me) continue;
      if (chance(0.8)) ld[d] = lr ? { xp: 0, days: {}, weeks: {} } : stale(c);
      if (chance(0.9)) rd[d] = rr ? { xp: 0, days: {}, weeks: {} } : (chance(0.3) ? ahead(c) : stale(c));
    }
    const mine = lr ? { xp: 0, days: {}, weeks: {} } : (chance(0.5) ? ahead(truth[me]) : clone(truth[me]));
    if (chance(0.7)) rd[me] = rr ? { xp: 0, days: {}, weeks: {} } : stale(truth[me]);
    if (chance(0.1)) R.rev = L.rev;
    local.push(asLocal(L, me, mine, ld));
    remote[b.id] = asRemote(R, rd);
  }
  for (let k = ri(0, 1); k > 0; k--) { const b = baseProfile(); ids.push(b.id); local.push(asLocal(b, me, counter(), {})); }
  for (let k = ri(0, 1); k > 0; k--) { const b = baseProfile(); ids.push(b.id); remote[b.id] = asRemote(b, Object.fromEntries(subset(others, 0.6).map(d => [d, counter()]))); }
  const firstSync = chance(0.3);
  if (firstSync) { const r = pick(Object.values(remote)); const b = baseProfile(r.name); ids.push(b.id); local.push(asLocal(b, me, counter(), {})); }
  const allIds = [...ids, 'pinconnu'];
  const localGone = Object.fromEntries(subset(allIds, 0.1).map(id => [id, ts()]));
  const remoteGone = Object.fromEntries(subset(allIds, 0.1).map(id => [id, ts()]));
  const txRemote = {};
  for (const [id, r] of Object.entries(remote)) if (chance(0.5)) {
    const t = mutate(r); t.dev = clone(r.dev);
    for (const d of subset(Object.keys(t.dev), 0.5)) t.dev[d] = ahead(t.dev[d]);
    if (chance(0.4)) { t.hmt = local.find(p => p.id === id)?.hmt ?? t.hmt; [t.hearts, t.heartsTs] = refill(ri(0, 5), t.hmt, t.hmt + ri(0, 200) * 60000); }
    Object.assign(t, sum(Object.values(t.dev)));
    txRemote[id] = t;
  }
  const currentId = chance(0.2) ? null : pick(local).id;
  return { me, firstSync, local, remote, localGone, remoteGone, txRemote, currentId };
}

function run(m, sc) {
  const store = { profiles: null, gone: clone(sc.localGone), currentId: sc.currentId, saveGone() {}, select(id) { this.currentId = id; } };
  const ls = { get: () => !sc.firstSync, set() {}, del() {} };
  const f = m(store, ls, sc.me, () => 'ar.syncedOnce:u1');
  store.profiles = clone(sc.local).map(f.normalizeProfile);
  const before = clone(store.profiles);
  const changed = f.applyRemote({ gone: clone(sc.remoteGone), profiles: clone(sc.remote) });
  const out = { profiles: clone(store.profiles), gone: clone(store.gone), currentId: store.currentId, changed, before };
  out.toRemote = store.profiles.map(p => f.toRemote(p));
  out.write = store.profiles.map(p => !sc.remote[p.id] || !(f.sameProfile || f.sameJson)(sc.remote[p.id], f.toRemote(p)));
  out.tx = {};
  for (const p of store.profiles) {
    const r = sc.txRemote[p.id]; if (!r) continue;
    const q = clone(p); f.mergeInto(q, clone(r));
    out.tx[p.id] = { profile: q, toRemote: f.toRemote(q), localBefore: clone(p), remote: r };
  }
  return out;
}

// ---------- 1. fusion : rien ne change hors du couple cœurs à hmt égal ----------
const noHearts = x => { const o = clone(x); delete o.hearts; delete o.heartsTs; return JSON.stringify(o); };
const couple = x => [x.hearts, x.heartsTs];
const ahead2 = (a, b) => (a.heartsTs || 0) > (b.heartsTs || 0) || ((a.heartsTs || 0) === (b.heartsTs || 0) && (a.hearts || 0) > (b.hearts || 0));
const problems = [];
const stats = { scenarios: COUNT, profils: 0, hmtEgal: 0, coupleChange: 0, transactions: 0, ecrituresAvant: 0, ecrituresApres: 0 };
/** Le couple après fusion : hmt le plus récent ; à hmt égal, le plus avancé des deux, entier. */
const expected = (local, remote) => ((remote.hmt || 0) > (local.hmt || 0) || ((remote.hmt || 0) === (local.hmt || 0) && ahead2(remote, local)) ? couple(remote) : couple(local));
function checkHearts(where, oldP, newP, local, remote) {
  if (JSON.stringify(couple(newP)) !== JSON.stringify(expected(local, remote))) problems.push(`${where} : couple cœurs inattendu`);
  if (JSON.stringify(couple(oldP)) === JSON.stringify(couple(newP))) return;
  stats.coupleChange++;
  if ((remote.hmt || 0) !== (local.hmt || 0)) problems.push(`${where} : cœurs changés alors que hmt diffère`);
}
for (let i = 0; i < COUNT; i++) {
  const sc = scenario();
  const o = run(OLD, sc), n = run(NEW, sc);
  const where = `scénario ${i}`;
  if (JSON.stringify([o.gone, o.currentId]) !== JSON.stringify([n.gone, n.currentId])) problems.push(`${where} : gone ou profil courant différent`);
  if (o.profiles.length !== n.profiles.length) { problems.push(`${where} : nombre de profils`); continue; }
  o.profiles.forEach((op, k) => {
    const np = n.profiles[k]; stats.profils++;
    if (noHearts(op) !== noHearts(np)) problems.push(`${where} / ${op.id} : un champ autre que les cœurs a changé`);
    if (noHearts(o.toRemote[k]) !== noHearts(n.toRemote[k])) problems.push(`${where} / ${op.id} : toRemote différent hors cœurs`);
    const local = o.before.find(x => x.id === op.id), remote = sc.remote[op.id];
    if (local && remote && (local.hmt || 0) === (remote.hmt || 0) && (local.rev || 0) === (remote.rev || 0)) stats.hmtEgal++;
    if (local && remote && (local.rev || 0) === (remote.rev || 0) && !sc.firstSync) checkHearts(where + ' / ' + op.id, op, np, local, remote);
    else if (JSON.stringify(couple(op)) !== JSON.stringify(couple(np)) && !sc.firstSync) problems.push(`${where} / ${op.id} : cœurs changés hors fusion`);
    stats.ecrituresAvant += o.write[k]; stats.ecrituresApres += n.write[k];
    if (n.write[k] && !o.write[k]) problems.push(`${where} / ${op.id} : le nouveau code écrit là où l'ancien n'écrivait pas`);
  });
  if (o.changed !== n.changed && JSON.stringify(o.profiles.map(noHearts)) !== JSON.stringify(n.profiles.map(noHearts))) problems.push(`${where} : « changé » différent hors cœurs`);
  for (const id of Object.keys(o.tx)) {
    stats.transactions++;
    const a = o.tx[id], b = n.tx[id];
    if (noHearts(a.profile) !== noHearts(b.profile) || noHearts(a.toRemote) !== noHearts(b.toRemote)) problems.push(`${where} / tx ${id} : transaction différente hors cœurs`);
    // Le local de départ peut déjà différer par les cœurs (fusion précédente) : on vérifie la règle seule.
    if ((b.localBefore.rev || 0) === (b.remote.rev || 0)) {
      if (JSON.stringify(couple(b.profile)) !== JSON.stringify(expected(b.localBefore, b.remote))) problems.push(`${where} / tx ${id} : couple cœurs inattendu`);
      if (JSON.stringify(couple(a.localBefore)) === JSON.stringify(couple(b.localBefore)) && (a.remote.hmt || 0) !== (a.localBefore.hmt || 0)
        && JSON.stringify(couple(a.profile)) !== JSON.stringify(couple(b.profile))) problems.push(`${where} / tx ${id} : cœurs changés alors que hmt diffère`);
    }
  }
}

// ---------- 2. décision d'écrire ----------
// Un profil synchronisé, puis une copie qui n'en diffère que par ce qui n'apprend rien aux autres : pas d'écriture.
// Puis une vraie différence de progression : écriture.
const same = NEW({}, { get() {} }, 'dpwa0001', () => '').sameProfile;
const decision = { sansInfo: 0, avecInfo: 0 };
if (!same) problems.push('sameProfile absent du nouveau code');
else for (let i = 0; i < COUNT; i++) {
  const b = asRemote(baseProfile(), Object.fromEntries(subset(DEVICES, 0.7).map(d => [d, counter()])));
  b.checks = Object.fromEntries(Object.entries(b.checks).filter(([, v]) => v));
  const h0 = ri(0, 4);
  [b.hearts, b.heartsTs] = refill(h0, b.hmt, b.hmt + ri(0, 90) * 60000);
  const c = clone(b);
  if (chance(0.7)) for (const k of ['dev', 'done', 'words', 'checks', 'frozen', 'days', 'weeks']) c[k] = shuffleKeys(c[k]);
  if (chance(0.5)) for (const k of subset(CHECKS, 0.4)) if (!c.checks[k]) c.checks[k] = false;
  if (chance(0.6)) [c.hearts, c.heartsTs] = refill(c.hearts, c.heartsTs, c.heartsTs + Math.floor(rnd() * (NOW - c.heartsTs)));   // recharge vue plus tard
  if (!same(b, c) || !same(c, b)) problems.push(`décision ${i} : écriture pour une différence sans information`);
  else decision.sansInfo++;
  const d = clone(c);
  const change = pick([
    () => { const k = pick(Object.keys(d.dev).concat('dnew')); d.dev[k] = ahead(d.dev[k]); },
    () => { d.xp += 1; },
    () => { const n = pick(NODES); d.done[n] = { n: (d.done[n]?.n || 0) + 1, at: NOW }; },
    () => { const w = pick(WORDS); d.words[w] = { s: 1, n: 1, t: NOW }; },
    () => { const k = pick(CHECKS.filter(x => !d.checks[x]).concat('u999')); d.checks[k] = true; },
    () => { d.frozen['2026-12-03'] = true; },
    () => { d.hmt = NOW; d.hearts = Math.max(0, d.hearts - 1); },
    () => { d.name += '!'; d.imt = NOW; },
    () => { d.rev = (d.rev || 0) + 1; },
    () => { d.freezes = (d.freezes || 0) + 1; },
    () => { d.created = '2026-01-01'; },
  ]);
  change();
  if (same(b, d)) problems.push(`décision ${i} : pas d'écriture alors que la progression diffère`);
  else decision.avecInfo++;
}

console.log('Fusion :', JSON.stringify(stats));
console.log('Décision d\'écrire :', JSON.stringify(decision));
console.log(problems.length ? `ÉCHEC (${problems.length}) :\n - ` + problems.slice(0, 30).join('\n - ') : 'OK : hors du couple cœurs à hmt égal, la fusion donne exactement le même résultat qu\'avant.');
process.exit(problems.length ? 1 : 0);
