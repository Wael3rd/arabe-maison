// Simulateur de plusieurs PWA ouvertes sur un même compte, sans réseau ni vrai Firebase.
//
// Chaque PWA est une instance à part du VRAI code (js/store.js, js/cloud.js, js/util.js lus tels quels,
// depuis le dossier du dépôt ou depuis un commit git) : seul un préambule d'une ligne leur donne leur propre
// localStorage, leurs minuteries et des faux document/window/navigator. La synchro tourne comme dans le
// navigateur : initCloud, connexion, écoute en direct (onSnapshot), envois groupés, transactions.
// Le compte vit dans un faux Firestore en mémoire qui compte les écritures.
// Les minuteries de cloud.js (800 ms, 3 s) sont raccourcies : seul l'ordre des évènements compte.
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath, pathToFileURL } from 'node:url';

export const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const clone = o => (o === undefined ? undefined : JSON.parse(JSON.stringify(o)));
const tick = () => new Promise(r => setImmediate(r));

/* ---------------- faux Firestore ---------------- */
export function fakeFirestore() {
  const docs = new Map();          // chemin -> { data, v }
  const listeners = new Set();     // { client, path, kind, cb }
  const fs_ = { docs, writes: [], activity: 0 };
  let ver = 0;
  const children = col => [...docs.keys()].filter(k => k.startsWith(col + '/') && !k.slice(col.length + 1).includes('/'));
  function notify(paths, writer, pending) {
    for (const l of [...listeners]) {
      const hit = paths.some(p => (l.kind === 'doc' ? p === l.path : p.startsWith(l.path + '/') && !p.slice(l.path.length + 1).includes('/')));
      if (hit) setImmediate(() => listeners.has(l) && l.cb({ metadata: { hasPendingWrites: pending && l.client === writer } }));
    }
  }
  function write(client, p, data, kind) {
    if (data === null) docs.delete(p); else docs.set(p, { data, v: ++ver });
    fs_.writes.push({ client, path: p, kind, data: clone(data) });
    fs_.activity++;
  }
  /** API firebase utilisée par cloud.js, pour un client (un appareil). */
  fs_.client = name => {
    const snap = (p, e) => ({ id: p.split('/').pop(), exists: () => !!e, data: () => clone(e?.data) });
    return {
      doc: (_db, ...s) => ({ kind: 'doc', path: s.join('/'), id: s[s.length - 1] }),
      collection: (_db, ...s) => ({ kind: 'col', path: s.join('/') }),
      async getDoc(ref) { await tick(); fs_.activity++; return snap(ref.path, docs.get(ref.path)); },
      async getDocs(col) {
        await tick(); fs_.activity++;
        const list = children(col.path).map(p => ({ id: p.split('/').pop(), data: () => clone(docs.get(p).data) }));
        return { forEach: f => list.forEach(f), size: list.length };
      },
      async setDoc(ref, data, opt) {
        await tick();
        write(name, ref.path, opt?.merge ? { ...(docs.get(ref.path)?.data || {}), ...clone(data) } : clone(data), 'set');
        notify([ref.path], name, true);       // écriture locale : l'appareil lui-même la voit « en attente »
      },
      async deleteDoc(ref) { await tick(); write(name, ref.path, null, 'delete'); notify([ref.path], name, true); },
      async runTransaction(_db, fn) {
        for (let attempt = 0; attempt < 5; attempt++) {
          const reads = new Map(), sets = [];
          const tx = {
            async get(ref) { await tick(); fs_.activity++; const e = docs.get(ref.path); reads.set(ref.path, e?.v ?? 0); return snap(ref.path, e); },
            set(ref, data) { sets.push([ref.path, clone(data)]); return tx; },
          };
          const out = await fn(tx);
          await tick();
          if ([...reads].some(([p, v]) => (docs.get(p)?.v ?? 0) !== v)) continue;   // conflit : on recommence
          for (const [p, d] of sets) write(name, p, d, 'tx');
          // Une transaction passe par le serveur : tous les appareils (lui compris) reçoivent un instantané confirmé.
          if (sets.length) notify(sets.map(s => s[0]), name, false);
          return out;
        }
        throw Object.assign(new Error('transaction abandonnée'), { code: 'aborted' });
      },
      onSnapshot(ref, cb) {
        const l = { client: name, path: ref.path, kind: ref.kind, cb };
        listeners.add(l);
        setImmediate(() => listeners.has(l) && cb({ metadata: { hasPendingWrites: false } }));
        return () => listeners.delete(l);
      },
      onAuthStateChanged(_auth, cb) { setImmediate(() => cb(fs_.users[name])); return () => {}; },
      getRedirectResult: async () => null,
    };
  };
  fs_.users = {};
  return fs_;
}

/* ---------------- code de la PWA ---------------- */
const FILES = ['store.js', 'cloud.js', 'util.js'];
/** Texte des fichiers js/ : du dossier du dépôt (ref absent) ou d'un commit git. */
export function pwaSources(ref) {
  const out = {};
  for (const f of FILES) {
    out[f] = ref
      ? execFileSync('git', ['-C', repoRoot, 'show', `${ref}:js/${f}`], { encoding: 'utf8' })
      : fs.readFileSync(path.join(repoRoot, 'js', f), 'utf8');
  }
  return out;
}

