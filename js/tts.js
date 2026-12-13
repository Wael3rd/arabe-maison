// Synthèse vocale (Web Speech API) et reconnaissance vocale optionnelle.
import { store } from './store.js';
import { normAr, toast } from './util.js';

/* ---------- karaoké : surligne chaque mot pendant la lecture ---------- */
const HIDE_IN = '.choice, .tile, .bank, .answer-line, .spelled, .blankline, input, textarea';
function findTarget(text) {
  const t = text.trim();
  const list = [...document.querySelectorAll('.ar')].filter(e =>
    !e.closest(HIDE_IN) && e.offsetParent !== null && (e.dataset.karaText ?? e.textContent).trim() === t);
  return list[list.length - 1] || null;
}

const kara = {
  el: null, spans: [], timers: [], idx: 0, t0: 0, est: 0,
  get scale() { return +store.settings.karaScale || 1; },
  set scale(v) { store.settings.karaScale = +v.toFixed(3); store.saveSettings(); },
  lastBmode: false,
  dur1(word, rate) { return (Math.max(1, normAr(word).length) * 85 + 140) / rate; },
  dur(span, rate) { return this.scale * this.dur1(span.textContent, rate); },
  prepare(el) {
    if (el.dataset.karaText === undefined) el.dataset.karaText = el.textContent;
    const text = el.dataset.karaText;
    el.style.setProperty('--kc', getComputedStyle(el).color);
    el.textContent = '';
    this.spans = [];
    let pos = 0;
    for (const part of text.split(/(\s+)/)) {
      if (!part) continue;
      if (/^\s+$/.test(part)) el.append(part);
      else {
        const sp = document.createElement('span');
        sp.className = 'kw'; sp.textContent = part; sp.dataset.start = pos; sp.dataset.end = pos + part.length;
        el.append(sp); this.spans.push(sp);
      }
      pos += part.length;
    }
    el.classList.add('kara');
  },
  attach(u, el, text) {
    this.el = el; this.u = u; this.prepare(el);
    const mine = () => this.u === u;
    const rate = u.rate || 1;
    // Enregistrement : on connaît sa durée, les mots se partagent ce temps (ni décalage ni calibrage).
    const fit = u.durMs ? u.durMs / Math.max(1, this.spans.reduce((a, sp) => a + this.dur1(sp.textContent, rate), 0)) : 0;
    const dur = sp => (fit ? fit * this.dur1(sp.textContent, rate) : this.dur(sp, rate));
    this.est = this.spans.reduce((a, sp) => a + dur(sp), 0);
    const off = () => (u.clip ? 0 : Math.max(0, +store.settings.karaOffset || 0));
    this.bmode = false;
    // Mode estimé : on programme tous les mots à l'avance.
    const playFrom = i => {
      this.clearTimers();
      this.spans.forEach((sp, j) => { if (j < i) this.fill(sp, 0); });
      let t = 0;
      for (let j = i; j < this.spans.length; j++) {
        const sp = this.spans[j], d = dur(sp);
        this.timers.push(setTimeout(() => this.word(j, d), t));
        t += d;
      }
    };
    u.addEventListener('start', () => {
      if (!mine()) return;
      this.t0 = performance.now();
      this.timers.push(setTimeout(() => { if (mine() && !this.bmode) playFrom(0); }, off()));
    });
    // Mode synchronisé : la voix signale chaque mot, on n'avance jamais avant elle.
    u.addEventListener('boundary', e => {
      if (!mine() || (e.name && e.name !== 'word')) return;
      const i = this.spans.findIndex(sp => e.charIndex >= +sp.dataset.start && e.charIndex < +sp.dataset.end);
      if (i < 0) return;
      if (!this.bmode) { this.bmode = true; this.clearTimers(); }
      this.timers.push(setTimeout(() => {
        if (!mine()) return;
        this.spans.forEach((sp, j) => { if (j < i) this.fill(sp, 0); });
        this.word(i, dur(this.spans[i]));
      }, off()));
    });
    u.addEventListener('end', () => {
      if (!mine()) return;
      const real = performance.now() - this.t0 - off();
      this.lastBmode = this.bmode;
      if (!u.clip && store.settings.karaAuto !== false && !this.bmode && this.t0 && this.est > 0 && real > 200) {
        this.scale = Math.min(3, Math.max(0.35, this.scale * (0.7 + 0.3 * real / this.est)));
      }
      this.clearTimers(); this.spans.forEach(sp => { this.fill(sp, 120); sp.classList.remove('cur'); });
      const el0 = this.el;
      this.timers.push(setTimeout(() => { if (this.el === el0) this.reset(); }, 900));
    });
  },
  word(j, d) {
    this.spans.forEach(x => x.classList.remove('cur'));
    this.fill(this.spans[j], d); this.idx = j;
  },
  fill(sp, d) {
    sp.style.transitionDuration = Math.round(d) + 'ms';
    // Mot tout juste découpé (extrait déjà en mémoire : la lecture démarre aussitôt) : sans ce calcul de style,
    // le navigateur saute l'animation et le mot s'allume d'un coup.
    if (d > 0) void getComputedStyle(sp).backgroundPosition;
    sp.classList.add('on');
    if (d > 0) sp.classList.add('cur');
    else sp.classList.remove('cur');
  },
  clearTimers() { this.timers.forEach(clearTimeout); this.timers = []; },
  reset() {
    this.clearTimers();
    if (this.el) {
      const el = this.el;
      if (el.dataset.karaText !== undefined) el.textContent = el.dataset.karaText;
      el.classList.remove('kara');
    }
    this.el = null; this.u = null; this.spans = []; this.idx = 0; this.t0 = 0;
  },
};

