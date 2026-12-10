// Deux ou trois PWA ouvertes en même temps sur le même compte et le même profil ne doivent pas se renvoyer
// le document du profil sans fin. Rejoue chaque scénario avec le code de production (avant correctif) et avec
// le code du dépôt, et compte les écritures dans le faux Firestore.
//
//   node tools/tests/boucle-sync.test.mjs [commit de référence, défaut 62d762f]
import { fakeFirestore, pwaSources, openTab, settle, clock, stopAll } from './pwa-sim.mjs';

const OLD_REF = process.argv[2] || '62d762f';
const OLD = pwaSources(OLD_REF), NEW = pwaSources();
const sleep = ms => new Promise(r => setTimeout(r, ms));
const MIN = 60e3;
/** Comme un rendu de l'écran (app.js render) : cœurs et série recalculés. */
const render = pwa => { const p = pwa.store.me; if (p) { pwa.store.hearts(p); pwa.store.streak(p); } };

// Ce qui se passe sur les appareils une fois tous ouverts sur le profil (le premier est celui qui l'a créé).
const SCENARIOS = {
  'XP, étapes et mots des deux côtés': async ([a, b, c]) => {
    b.store.addXp(7, b.store.me); b.store.complete('u1-learn2', b.store.me); b.store.mark('u1w2', true, b.store.me);
    a.store.addXp(4, a.store.me); a.store.mark('u1w3', false, a.store.me); a.store.complete('u1-quiz', a.store.me);
    c?.store.addXp(2, c.store.me);
  },
  'cœurs pleins, écrans redessinés à des moments différents': async pwas => {
    for (const p of pwas) { render(p); await sleep(3); }
    pwas[pwas.length - 1].store.addXp(1, pwas[pwas.length - 1].store.me);
  },
  'cœur perdu puis recharge vue d\'un seul côté': async (pwas, settleAll) => {
    pwas[1].store.loseHeart(pwas[1].store.me);
    await settleAll();
    // 31 minutes plus tard, seul le premier redessine son écran : il voit le cœur revenu, pas les autres.
    clock.offset += 31 * MIN;
    render(pwas[0]);
    pwas[0].store.addXp(1, pwas[0].store.me);
  },
  'case cochée puis décochée avant l\'envoi': async ([a]) => {
    a.store.me.checks.u10 = false; a.store.persist();
  },
};

/** Ouvre les PWA (versions `codes`), joue le scénario, puis observe : rendus et synchros en plus. */
async function play(codes, scenario) {
  const fire = fakeFirestore(), pwas = [];
  clock.offset = 0;
  const settleAll = () => settle(fire, pwas);
  const first = await openTab(fire, 'A', codes[0], pwas);
  const adam = first.store.addProfile('Adam', '🐱', '#e76f51');
  first.store.select(adam.id); first.store.addXp(12, adam); first.store.complete('u1-learn1', adam); first.store.mark('u1w1', true, adam);
  const out = { open: 0, scenario: 0, after: 0, loop: false };
  const add = (k, r) => { out[k] += r.writes; out.loop ||= r.loop; return r; };
  add('open', await settleAll());
  for (const [i, code] of codes.slice(1).entries()) {
    const p = await openTab(fire, 'ABC'[i + 1], code, pwas);
    add('open', await settleAll());
    p.store.select(adam.id);
  }
  await SCENARIOS[scenario](pwas, async () => add('scenario', await settleAll()));
  add('scenario', await settleAll());
  // Après la convergence : chaque appareil redessine son écran et se resynchronise (ouverture de l'onglet...).
  for (let round = 0; round < 3; round++) for (const p of pwas) {
    render(p); await sleep(2);
    p.mod.syncNow();
    add('after', await settleAll());
  }
  // Rien n'est perdu : tous les appareils ont la même progression.
  const views = pwas.map(p => { const q = p.store.profiles.find(x => x.id === adam.id); return q && { xp: q.xp, done: Object.keys(q.done).sort(), words: Object.keys(q.words).sort() }; });
  out.same = views.every(v => JSON.stringify(v) === JSON.stringify(views[0]));
  stopAll(pwas);
  return out;
}

const MIXES = {
  '2 PWA (avant)': [OLD, OLD], '2 PWA (après)': [NEW, NEW],
  '3 PWA (avant)': [OLD, OLD, OLD], '3 PWA (après)': [NEW, NEW, NEW],
  'ancienne + nouvelle': [OLD, NEW], 'nouvelle + ancienne': [NEW, OLD],
};
const failures = [];
console.log(`Écritures dans le compte (référence avant correctif : ${OLD_REF}). « boucle » = arrêté à 40 écritures.`);
console.log('scénario'.padEnd(58), 'PWA'.padEnd(20), 'ouverture  scénario  après convergence');
for (const sc of Object.keys(SCENARIOS)) for (const [mix, codes] of Object.entries(MIXES)) {
  const r = await play(codes, sc);
  const cell = n => String(n).padEnd(10);
  console.log(sc.padEnd(58), mix.padEnd(20), cell(r.open), cell(r.scenario), r.loop ? 'BOUCLE' : r.after, r.same ? '' : ' PROGRESSION DIFFÉRENTE');
  if (mix.includes('avant')) continue;
  if (r.loop) failures.push(`${sc} / ${mix} : boucle`);
  if (!r.same) failures.push(`${sc} / ${mix} : appareils pas d'accord`);
  if (mix.includes('après') && r.after) failures.push(`${sc} / ${mix} : ${r.after} écritures après la convergence`);
}
console.log(failures.length ? '\nÉCHEC :\n - ' + failures.join('\n - ') : '\nOK : plus de boucle ; plus aucune écriture après la convergence entre nouvelles PWA ; ancienne et nouvelle convergent.');
process.exit(failures.length ? 1 : 0);
