// La boucle de boucle-sync.test.mjs, cette fois avec le vrai SDK Firebase 12.19 (celui de la PWA en ligne) sur
// l'émulateur Firebase du projet demo-arabe-maison : jamais le vrai projet arabe-maison. Chaque PWA a sa propre
// application Firebase, connectée au même compte Google (jeton factice accepté par l'émulateur Auth). Les écoutes
// en direct, les transactions et leurs instantanés sont ceux de Firestore.
//
// Prérequis : Node, un JDK 21 et firebase-tools hors du dépôt (npm i --prefix C:/Dev/firebase-tools firebase-tools,
// qui apporte aussi le paquet npm firebase). Le script lance l'émulateur et l'arrête à la fin.
//   node tools/tests/boucle-emulateur.mjs [commit de référence, défaut 62d762f]
// Variables : FIREBASE_TOOLS (défaut C:/Dev/firebase-tools), JAVA21_HOME (défaut C:/Dev/jdk21-extract/jdk-21*),
// EMULATEUR_LANCE=1 si l'émulateur tourne déjà (Auth 9099, Firestore 8080).
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawn, execSync } from 'node:child_process';
import { createRequire } from 'node:module';
import { pwaSources, openTab, settle, stopAll, repoRoot } from './pwa-sim.mjs';

const OLD_REF = process.argv[2] || '62d762f';
const TOOLS = process.env.FIREBASE_TOOLS || 'C:/Dev/firebase-tools';
const PROJECT = 'demo-arabe-maison';
const req = createRequire(path.join(TOOLS, 'package.json'));
const sleep = ms => new Promise(r => setTimeout(r, ms));

/* ---------------- émulateur ---------------- */
let emu = null;
async function startEmulator() {
  if (process.env.EMULATEUR_LANCE) return;
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'emu-'));
  fs.copyFileSync(path.join(repoRoot, 'firestore.rules'), path.join(dir, 'firestore.rules'));
  fs.writeFileSync(path.join(dir, 'firebase.json'), JSON.stringify({
    firestore: { rules: 'firestore.rules' },
    emulators: { auth: { host: '127.0.0.1', port: 9099 }, firestore: { host: '127.0.0.1', port: 8080 }, ui: { enabled: false }, singleProjectMode: true },
  }));
  const jdk = process.env.JAVA21_HOME || (() => { const b = 'C:/Dev/jdk21-extract'; const d = fs.existsSync(b) && fs.readdirSync(b).find(x => x.startsWith('jdk-21')); return d ? path.join(b, d) : ''; })();
  const env = { ...process.env, ...(jdk ? { JAVA_HOME: jdk, PATH: path.join(jdk, 'bin') + path.delimiter + process.env.PATH } : {}) };
  const bin = path.join(TOOLS, 'node_modules', '.bin', process.platform === 'win32' ? 'firebase.cmd' : 'firebase');
  emu = spawn(`"${bin}" emulators:start --only auth,firestore --project ${PROJECT}`, { cwd: dir, env, shell: true });
  let log = '';
  emu.stdout.on('data', d => { log += d; }); emu.stderr.on('data', d => { log += d; });
  for (let i = 0; i < 120 && !log.includes('All emulators ready'); i++) {
    if (emu.exitCode !== null) break;
    await sleep(1000);
  }
  if (!log.includes('All emulators ready')) { console.error(log); stopEmulator(); throw new Error('émulateur Firebase pas prêt'); }
}
function stopEmulator() {
  if (!emu) return;
  try { process.platform === 'win32' ? execSync(`taskkill /PID ${emu.pid} /T /F`, { stdio: 'ignore' }) : process.kill(-emu.pid); } catch {}
  emu = null;
}