const synth = window.speechSynthesis;
let voices = [];

function refresh() {
  voices = synth ? synth.getVoices() : [];
}
if (synth) {
  refresh();
  synth.addEventListener?.('voiceschanged', refresh);
}

/* ---------- voix tunisiennes enregistrées (Lahajati : Farah pour Sarah, Badr pour Youssef) ----------
   audio/tn/index.json : byText (texte → extrait), lines (réplique u1d0… → tunisien en lettres arabes),
   lat (tnLat de la réplique enregistrée, pour ne jamais coller un extrait sur une réplique modifiée), v (version). */
const clips = { byText: {}, lines: {}, lat: {}, v: '' };
let lineMap = null, lineSrc = null, tnMap = null, tnSrc = null;
const tnReady = fetch('audio/tn/index.json').then(r => (r.ok ? r.json() : null)).then(ix => {
  if (ix) Object.assign(clips, { byText: ix.byText || {}, lines: ix.lines || {}, lat: ix.lat || {}, v: ix.v || '' });
  lineMap = null; tnMap = null;
}).catch(e => console.warn('voix tunisiennes indisponibles', e));
/* Arabe littéraire enregistré (mêmes voix) : mots, répliques, noms des lettres, mots isolés des phrases.
   audio/ar/index.json : byText (texte exact → extrait), v (version). Plus besoin de la voix de l'appareil. */
const ar = { byText: {}, v: '' };
const arReady = fetch('audio/ar/index.json').then(r => (r.ok ? r.json() : null)).then(ix => {
  if (ix) Object.assign(ar, { byText: ix.byText || {}, v: ix.v || '' });
  tnMap = null;
}).catch(() => {});
const clipsReady = Promise.all([tnReady, arReady]).then(() => {});

/** Extrait enregistré d'un texte : « tn:<id> » ou « ar:<id> », sinon null. */
const clipFor = text => {
  const t = String(text || ''), k = t.trim();
  const tn = clips.byText[t] || clips.byText[k];
  if (tn) return 'tn:' + tn;
  const a = ar.byText[t] || ar.byText[k];
  return a ? 'ar:' + a : null;
};

/** Le tunisien (lettres arabes) d'une réplique du cours, s'il a été enregistré ; sinon ''. Ne modifie pas le contenu. */
export function lineTn(line) {
  const c = store.content;
  if (!lineMap || lineSrc !== c) {
    lineSrc = c; lineMap = new WeakMap();
    (c?.units || []).forEach(u => (u.dialogue || []).forEach((l, i) => {
      const k = `${u.id}d${i}`, t = clips.lines[k];
      if (t && clips.lat[k] === (l.tnLat || '')) lineMap.set(l, t);
    }));
  }
  return (line && lineMap.get(line)) || '';
}

/** Appareil sans voix arabe : le tunisien enregistré d'un mot ou d'une réplique en arabe standard, s'il existe. */
function tnFor(text) {
  const c = store.content;
  if (!tnMap || tnSrc !== c) {
    tnSrc = c; tnMap = new Map();
    (c?.units || []).forEach(u => {
      (u.vocab || []).forEach(w => { if (w.tn && clipFor(w.tn) && !tnMap.has(w.ar.trim())) tnMap.set(w.ar.trim(), w.tn); });
      (u.dialogue || []).forEach(l => { const t = lineTn(l); if (t && !tnMap.has(l.ar.trim())) tnMap.set(l.ar.trim(), t); });
    });
  }
  return tnMap.get(String(text || '').trim()) || null;
}

