// Petites fonctions partagées : DOM, hasard, markdown, toasts, modales, sons, mascotte.

export const $ = (sel, root = document) => root.querySelector(sel);
export const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

export function esc(s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

/** Enveloppe les passages en écriture arabe dans un span RTL avec la bonne police. */
export function arWrap(html) {
  return html.replace(/([؀-ۿݐ-ݿ][؀-ۿݐ-ݿ\s.,،؟!…:'"«»()ـً-ْ]*[؀-ۿً-ْـ؟])|([؀-ۿ])/g,
    m => `<span class="ar">${m}</span>`);
}

export function h(html) {
  const t = document.createElement('template');
  t.innerHTML = html.trim();
  return t.content.firstElementChild;
}

export function shuffle(a) {
  a = [...a];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}
export const pick = a => a[Math.floor(Math.random() * a.length)];
export const sample = (a, n) => shuffle(a).slice(0, n);

export function todayKey(d = new Date()) {
  const z = n => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${z(d.getMonth() + 1)}-${z(d.getDate())}`;
}
export function weekKey(d = new Date()) {
  const x = new Date(d); x.setHours(0, 0, 0, 0);
  x.setDate(x.getDate() - ((x.getDay() + 6) % 7)); // lundi
  return todayKey(x);
}

/* ---------- normalisation pour comparer de l'arabe ---------- */
const HARAKAT = /[ً-ْٰـ]/g;
export function normAr(s) {
  return String(s).replace(HARAKAT, '').replace(/[إأآٱ]/g, 'ا').replace(/ى/g, 'ي').replace(/ة/g, 'ه')
    .replace(/ؤ/g, 'و').replace(/ئ/g, 'ي').replace(/[^ء-ي\s]/g, '').replace(/\s+/g, ' ').trim();
}
export function normFr(s) {
  return String(s).toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '')
    .replace(/[^a-z0-9' ]/g, ' ').replace(/\s+/g, ' ').trim();
}
export function similarity(a, b) {
  if (!a.length && !b.length) return 1;
  const m = a.length, n = b.length, d = Array.from({ length: m + 1 }, (_, i) => [i]);
  for (let j = 1; j <= n; j++) d[0][j] = j;
  for (let i = 1; i <= m; i++) for (let j = 1; j <= n; j++)
    d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
  return 1 - d[m][n] / Math.max(m, n);
}

/** Découpe un mot arabe en lettres (lettre + ses voyelles courtes). */
export function arLetters(word) {
  const out = [];
  for (const ch of word.replace(/ـ/g, '')) {
    if (/[ً-ْٰ]/.test(ch) && out.length) out[out.length - 1] += ch;
    else out.push(ch);
  }
  return out;
}

/** Découpe une phrase en tuiles (sans la ponctuation isolée). */
export function tokensAr(s) {
  return s.split(/\s+/).map(t => t.replace(/[.,،؟!:]+$/g, '')).filter(t => t && !/^[.,،؟!:?]+$/.test(t));
}
export function tokensFr(s) {
  return s.replace(/([.,!?:;])/g, ' ').split(/\s+/).filter(Boolean);
}

/* ---------- mini markdown (livret, notes) ---------- */
export function md(src = '') {
  const inline = s => arWrap(esc(s).replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/\*(.+?)\*/g, '<em>$1</em>')
    .replace(/\[(.+?)\]\((https?:[^)]+)\)/g, '<a class="link" href="$2" target="_blank" rel="noopener">$1</a>'));
  const blocks = String(src).replace(/\r/g, '').split(/\n{2,}/);
  return blocks.map(b => {
    const lines = b.split('\n');
    if (lines.every(l => l.trim().startsWith('|'))) {
      const rows = lines.filter(l => !/^\|\s*-{2,}/.test(l.trim())).map(l => l.trim().replace(/^\||\|$/g, '').split('|').map(c => c.trim()));
      const [head, ...body] = rows;
      return `<table><thead><tr>${head.map(c => `<th>${inline(c)}</th>`).join('')}</tr></thead><tbody>${body.map(r => `<tr>${r.map(c => `<td>${inline(c)}</td>`).join('')}</tr>`).join('')}</tbody></table>`;
    }
    if (lines.every(l => /^\s*[-*] /.test(l))) return `<ul>${lines.map(l => `<li>${inline(l.replace(/^\s*[-*] (\[ \] )?/, ''))}</li>`).join('')}</ul>`;
    if (lines.every(l => /^\s*\d+\. /.test(l))) return `<ol>${lines.map(l => `<li>${inline(l.replace(/^\s*\d+\. /, ''))}</li>`).join('')}</ol>`;
    const hm = b.match(/^(#{1,4}) (.+)/);
    if (hm) return `<h3>${inline(hm[2])}</h3>`;
    return `<p>${lines.map(inline).join('<br>')}</p>`;
  }).join('');
}

/* ---------- cahier : pages du jeudi et du samedi ---------- */
export function cahierHtml(u, day) {
  const items = u.cahier?.[day];
  if (!items?.length) return '';
  // « consigne => ligne 1 / ligne 2 » : ce qui suit => est le modèle, une ligne du cahier par segment
  const item = t => {
    const [txt, model] = String(t).split(/\s*=>\s*/);
    const lines = model ? model.split(/\s+\/\s+/).filter(Boolean) : [];
    return `<li>${md(txt).replace(/^<p>|<\/p>$/g, '')}${lines.length ? `<div class="modele" dir="rtl">${lines.map(l => `<div>${esc(l)}</div>`).join('')}</div>` : ''}</li>`;
  };
  return `<div class="cahier md"><ol>${items.map(item).join('')}</ol></div>`;
}
/* ---------- toasts & modales ---------- */
export function toast(msg, ms = 2400) {
  const el = h(`<div class="toast">${esc(msg)}</div>`);
  document.getElementById('toast-root').append(el);
  setTimeout(() => el.remove(), ms);
}

export function modal(html, { onClose, dismiss = true } = {}) {
  const root = document.getElementById('modal-root');
  const back = h(`<div class="modal-back"><div class="modal" role="dialog">${html}</div></div>`);
  const close = () => { back.remove(); onClose && onClose(); };
  if (dismiss) back.addEventListener('click', e => { if (e.target === back) close(); });
  root.append(back);
  back.close = close;
  return back;
}

export function ask(title, body, { ok = 'OK', cancel = 'Annuler', danger = false } = {}) {
  return new Promise(res => {
    const m = modal(`<h2>${esc(title)}</h2><p class="muted">${esc(body)}</p>
      <div class="row"><button class="btn ghost" data-a="0">${esc(cancel)}</button><button class="btn ${danger ? 'red' : ''}" data-a="1">${esc(ok)}</button></div>`,
      { onClose: () => res(false) });
    m.querySelectorAll('[data-a]').forEach(b => b.onclick = () => { m.remove(); res(b.dataset.a === '1'); });
  });
}

/* ---------- sons (synthétisés, aucun fichier) ---------- */
let actx;
function tone(freq, t0, dur, type = 'sine', vol = .18) {
  actx = actx || new (window.AudioContext || window.webkitAudioContext)();
  const o = actx.createOscillator(), g = actx.createGain();
  o.type = type; o.frequency.value = freq;
  g.gain.setValueAtTime(0.0001, actx.currentTime + t0);
  g.gain.exponentialRampToValueAtTime(vol, actx.currentTime + t0 + .02);
  g.gain.exponentialRampToValueAtTime(0.0001, actx.currentTime + t0 + dur);
  o.connect(g).connect(actx.destination);
  o.start(actx.currentTime + t0); o.stop(actx.currentTime + t0 + dur + .05);
}
export const sfx = {
  enabled: true,
  ok() { if (!this.enabled) return; tone(660, 0, .12, 'triangle'); tone(990, .09, .22, 'triangle'); },
  bad() { if (!this.enabled) return; tone(220, 0, .18, 'square', .07); tone(170, .12, .25, 'square', .07); },
  tap() { if (!this.enabled) return; tone(520, 0, .05, 'sine', .06); },
  win() { if (!this.enabled) return; [523, 659, 784, 1046].forEach((f, i) => tone(f, i * .12, .3, 'triangle', .16)); },
};

export function confetti() {
  const c = h('<canvas class="confetti"></canvas>');
  document.body.append(c);
  const ctx = c.getContext('2d'); c.width = innerWidth; c.height = innerHeight;
  const cols = ['#22B573', '#2D9CDB', '#FF9F1C', '#FF5A5F', '#FFC83D', '#9B6DFF'];
  const ps = Array.from({ length: 120 }, () => ({ x: Math.random() * c.width, y: -20 - Math.random() * c.height * .5,
    vx: (Math.random() - .5) * 3, vy: 2 + Math.random() * 4, r: Math.random() * 6.28, s: 6 + Math.random() * 8, c: pick(cols) }));
  let f = 0;
  (function loop() {
    ctx.clearRect(0, 0, c.width, c.height);
    ps.forEach(p => { p.x += p.vx; p.y += p.vy; p.r += .1; ctx.save(); ctx.translate(p.x, p.y); ctx.rotate(p.r);
      ctx.fillStyle = p.c; ctx.fillRect(-p.s / 2, -p.s / 4, p.s, p.s / 2); ctx.restore(); });
    if (++f < 170) requestAnimationFrame(loop); else c.remove();
  })();
}

/* ---------- Sarah la fennec et Youssef le hérisson (animés par persos.js) ---------- */
const MOODS = { happy: 'content', wow: 'etonne', sad: 'triste' };
const STATES = ['repos', 'parle', 'content', 'fete', 'etonne', 'triste', 'reflechit', 'salut', 'niveau'];
/** Personnage animé. mood : happy, wow, sad ou un état (fete, salut, reflechit…).
 *  who : sarah ou youssef. says : texte qui le fait parler pendant sa lecture. */
export function mascot(mood = 'happy', cls = 'mascot-s', { who = 'sarah', says = '' } = {}) {
  const state = MOODS[mood] || (STATES.includes(mood) ? mood : 'content');
  return `<span class="char ${cls}" data-who="${who === 'youssef' ? 'youssef' : 'sarah'}" data-state="${state}"${says ? ` data-says="${esc(says)}"` : ''} aria-hidden="true"></span>`;
}
/** Qui dit la réplique : ب = Youssef, sinon Sarah. */
export const whoOfLine = line => (line?.who === 'ب' ? 'youssef' : 'sarah');

/** Ancien dessin de la fennec : seulement si l'animation ne peut pas se charger. */
export function fennecSvg(state = 'content') {
  const mood = state === 'triste' ? 'sad' : state === 'etonne' ? 'wow' : 'happy';
  const mouth = {
    happy: '<path d="M88 132 Q100 146 112 132" stroke="#5B3A1E" stroke-width="5" fill="none" stroke-linecap="round"/>',
    wow: '<ellipse cx="100" cy="137" rx="9" ry="11" fill="#5B3A1E"/><ellipse cx="100" cy="141" rx="5" ry="5" fill="#FF7A8A"/>',
    sad: '<path d="M88 142 Q100 130 112 142" stroke="#5B3A1E" stroke-width="5" fill="none" stroke-linecap="round"/>',
  }[mood];
  const eyes = mood === 'happy'
    ? '<path d="M70 106 Q78 96 86 106" stroke="#2F2A26" stroke-width="6" fill="none" stroke-linecap="round"/><path d="M114 106 Q122 96 130 106" stroke="#2F2A26" stroke-width="6" fill="none" stroke-linecap="round"/>'
    : '<circle cx="78" cy="104" r="10" fill="#2F2A26"/><circle cx="122" cy="104" r="10" fill="#2F2A26"/><circle cx="81" cy="100" r="3.5" fill="#fff"/><circle cx="125" cy="100" r="3.5" fill="#fff"/>';
  return `<svg viewBox="0 0 200 200" style="width:100%;height:100%" aria-hidden="true">
    <path d="M52 92 L22 12 Q20 4 28 8 L92 62 Z" fill="#E9A15B"/><path d="M58 82 L36 26 L84 66 Z" fill="#FFD9B8"/>
    <path d="M148 92 L178 12 Q180 4 172 8 L108 62 Z" fill="#E9A15B"/><path d="M142 82 L164 26 L116 66 Z" fill="#FFD9B8"/>
    <ellipse cx="100" cy="176" rx="46" ry="18" fill="#E9A15B"/>
    <path d="M40 104 Q40 58 100 56 Q160 58 160 104 Q160 150 100 164 Q40 150 40 104 Z" fill="#F4B96E"/>
    <path d="M62 120 Q100 108 138 120 Q132 158 100 164 Q68 158 62 120 Z" fill="#FFF3E3"/>
    ${eyes}<ellipse cx="100" cy="124" rx="11" ry="8" fill="#2F2A26"/>${mouth}
    <circle cx="62" cy="128" r="8" fill="#FF9E8A" opacity=".55"/><circle cx="138" cy="128" r="8" fill="#FF9E8A" opacity=".55"/>
  </svg>`;
}

export async function sha256(s) {
  const b = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s));
  return [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
}

/* ---------- prononciation : comparer ce que la reconnaissance vocale a entendu ----------
   La reconnaissance de Chrome écrit ce qu'elle entend sans voyelles, parfois en chiffres (٩, 9),
   en collant ou séparant les mots autrement, avec ou sans « ال », et confond les lettres proches
   (ث/س, ذ/ز, ص/س, ض/د, ط/ت, ظ/ز). On ramène les deux côtés à un « squelette » commun avant de comparer. */
const NUM = {
  0: ['صفر'], 1: ['واحد', 'واحده', 'احد', 'احدي'], 2: ['اثنان', 'اثنين', 'اثنتان', 'اثنتين', 'زوز'],
  3: ['ثلاث', 'ثلاثه'], 4: ['اربع', 'اربعه'], 5: ['خمس', 'خمسه'], 6: ['ست', 'سته'], 7: ['سبع', 'سبعه'],
  8: ['ثماني', 'ثمانيه', 'ثمان'], 9: ['تسع', 'تسعه'], 10: ['عشر', 'عشره'],
  11: ['احدي عشره', 'احد عشر', 'احدي عشر'], 12: ['اثنا عشر', 'اثنتا عشره', 'اثنتي عشره'],
};
const FOLD = { 'ث': 'س', 'ذ': 'ز', 'ظ': 'ز', 'ض': 'د', 'ص': 'س', 'ط': 'ت' };
function foldWord(t) {
  t = t.replace(/[ثذظضصط]/g, c => FOLD[c]).replace(/ء/g, '');
  if (t.length > 3 && t.startsWith('وال')) t = t.slice(3);
  else if (t.length > 3 && (t.startsWith('ال') || t.startsWith('لل'))) t = t.slice(2);
  else if (t.length > 3 && t.startsWith('و')) t = t.slice(1);
  return t;
}
const skel = s => normAr(s).split(' ').filter(Boolean).map(foldWord).filter(Boolean);
const editDist = (a, b) => Math.round((1 - similarity(a, b)) * Math.max(a.length, b.length));
const wordOk = (w, h) => editDist(w, h) <= Math.max(1, Math.round(w.length * 0.3));

/** Remplace les nombres écrits en chiffres par le mot qui colle le mieux à la cible. */
function heardSkel(s, target) {
  const parts = String(s).replace(/[٠-٩]/g, d => '٠١٢٣٤٥٦٧٨٩'.indexOf(d)).split(/(\d+)/);
  return parts.flatMap(p => {
    if (!/^\d+$/.test(p)) return skel(p);
    const forms = (NUM[+p] || []).map(skel);
    if (!forms.length) return [];
    const score = f => f.filter(x => target.some(t => wordOk(t, x))).length;
    return forms.reduce((a, b) => score(b) > score(a) ? b : a);
  });
}
const latin = s => normFr(s).replace(/[0-9'-]/g, '').replace(/ou/g, 'u').replace(/(.)\1/g, '$1').replace(/\s+/g, '');

/** Note une tentative : ok si la phrase entendue correspond assez à la cible (ou à une de ses formes « a / b »). */
export function speechMatch(alts, ar, lat = '') {
  const variants = [ar.replace(/\//g, ' '), ...(ar.includes('/') ? ar.split('/') : [])].map(skel).filter(v => v.length);
  let best = { ok: false, score: 0, heard: alts[0] || '' };
  for (const alt of alts) {
    if (!/[ء-ي٠-٩0-9]/.test(alt)) { // transcription en lettres latines : on compare à la lecture
      if (lat && /[a-z]/i.test(alt)) {
        const sc = similarity(latin(alt), latin(lat.split('/')[0])), sc2 = similarity(latin(alt), latin(lat));
        const s = Math.max(sc, sc2);
        if (s > best.score) best = { ok: s >= 0.6, score: s, heard: alt };
      }
      continue;
    }
    for (const v of variants) {
      const h = heardSkel(alt, v);
      if (!h.length) continue;
      const a = similarity(h.join(''), v.join(''));                       // tout collé : ignore les espaces
      const cover = v.filter(w => h.some(x => wordOk(w, x))).length / v.length; // mots retrouvés
      const inside = h.join('').includes(v.join(''));                    // a dit la cible + autre chose
      const s = Math.max(a, cover, inside ? 1 : 0);
      const ok = a >= 0.6 || cover >= 0.75 || inside;
      if (ok > best.ok || (ok === best.ok && s > best.score)) best = { ok, score: s, heard: alt };
    }
  }
  return best;
}

/** Journal des dernières tentatives au micro (visible par papa, pour comprendre les refus). */
export const micLog = {
  get() { try { return JSON.parse(localStorage.getItem('micLog') || '[]'); } catch { return []; } },
  add(e) { try { const l = [e, ...this.get()].slice(0, 40); localStorage.setItem('micLog', JSON.stringify(l)); } catch {} },
  clear() { try { localStorage.removeItem('micLog'); } catch {} },
};
