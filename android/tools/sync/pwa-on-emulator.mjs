// La VRAIE PWA (js/store.js + js/cloud.js, syncNow tel quel) sur l'émulateur Firebase, avec le SDK npm
// firebase 12.19 (même version que la PWA en ligne). Sert à croiser la PWA et l'appli native sur un même
// compte : la PWA crée le compte (phase seed), l'appli native s'y synchronise (PwaAccountEmulatorTest),
// puis la PWA se resynchronise et on vérifie qu'aucun compteur n'a baissé (phase verify).
//
//   node tools/sync/pwa-on-emulator.mjs seed   <sub> <fichier d'état>
//   node tools/sync/pwa-on-emulator.mjs verify <sub> <fichier d'état>
//
// Projet demo-arabe-maison uniquement (émulateur 127.0.0.1:8080 et :9099) : rien ne part vers arabe-maison.
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath, pathToFileURL } from 'node:url';

const [phase, sub, stateFile] = process.argv.slice(2);
if (!['seed', 'verify'].includes(phase) || !sub || !stateFile) { console.error('usage : seed|verify <sub> <fichier>'); process.exit(2); }
const here = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(here, '..', '..', '..');
const req = createRequire(path.join(process.env.FIREBASE_SDK_PREFIX || 'C:/Dev/firebase-tools', 'package.json'));
const state = fs.existsSync(stateFile) ? JSON.parse(fs.readFileSync(stateFile, 'utf8')) : { ls: {}, seed: null };

// localStorage et navigator.onLine, comme dans un navigateur (l'état de la PWA passe d'une phase à l'autre).
const mem = new Map(Object.entries(state.ls));
Object.defineProperty(globalThis, 'localStorage', {
  configurable: true, writable: true,
  value: { getItem: k => (mem.has(k) ? mem.get(k) : null), setItem: (k, v) => mem.set(k, String(v)), removeItem: k => mem.delete(k) },
});
if (!globalThis.navigator) globalThis.navigator = {};
Object.defineProperty(globalThis.navigator, 'onLine', { configurable: true, value: true });

const { initializeApp } = req('firebase/app');
const A = req('firebase/auth');
const F = req('firebase/firestore');
const app = initializeApp({ apiKey: 'demo-key', projectId: 'demo-arabe-maison', authDomain: 'demo-arabe-maison.firebaseapp.com' });
if (!app.options.projectId.startsWith('demo-')) throw new Error('projet non demo');
const auth = A.getAuth(app);
A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
const db = F.getFirestore(app);
F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
const cred = A.GoogleAuthProvider.credential(JSON.stringify({ sub, email: sub + '@example.com', email_verified: true }));
const u = (await A.signInWithCredential(auth, cred)).user;

const { store } = await import(pathToFileURL(path.join(repoRoot, 'js', 'store.js')).href);
const cloud = await import(pathToFileURL(path.join(repoRoot, 'js', 'cloud.js')).href);
cloud._useFirebase({ fb: { ...A, ...F }, auth, db });
cloud.cloud.user = { uid: u.uid, email: u.email || '', name: '' };

async function account() {
  const snap = await F.getDocs(F.collection(db, 'familles', u.uid, 'profils'));
  const out = {};
  snap.forEach(d => { out[d.id] = { ...JSON.parse(d.data().p), _at: d.data().at, _by: d.data().by }; });
  return out;
}
async function sync() {
  await cloud.syncNow();
  if (cloud.cloud.status !== 'ok') throw new Error('synchro PWA : ' + cloud.cloud.status + ' ' + cloud.cloud.error);
}
const save = () => { state.ls = Object.fromEntries(mem); fs.writeFileSync(stateFile, JSON.stringify(state, null, 1)); };
const problems = [];
const check = (ok, msg) => { if (!ok) problems.push(msg); };

if (phase === 'seed') {
  const adam = store.addProfile('Adam', '🐱', '#e76f51');
  store.addXp(12, adam); store.mark('u1w1', true, adam); store.complete('u1-learn1', adam);
  const yas = store.addProfile('Yasmine', '🦊', '#2a9d8f');
  store.addXp(7, yas);
  store.pinHash = 'hash-pwa';
  await sync();
  const acc = await account();
  state.seed = { uid: u.uid, adam: adam.id, yas: yas.id, dev: Object.fromEntries(Object.entries(acc).map(([id, p]) => [id, p.dev])) };
  console.log(`PWA seed : compte ${u.uid}, Adam ${adam.id} 12 XP, Yasmine ${yas.id} 7 XP`);
} else {
  const seed = state.seed;
  await sync();
  const me = id => store.profiles.find(p => p.id === id);
  const adam = me(seed.adam), yas = me(seed.yas), zayd = store.profiles.find(p => p.name === 'Zayd');
  check(adam?.xp === 17, `Adam sur la PWA : ${adam?.xp} XP au lieu de 17`);
  check(yas?.xp === 7, `Yasmine sur la PWA : ${yas?.xp} XP au lieu de 7`);
  check(zayd?.xp === 3, `Zayd (créé par l'appli native) : ${zayd?.xp} XP au lieu de 3`);
  check(!!adam?.words?.u1w1 && !!adam?.words?.u2w1, 'mots de la PWA et de l\'appli native réunis');
  check(!!adam?.done?.['u1-learn1'], 'étape terminée gardée');
  check(store.pinHash === 'hash-pwa', 'code parent gardé');
  // Aucun compteur du compte n'a baissé depuis la phase seed.
  const acc = await account();
  for (const [id, dev] of Object.entries(seed.dev)) for (const [d, c] of Object.entries(dev)) {
    const now = acc[id]?.dev?.[d];
    check(now && now.xp >= c.xp, `compteur ${d} de ${id} : ${now?.xp} < ${c.xp}`);
    for (const [k, v] of Object.entries(c.days || {})) check((now?.days?.[k] || 0) >= v, `jour ${k} de ${d}/${id} a baissé`);
  }
  // Plus de réécriture : deux synchros de plus ne touchent à rien.
  const before = JSON.stringify(Object.values(acc).map(p => [p.id, p._at]));
  await sync(); await sync();
  const after = JSON.stringify(Object.values(await account()).map(p => [p.id, p._at]));
  check(before === after, 'la PWA réécrit encore le compte après la convergence');
  console.log(problems.length ? 'ÉCHEC :\n - ' + problems.join('\n - ') : `PWA verify : OK (Adam 17, Yasmine 7, Zayd 3, aucun compteur n'a baissé, plus de réécriture)`);
}
save();
await A.signOut(auth);
process.exit(problems.length ? 1 : 0);