const blobs = new Map();
function clipUrl(ref) {
  const [dir, id] = ref.split(':');
  if (!blobs.has(ref)) {
    // Blob : lecture fiable hors ligne, même quand le service worker sert le fichier depuis son cache.
    blobs.set(ref, fetch(`audio/${dir}/${id}.mp3?v=${dir === 'ar' ? ar.v : clips.v}`).then(r => { if (!r.ok) throw new Error(r.status); return r.blob(); })
      .then(b => URL.createObjectURL(b)).catch(e => { blobs.delete(ref); throw e; }));
  }
  return blobs.get(ref);
}

/** Prévient les personnages (persos.js) qu'un texte commence ou finit d'être lu. */
const voix = (text, on) => document.dispatchEvent(new CustomEvent('voix', { detail: { text, on } }));

let player = null, seq = 0, speaking = null;
function stopAll(cancelSynth = true) {
  seq++;
  if (cancelSynth) synth?.cancel();
  if (player) { player._stopped = true; player.pause(); player = null; }
  kara.reset();
  if (speaking !== null) { voix(speaking, false); speaking = null; }
}

/** Joue l'extrait enregistré. Résout false si rien n'a pu être joué (on lira alors avec la voix de l'appareil). */
async function playClip(id, text, { slow = false, el, noKara = false, onStart, onEnd } = {}) {
  const my = seq;
  let url;
  try { url = await clipUrl(id); } catch { return false; }
  if (my !== seq) return true;          // une autre lecture a commencé entre-temps
  const a = new Audio(url);
  a.preservesPitch = true;
  a.playbackRate = slow ? 0.75 : 1;
  player = a;
  const u = new EventTarget();
  u.rate = a.playbackRate; u.clip = true;
  const target = !noKara && store.settings.karaoke !== false ? (el || findTarget(text)) : null;
  return new Promise(res => {
    let started = false, done = false;
    const finish = () => {
      if (done) return;
      done = true; clearTimeout(guard);
      if (started) { if (kara.u === u) u.dispatchEvent(new Event('end')); onEnd?.(performance.now()); }
      if (speaking === text && player === a) { voix(text, false); speaking = null; }
      if (player === a) player = null;
      res(started);
    };
    const guard = setTimeout(finish, 20000);
    a.addEventListener('loadedmetadata', () => {
      u.durMs = (a.duration * 1000) / a.playbackRate;
      if (target && !a._stopped) kara.attach(u, target, text);
    }, { once: true });
    a.addEventListener('playing', () => {
      if (started || a._stopped) return;
      started = true;
      u.dispatchEvent(new Event('start')); onStart?.(performance.now());
      speaking = text; voix(text, true);
    });
    a.addEventListener('ended', finish);
    a.addEventListener('error', finish);
    a.addEventListener('pause', () => { if (a._stopped) finish(); });
    a.play().catch(finish);
  });
}

let warned = false, arMuet = false;
function noVoice() {
  if (warned) return;
  warned = true;
  toast('Ce texte n\u2019est pas encore enregistré en arabe littéraire : on entend le tunisien.', 5000);
}