/** Horloge commune des PWA simulées : avancer `clock.offset` fait passer le temps pour toutes (recharge des cœurs). */
export const clock = { offset: 0 };
const RealDate = Date;
globalThis.__pwaDate = class extends RealDate {
  constructor(...a) { if (a.length) super(...a); else super(RealDate.now() + clock.offset); }
  static now() { return RealDate.now() + clock.offset; }
};

let seq = 0;
const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'pwa-sim-'));
const SCALE = 0.02; // 800 ms -> 16 ms, 3 s -> 60 ms

/**
 * Lance une PWA : nouvelle instance du code `sources` avec son propre stockage local.
 * `ls` : contenu initial du localStorage (clé -> texte). Renvoie { store, cloud, mod (cloud.js), ls, env, deviceId }.
 */
export async function startPwa(fire, name, sources, { ls = {}, uid = 'famille1', scale = SCALE } = {}) {
  const id = 'i' + (++seq);
  const dir = path.join(tmpRoot, id, 'js');
  fs.mkdirSync(dir, { recursive: true });
  const mem = new Map(Object.entries(ls));
  const pending = new Set();
  const env = {
    localStorage: { getItem: k => (mem.has(k) ? mem.get(k) : null), setItem: (k, v) => mem.set(k, String(v)), removeItem: k => mem.delete(k) },
    setTimeout: (f, ms = 0, ...a) => { const t = setTimeout(() => { pending.delete(t); f(...a); }, Math.max(1, ms * scale)); pending.add(t); return t; },
    clearTimeout: t => { pending.delete(t); clearTimeout(t); },
    setInterval: () => 0, clearInterval: () => {},   // relance toutes les 5 min : hors du test
    navigator: { onLine: true },
    document: { visibilityState: 'visible', addEventListener() {}, querySelector: () => null, querySelectorAll: () => [], getElementById: () => null },
    window: { addEventListener() {} },
    pending,
  };
  (globalThis.__pwaEnv ||= {})[id] = env;
  const prelude = `const { localStorage, setTimeout, clearTimeout, setInterval, clearInterval, navigator, document, window } = globalThis.__pwaEnv[${JSON.stringify(id)}]; const Date = globalThis.__pwaDate;\n`;
  for (const [f, src] of Object.entries(sources)) fs.writeFileSync(path.join(dir, f), prelude + src);
  // Jamais la configuration du vrai projet : un projet demo- qui ne sert pas (le faux Firestore est injecté).
  fs.writeFileSync(path.join(dir, 'firebase-config.js'), "export const firebaseConfig = { apiKey: 'demo', projectId: 'demo-arabe-maison' };\n");
  const st = await import(pathToFileURL(path.join(dir, 'store.js')).href);
  const cl = await import(pathToFileURL(path.join(dir, 'cloud.js')).href);
  // Faux Firestore : client(name) donne l'API firebase ; émulateur : { fb, auth, db } du vrai SDK.
  if (fire.users) fire.users[name] = { uid, email: uid + '@example.com', displayName: '' };
  const c = await fire.client(name, uid);
  cl._useFirebase(c.fb ? c : { fb: c, auth: {}, db: {} });
  // Comme app.js : après une synchro qui change quelque chose, l'écran est redessiné (cœurs, série).
  cl.cloud.onRemote = () => { const p = st.store.me; if (p) { st.store.hearts(p); st.store.streak(p); } };
  const pwa = { name, store: st.store, cloud: cl.cloud, mod: cl, ls: mem, env, deviceId: cl.deviceId };
  pwa.start = () => cl.initCloud();
  return pwa;
}

/** Attend que plus rien ne bouge (aucune minuterie, aucune synchro, aucun accès au compte). */
export async function settle(fire, pwas, { maxWrites = 40, maxMs = 8000, quiet = 40 } = {}) {
  const t0 = Date.now(), w0 = fire.writes.length;
  const res = loop => ({ writes: fire.writes.length - w0, loop });
  let calm = 0, last = -1;
  while (Date.now() - t0 < maxMs) {
    await new Promise(r => setTimeout(r, 5));
    const busy = pwas.some(p => p.env.pending.size || p.cloud.status === 'syncing');
    if (!busy && fire.activity === last) { if (++calm >= quiet / 5) return res(false); }
    else calm = 0;
    last = fire.activity;
    if (fire.writes.length - w0 >= maxWrites) return res(true);
  }
  return res(true);
}

/** Démarre une PWA (connexion au compte, écoute en direct, première synchro) et l'ajoute à `pwas`. */
export async function openTab(fire, name, sources, pwas, opts = {}) {
  const p = await startPwa(fire, name, sources, opts);
  p.start();
  pwas.push(p);
  return p;
}

/** Arrête les PWA (une boucle en cours continuerait sinon en arrière-plan) : plus de compte, plus de minuterie. */
export function stopAll(pwas) {
  for (const p of pwas) { p.cloud.user = null; for (const t of p.env.pending) clearTimeout(t); p.env.pending.clear(); }
}