/* ---------------- vrai SDK, écritures comptées ---------------- */
const { initializeApp } = req('firebase/app');
const A = req('firebase/auth');
const F = req('firebase/firestore');
let appSeq = 0;
/** Un « fire » pour pwa-sim : chaque client est une application Firebase connectée à l'émulateur. */
function emulatorAccount(sub) {
  const log = { writes: [], activity: 0, apps: [] };
  log.client = async name => {
    const app = initializeApp({ apiKey: 'demo-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, `pwa${++appSeq}`);
    if (!app.options.projectId.startsWith('demo-')) throw new Error('projet non demo');
    const auth = A.getAuth(app);
    A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
    const db = F.getFirestore(app);
    F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
    await A.signInWithCredential(auth, A.GoogleAuthProvider.credential(JSON.stringify({ sub, email: sub + '@example.com', email_verified: true })));
    log.apps.push({ auth });
    const bump = x => { log.activity++; return x; };
    const fb = {
      ...A, ...F,
      getRedirectResult: async () => null,
      getDoc: r => F.getDoc(r).then(bump), getDocs: r => F.getDocs(r).then(bump),
      setDoc: (...a) => F.setDoc(...a).then(x => { log.writes.push({ client: name, path: a[0].path, kind: 'set' }); return bump(x); }),
      deleteDoc: r => F.deleteDoc(r).then(x => { log.writes.push({ client: name, path: r.path, kind: 'delete' }); return bump(x); }),
      async runTransaction(d, fn) {
        let sets = [];
        const out = await F.runTransaction(d, tx => {
          sets = [];
          const t = { get: r => tx.get(r).then(bump), set: (r, v, o) => { sets.push(r.path); tx.set(r, v, o); return t; } };
          return fn(t);
        });
        for (const p of sets) log.writes.push({ client: name, path: p, kind: 'tx' });
        return bump(out);
      },
      onSnapshot: (r, cb, err) => F.onSnapshot(r, s => { log.activity++; cb(s); }, err),
    };
    return { fb, auth, db };
  };
  return log;
}

/* ---------------- scénarios ---------------- */
const OLD = pwaSources(OLD_REF), NEW = pwaSources();
const MIXES = { '2 PWA (avant)': [OLD, OLD], '2 PWA (après)': [NEW, NEW], '3 PWA (après)': [NEW, NEW, NEW], 'ancienne + nouvelle': [OLD, NEW] };
const OPTS = { scale: 0.1 };                       // 800 ms -> 80 ms, 3 s -> 300 ms
const WAIT = { quiet: 1500, maxMs: 30000, maxWrites: 30 };
const render = pwa => { const p = pwa.store.me; if (p) { pwa.store.hearts(p); pwa.store.streak(p); } };

async function play(codes, label) {
  const fire = emulatorAccount(`boucle-${Date.now()}-${appSeq}`), pwas = [];
  const out = { open: 0, scenario: 0, after: 0, loop: false };
  const add = (k, r) => { out[k] += r.writes; out.loop ||= r.loop; };
  const first = await openTab(fire, 'A', codes[0], pwas, OPTS);
  const adam = first.store.addProfile('Adam', '🐱', '#e76f51');
  first.store.select(adam.id); first.store.addXp(12, adam); first.store.mark('u1w1', true, adam);
  add('open', await settle(fire, pwas, WAIT));
  for (const [i, code] of codes.slice(1).entries()) {
    const p = await openTab(fire, 'ABC'[i + 1], code, pwas, OPTS);
    add('open', await settle(fire, pwas, WAIT));
    p.store.select(adam.id);
  }
  // XP des deux côtés, écrans redessinés à des moments différents (cœurs pleins).
  for (const p of pwas) { render(p); await sleep(5); }
  pwas[1].store.addXp(7, pwas[1].store.me); pwas[0].store.complete('u1-learn2', pwas[0].store.me);
  add('scenario', await settle(fire, pwas, WAIT));
  for (let round = 0; round < 2; round++) for (const p of pwas) { render(p); await sleep(5); p.mod.syncNow(); add('after', await settle(fire, pwas, WAIT)); }
  const xp = pwas.map(p => p.store.profiles.find(x => x.id === adam.id)?.xp);
  stopAll(pwas);
  for (const a of fire.apps) await A.signOut(a.auth).catch(() => {});
  console.log(label.padEnd(22), String(out.open).padEnd(11), String(out.scenario).padEnd(10), out.loop ? 'BOUCLE' : out.after, ' XP', xp.join('/'));
  return { ...out, same: xp.every(x => x === xp[0]) };
}

const failures = [];
try {
  await startEmulator();
  console.log(`Émulateur ${PROJECT} : écritures dans le compte (avant = ${OLD_REF}). « boucle » = arrêté à ${WAIT.maxWrites} écritures.`);
  console.log('PWA'.padEnd(22), 'ouverture  scénario  après convergence');
  for (const [label, codes] of Object.entries(MIXES)) {
    const r = await play(codes, label);
    if (label.includes('avant')) continue;
    if (r.loop) failures.push(`${label} : boucle`);
    if (!r.same) failures.push(`${label} : appareils pas d'accord`);
    if (label.includes('après') && r.after) failures.push(`${label} : ${r.after} écritures après la convergence`);
  }
} finally {
  stopEmulator();
}
console.log(failures.length ? 'ÉCHEC :\n - ' + failures.join('\n - ') : 'OK sur l\'émulateur : plus de boucle, plus aucune écriture après la convergence.');
process.exit(failures.length ? 1 : 0);