export { kara, clipsReady };
export const tts = {
  get supported() { return !!synth; },
  arabicVoices() {
    refresh();
    return voices.filter(v => /^ar/i.test(v.lang));
  },
  voice() {
    const list = this.arabicVoices();
    return list.find(v => v.voiceURI === store.settings.voiceURI)
      || list.find(v => /ar[-_]SA/i.test(v.lang) && /google/i.test(v.name))
      || list.find(v => /ar[-_](SA|EG|AE)/i.test(v.lang))
      || list[0] || null;
  },
  /** Un extrait enregistré existe pour ce texte (voix tunisienne). */
  hasClip(text) { return !!clipFor(text); },
  /** Nombre de textes en arabe littéraire enregistrés. */
  recordedAr() { return Object.keys(ar.byText).length; },
  /** Un texte tunisien enregistré, pour le bouton d'essai des réglages. */
  sampleTn() { return clips.lines.u1d2 || Object.keys(clips.byText)[0] || ''; },
  /** Lit un texte arabe : l'enregistrement s'il existe, sinon la voix de l'appareil.
   *  slow = mode tortue. el = élément à surligner (karaoké), trouvé tout seul sinon. */
  speak(text, opts = {}) {
    if (!text) return Promise.resolve();
    const id = clipFor(text);
    if (!id) {
      // Voix de l'appareil : exactement comme avant (un seul cancel, fait par speakDevice).
      stopAll(false);
      return this.speakDevice(text, opts);
    }
    stopAll();
    const my = seq;
    return playClip(id, text, opts).then(played => (played || my !== seq ? undefined : this.speakDevice(text, opts)));
  },
  /** Voix de l'appareil (Web Speech API), comme dans la v13. Si l'appareil n'a rien pu lire (Chrome sans voix arabe
   *  sur PC : fin immédiate ou erreur), on fait entendre la version tunisienne enregistrée, quand elle existe. */
  speakDevice(text, { slow = false, rate, el, noKara = false, onStart, onEnd } = {}) {
    if (!text) return Promise.resolve();
    if (!synth) return this.fallbackTn(text, { slow, onStart, onEnd });
    return new Promise(res => {
      try {
        synth.cancel();
        kara.reset();
        const u = new SpeechSynthesisUtterance(text.replace(/\.\.\./g, ''));
        const v = this.voice();
        if (v) { u.voice = v; u.lang = v.lang; } else u.lang = 'ar-SA';
        u.rate = rate ?? (slow ? (store.settings.slowRate || 0.5) : store.settings.rate);
        const target = !noKara && store.settings.karaoke !== false ? (el || findTarget(text)) : null;
        if (onStart) u.addEventListener('start', () => onStart(performance.now()));
        if (onEnd) u.addEventListener('end', () => onEnd(performance.now()));
        if (target) kara.attach(u, target, text);
        let done = false;
        const my = seq, t0 = performance.now();   // une lecture plus récente change seq : on ne touche plus à son état
        let t1 = 0;                                 // début réel de la lecture
        const finish = (failed = false) => {
          if (done) return;
          done = true;
          if (my === seq && speaking === text) { voix(text, false); speaking = null; }
          // Rien n'a été lu (sans voix arabe déclarée) : secours en tunisien, seulement si personne n'a relancé autre chose.
          const now = performance.now(), silent = t1 ? now - t1 < 60 : now - t0 < 150;
          if (my === seq && !v && (failed || silent)) {
            if (kara.u === u) kara.reset();
            return this.fallbackTn(text, { slow }).then(res);
          }
          res();
        };
        u.addEventListener('start', () => { t1 = performance.now(); if (my === seq) { speaking = text; voix(text, true); } });
        u.addEventListener('end', () => finish());
        u.addEventListener('error', e => { if (kara.u === u) kara.reset(); finish(!/interrupted|canceled/.test(e.error || '')); });
        synth.speak(u);
        setTimeout(() => finish(), 15000);
      } catch (e) { console.warn(e); res(); }
    });
  },
  /** Version tunisienne enregistrée d'un texte en arabe standard (sans karaoké : le texte affiché diffère). */
  fallbackTn(text, { slow = false, onStart, onEnd } = {}) {
    const tn = tnFor(text), id = tn && clipFor(tn);
    if (!id) { const t = performance.now(); onStart?.(t); onEnd?.(t); return Promise.resolve(); }
    noVoice();
    if (!arMuet) { arMuet = true; document.dispatchEvent(new CustomEvent('ar-muet')); }
    // Un bloc bilingue affiché vient de passer en tunisien : karaoké sur le texte qu'on entend.
    const box = [...document.querySelectorAll('.dual')].find(d => d.dataset.ar === text && d.offsetParent !== null);
    const el = box && [...box.querySelectorAll('.ar.d-tn')].find(e => e.closest('.dual') === box && e.offsetParent !== null);
    return playClip(id, text, { slow, el: el || undefined, noKara: !el, onStart, onEnd }).then(() => {});
  },
  stop() { stopAll(); },
};

/* ---------- reconnaissance vocale (Chrome Android) ---------- */
const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
export const stt = {
  get supported() { return !!SR; },
  listen(lang = 'ar-TN') {
    return new Promise((resolve, reject) => {
      const r = new SR();
      r.lang = lang; r.interimResults = false; r.maxAlternatives = 5;
      let done = false;
      r.onresult = e => { done = true; resolve([...e.results[0]].map(a => a.transcript)); };
      r.onerror = e => { done = true; if (e.error === 'no-speech' || e.error === 'aborted') resolve([]); else reject(e.error || e); };
      r.onend = () => { if (!done) resolve([]); };
      r.start();
      this.current = r;
    });
  },
  stop() { try { this.current?.stop(); } catch {} },
};
