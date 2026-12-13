// L'alphabet arabe : 28 lettres (et 3 signes en bonus), appris par familles de formes, en 9 étapes.
// Méthode : chaque lettre est présentée (nom, son, moyen mnémotechnique, 4 formes, mot exemple), puis
// reconnue (à l'oreille, par son nom, parmi ses « sœurs » qui ne diffèrent que par les points), repérée
// dans un mot, retrouvée sous ses formes de début, milieu et fin, et tracée au doigt. Les lettres les
// plus fragiles reviennent en priorité ; le défi éclair entraîne la reconnaissance rapide.
// Progression : p.words['ab:<lettre>'] (force 0..5, fusionnée entre appareils comme les mots du cours)
// et p.done['ab:etape<n>'] ; aucun identifiant du cours (content.json) n'est touché.
import { esc, h, shuffle, pick, mascot, sfx, modal } from './util.js';
import { store } from './store.js';
import { tts } from './tts.js';
import { addRenderers } from './engine.js';

const ZWJ = '‍';
// Noms courts, comme dans les méthodes pour enfants (al-Qâ'ida an-Nûrâniyya, Nûr al-Bayân) : « bâ, tâ, râ… »
// sans hamza finale, et fin muette pour les autres (« alif, jîm ») : jamais « râ'un ».
// [lettre, nom arabe (lu par la voix), nom latin, 3arbizi, son, moyen mnémotechnique, mot, sens, emoji, s'attache à gauche]
const RAW = [
  ['ا', 'أَلِفْ', 'alif', 'a', '« a » long, ou support d’une voyelle', 'Un bâton tout droit, comme le chiffre 1.', 'أَسَد', 'lion', '🦁', 0],
  ['ب', 'بَا', 'ba', 'b', '« b » comme bateau', 'Un bateau avec un point dessous : le passager.', 'بَيْت', 'maison', '🏠', 1],
  ['ت', 'تَا', 'ta', 't', '« t » comme tapis', 'Le même bateau, avec deux points au-dessus.', 'تُفّاحَة', 'pomme', '🍎', 1],
  ['ث', 'ثَا', 'tha', 'th', '« th » doux, langue entre les dents (comme « think »)', 'Le bateau avec trois points au-dessus.', 'ثَعْلَب', 'renard', '🦊', 1],
  ['ج', 'جِيمْ', 'jim', 'j', '« dj » comme jean', 'Un crochet avec un point dans le ventre.', 'جَمَل', 'chameau', '🐪', 1],
  ['ح', 'حَا', '7a', '7', '« h » soufflé du fond de la gorge, comme pour faire de la buée', 'Le crochet sans aucun point.', 'حَليب', 'lait', '🥛', 1],
  ['خ', 'خَا', 'kha', 'kh', '« kh », un r raclé comme la jota espagnole', 'Le crochet avec un point sur la tête.', 'خُبْز', 'pain', '🍞', 1],
  ['د', 'دَالْ', 'dal', 'd', '« d » comme dos', 'Un petit coude.', 'دُبّ', 'ours', '🐻', 0],
  ['ذ', 'ذَالْ', 'dhal', 'dh', '« th » sonore, langue entre les dents (comme « this »)', 'Le petit coude avec un point dessus.', 'ذُرَة', 'maïs', '🌽', 0],
  ['ر', 'رَا', 'ra', 'r', '« r » roulé', 'Un toboggan qui descend sous la ligne.', 'رِجْل', 'jambe', '🦵', 0],
  ['ز', 'زَايْ', 'zay', 'z', '« z » comme zèbre', 'Le toboggan avec un point.', 'زَرافَة', 'girafe', '🦒', 0],
  ['س', 'سِينْ', 'sin', 's', '« s » comme soleil', 'Trois petites dents, comme des vagues.', 'سَمَكَة', 'poisson', '🐟', 1],
  ['ش', 'شِينْ', 'chin', 'ch', '« ch » comme chat', 'Les vagues avec trois points au-dessus.', 'شَمْس', 'soleil', '☀️', 1],
  ['ص', 'صَادْ', 'sad', 'S', '« s » grave et épais, la bouche bien ronde', 'Une boucle couchée suivie d’une petite dent.', 'صابون', 'savon', '🧼', 1],
  ['ض', 'ضَادْ', 'dad', 'D', '« d » grave et épais', 'La même boucle, avec un point.', 'ضِفْدَع', 'grenouille', '🐸', 1],
  ['ط', 'طَا', 'Ta', 'T', '« t » grave et épais', 'La boucle avec un bâton debout.', 'طائِرَة', 'avion', '✈️', 1],
  ['ظ', 'ظَا', 'DHa', 'DH', '« th » sonore, grave et épais', 'La boucle, le bâton et un point.', 'ظَرْف', 'enveloppe', '✉️', 1],
  ['ع', 'عَيْنْ', '3ayn', '3', 'son serré du fond de la gorge : c’est le 3 du 3arbizi', 'Un petit 3 ouvert à l’envers.', 'عَيْن', 'œil', '👁️', 1],
  ['غ', 'غَيْنْ', 'ghayn', 'gh', '« r » grasseyé, comme le r de Paris', 'Le même 3, avec un point dessus.', 'غَيْمَة', 'nuage', '☁️', 1],
  ['ف', 'فَا', 'fa', 'f', '« f » comme fusée', 'Une petite tête ronde avec un point dessus.', 'فيل', 'éléphant', '🐘', 1],
  ['ق', 'قَافْ', '9af', '9', '« k » tout au fond de la gorge : c’est le 9 du 3arbizi', 'La tête ronde avec deux points, la queue descend plus bas.', 'قِطَّة', 'chat', '🐱', 1],
  ['ك', 'كَافْ', 'kaf', 'k', '« k » comme kangourou', 'Un grand crochet avec un petit signe dedans.', 'كِتاب', 'livre', '📖', 1],
  ['ل', 'لَامْ', 'lam', 'l', '« l » comme lune', 'Un grand bâton qui tourne en bas, comme un hameçon.', 'لَيْمون', 'citron', '🍋', 1],
  ['م', 'مِيمْ', 'mim', 'm', '« m » comme maman', 'Une petite boule avec une queue.', 'مَوْز', 'banane', '🍌', 1],
  ['ن', 'نُونْ', 'noun', 'n', '« n » comme nez', 'Un bol avec un point au-dessus.', 'نَجْمَة', 'étoile', '⭐', 1],
  ['ه', 'هَا', 'ha', 'h', '« h » léger, comme quand on rit : ha ha', 'Une petite boucle, comme un œuf.', 'هِلال', 'croissant de lune', '🌙', 1],
  ['و', 'وَاوْ', 'waw', 'w', '« w » comme wapiti, ou « ou » long', 'Une petite tête avec une queue, comme une virgule.', 'وَرْدَة', 'rose', '🌹', 0],
  ['ي', 'يَا', 'ya', 'y', '« y » comme yoyo, ou « i » long', 'Deux points dessous, comme deux pieds.', 'يَد', 'main', '✋', 1],
  // Bonus : pas des lettres de l'alphabet, mais indispensables pour lire.
  ['ة', 'تَا مَرْبُوطَةْ', 'ta marbouta', 'a / t', 'fin de mot féminin : « a », ou « t » quand on enchaîne', 'Un ه avec les deux points du ت : on ne la trouve qu’à la fin.', 'شَجَرَة', 'arbre', '🌳', 0, 1],
  ['ء', 'هَمْزَةْ', 'hamza', '’', 'petit arrêt de la voix, comme entre « a » et « a » dans « Ha ! Ha ! »', 'Une toute petite tête : elle s’assoit souvent sur ا, و ou ي.', 'ماء', 'eau', '💧', 0, 1],
  ['لا', 'لَامْ أَلِفْ', 'lam-alif', 'la', '« la » : le ل et le ا collés ensemble', 'Le ل et le ا se croisent comme des ciseaux.', 'لا', 'non', '🙅', 0, 1],
];
export const LETTERS = RAW.map(([l, name, nameLat, lat, son, tip, word, fr, emoji, joins, extra]) =>
  ({ id: 'ab:' + nameLat.replace(/[^a-z0-9]/gi, '').toLowerCase(), l, name, nameLat, lat, son, tip, word, fr, emoji, joins: !!joins, extra: !!extra }));
const byL = Object.fromEntries(LETTERS.map(L => [L.l, L]));
const CORE = LETTERS.filter(L => !L.extra);

// Paquets de la récitation traditionnelle (la chanson de l'alphabet) : on retient mieux par petits groupes.
export const GROUPS = ['ابتث', 'جحخ', 'دذرز', 'سشصض', 'طظعغ', 'فقكل', 'منهوي'];

// Étapes : familles de formes (les sœurs ne diffèrent que par leurs points), puis grand défi.
export const ETAPES = [
  { t: 'Le bâton et le bateau', l: 'ابتث', fam: ['بتثني'] },
  { t: 'Les petites dents', l: 'نيبت', fam: ['بتثني'], review: true },
  { t: 'La famille du crochet', l: 'جحخ', fam: ['جحخ'] },
  { t: 'Les lettres qui ne s’attachent pas', l: 'دذرزو', fam: ['دذ', 'رز'] },
  { t: 'Les vagues et les boucles', l: 'سشصض', fam: ['سش', 'صض'] },
  { t: 'Les boucles debout et le 3', l: 'طظعغ', fam: ['طظ', 'عغ'] },
  { t: 'Les têtes rondes et les grands crochets', l: 'فقكل', fam: ['فق'] },
  { t: 'Les dernières, et trois signes bonus', l: 'مه', extra: ['ة', 'ء', 'لا'], fam: [] },
  { t: 'Grand défi : les 28 lettres', l: '', fam: [], final: true },
].map((e, i) => ({ ...e, i, id: `ab:etape${i + 1}`, letters: [...[...e.l].map(c => byL[c]), ...(e.extra || []).map(c => byL[c])].filter(Boolean) }));
// Lettres vues jusqu'à une étape (incluse).
const seenUpTo = i => [...new Set(ETAPES.slice(0, i + 1).flatMap(e => e.letters))];

/* ---------- formes ---------- */
export function forms(L) {
  if (L.l === 'ء') return [['Seule', L.l]];
  if (L.l === 'لا') return [['Seule', 'لا'], ['Fin', ZWJ + 'لا']];
  return L.joins
    ? [['Seule', L.l], ['Début', L.l + ZWJ], ['Milieu', ZWJ + L.l + ZWJ], ['Fin', ZWJ + L.l]]
    : [['Seule', L.l], ['Attachée', ZWJ + L.l]];
}
const ini = L => (L.joins ? L.l + ZWJ : L.l);
const med = L => (L.joins ? ZWJ + L.l + ZWJ : ZWJ + L.l);
const fin = L => ZWJ + L.l;

/** Découpe un mot en lettres (avec leurs voyelles), chacune dans son <span>, en gardant les liaisons. */
const MARK = /[ً-ٰٟ]/;
const NOJOIN = new Set('اأإآدذرزوؤةء'.split(''));
function clusters(word) {
  const out = [];
  for (const ch of word) { if (MARK.test(ch) && out.length) out[out.length - 1] += ch; else out.push(ch); }
  return out;
}
const base = c => c.replace(MARK, '').replace(/[ً-ٰٟ]/g, '');
const same = (c, L) => { const b = base(c); return b === L.l || (L.l === 'ا' && /[أإآا]/.test(b)) || (L.l === 'ء' && b === 'ء'); };
export function spelled(word, target, cls = 'abc-c') {
  const cs = clusters(word);
  return cs.map((c, i) => {
    const prevJoins = i > 0 && !NOJOIN.has(base(cs[i - 1])[0]) && base(cs[i - 1]) !== 'ء';
    const nextExists = i < cs.length - 1 && base(c) !== 'ء';
    const thisJoins = !NOJOIN.has(base(c)[0]);
    const txt = (prevJoins ? ZWJ : '') + c + (nextExists && thisJoins ? ZWJ : '');
    const hit = target && same(c, target);
    return `<span class="${cls}${hit ? ' hit' : ''}" data-i="${i}" data-hit="${hit ? 1 : ''}">${esc(txt)}</span>`;
  }).join('');
}

/* ---------- audio ---------- */
const sayName = (L, el) => tts.speak(L.name, el ? { el } : {});
const sayWord = (L, el) => tts.speak(L.word, el ? { el } : {});

/* ---------- force des lettres ---------- */
// Lecture seule : store.word() créerait une entrée vide (synchronisée pour rien) pour chaque lettre affichée.
const strength = L => store.me?.words?.[L.id]?.s || 0;
const weakest = (pool, n) => shuffle(pool).sort((a, b) => strength(a) - strength(b)).slice(0, n);
const sisters = L => {
  const fam = ETAPES.flatMap(e => e.fam).find(f => f.includes(L.l));
  return fam ? [...fam].map(c => byL[c]).filter(x => x && x !== L) : [];
};
function options(L, pool, n = 4) {
  const sis = sisters(L);
  const rest = shuffle(pool.filter(x => x !== L && !sis.includes(x) && !x.extra));
  return shuffle([L, ...shuffle(sis).slice(0, 2), ...rest].slice(0, n));
}

/* ---------- exercices (rendus par le moteur des leçons) ---------- */
const big = L => `<div class="abc-big ar">${esc(L.l)}</div>`;
const nameBtn = L => `<button class="speak" data-abc-name="${esc(L.l)}" aria-label="Écouter le nom">🔊</button>`;
function bindAbc(el) {
  el.querySelectorAll('[data-abc-name]').forEach(b => b.addEventListener('click', e => { e.stopPropagation(); sayName(byL[b.dataset.abcName]); }));
  el.querySelectorAll('[data-abc-word]').forEach(b => b.addEventListener('click', e => { e.stopPropagation(); const L = byL[b.dataset.abcWord]; sayWord(L, b.closest('.abc-ex')?.querySelector('.abc-word')); }));
}
function choose(el, ready, opts, isRight, onTap) {
  let chosen = null;
  el.querySelectorAll('.choice').forEach(b => b.addEventListener('click', () => {
    el.querySelectorAll('.choice').forEach(x => x.classList.remove('sel'));
    b.classList.add('sel'); chosen = opts[+b.dataset.i]; sfx.tap?.(); onTap?.(chosen); ready(true);
  }));
  return () => {
    const ok = isRight(chosen);
    el.querySelectorAll('.choice').forEach(b => { const o = opts[+b.dataset.i]; if (isRight(o)) b.classList.add('ok'); else if (o === chosen) b.classList.add('bad'); });
    return ok;
  };
}

export function letterCardHtml(L) {
  return `<div class="abc-card">
    <div class="abc-head">${big(L)}<div><div class="abc-name"><span class="ar">${esc(L.name)}</span> · <b>${esc(L.nameLat)}</b></div>
      <div class="abc-son">${esc(L.son)}</div></div>${nameBtn(L)}</div>
    <div class="abc-forms">${forms(L).map(([t, f]) => `<div><span class="ar">${esc(f)}</span><small>${t}</small></div>`).join('')}</div>
    <div class="abc-tip">💡 ${esc(L.tip)}</div>
    <div class="abc-ex"><span class="emo">${L.emoji}</span><span class="abc-word ar">${spelled(L.word, L)}</span><span class="fr">${esc(L.fr)}</span>
      <button class="speak" data-abc-word="${esc(L.l)}" aria-label="Écouter le mot">🔊</button></div>
  </div>`;
}

const RA = {
  abcCard(ex, ready) {
    const L = ex.L;
    const el = h(`<div><h1>Nouvelle lettre</h1>${letterCardHtml(L)}</div>`);
    bindAbc(el); setTimeout(() => sayName(L), 250); ready(true, 'Continuer');
    return { el, check: () => ({ ok: true, silent: true }) };
  },
  /** On entend le nom, on choisit la lettre (parmi ses sœurs). */
  abcHear(ex, ready) {
    const L = ex.L, opts = options(L, ex.pool);
    const el = h(`<div><h1>Quelle lettre entends-tu ?</h1><div class="bigspeak">${nameBtn(L)}</div>
      <div class="choices grid abc-choices">${opts.map((o, i) => `<button class="choice" data-i="${i}"><span class="abc-l ar">${esc(o.l)}</span></button>`).join('')}</div></div>`);
    bindAbc(el); setTimeout(() => sayName(L), 300);
    const verdict = choose(el, ready, opts, o => o === L);
    return { el, check: () => ({ ok: verdict(), sol: `<span class="ar abc-sol">${esc(L.l)}</span> ${esc(L.nameLat)}` }) };
  },
  /** On voit la lettre, on choisit son nom. */
  abcName(ex, ready) {
    const L = ex.L, opts = options(L, ex.pool);
    const el = h(`<div><h1>Comment s'appelle cette lettre ?</h1>${big(L)}
      <div class="choices">${opts.map((o, i) => `<button class="choice" data-i="${i}"><b>${esc(o.nameLat)}</b><span class="muted"> · ${esc(o.lat)}</span></button>`).join('')}</div></div>`);
    const verdict = choose(el, ready, opts, o => o === L, o => sayName(o));
    return { el, check: () => ({ ok: verdict(), sol: `${esc(L.nameLat)} (${esc(L.son)})` }) };
  },
  /** On lit le nom et le son, on trouve la lettre parmi celles qui se ressemblent. */
  abcDots(ex, ready) {
    const L = ex.L, opts = options(L, ex.pool);
    const el = h(`<div><h1>Trouve « ${esc(L.nameLat)} »</h1><p class="muted center">${esc(L.son)}</p>
      <div class="choices grid abc-choices">${opts.map((o, i) => `<button class="choice" data-i="${i}"><span class="abc-l ar">${esc(o.l)}</span></button>`).join('')}</div></div>`);
    const verdict = choose(el, ready, opts, o => o === L, o => sayName(o));
    return { el, check: () => ({ ok: verdict(), sol: `<span class="ar abc-sol">${esc(L.l)}</span> ${esc(L.tip)}` }) };
  },
  /** La forme de la lettre au début, au milieu ou à la fin d'un mot. */
  abcForm(ex, ready) {
    const L = ex.L, where = L.joins ? pick(['ini', 'med', 'fin']) : 'fin';
    const label = { ini: 'au début', med: 'au milieu', fin: 'à la fin' }[where];
    const f = { ini, med, fin }[where];
    const opts = options(L, ex.pool);
    const el = h(`<div><h1>« ${esc(L.nameLat)} » ${label} d'un mot</h1><p class="muted center">Laquelle est la bonne forme ?</p>
      <div class="choices grid abc-choices">${opts.map((o, i) => `<button class="choice" data-i="${i}"><span class="abc-l ar">${esc(f(o))}</span></button>`).join('')}</div></div>`);
    const verdict = choose(el, ready, opts, o => o === L, o => sayName(o));
    return { el, check: () => ({ ok: verdict(), sol: `<span class="ar abc-sol">${esc(f(L))}</span>` }) };
  },
  /** Repérer la lettre dans un mot. */
  abcFind(ex, ready) {
    const L = ex.L, W = ex.W;
    const el = h(`<div class="abc-find"><h1>Touche « ${esc(L.nameLat)} » dans le mot</h1>
      <div class="abc-ex"><span class="emo">${W.emoji}</span><span class="fr">${esc(W.fr)}</span><button class="speak" data-abc-word="${esc(W.l)}" aria-label="Écouter le mot">🔊</button></div>
      <div class="abc-tapword ar">${spelled(W.word, null, 'abc-t')}</div></div>`);
    bindAbc(el);
    const cs = clusters(W.word);
    el.querySelectorAll('.abc-t').forEach(s => { s.dataset.hit = same(cs[+s.dataset.i], L) ? 1 : ''; });
    let picked = null;
    el.querySelectorAll('.abc-t').forEach(s => s.addEventListener('click', () => {
      el.querySelectorAll('.abc-t').forEach(x => x.classList.remove('sel')); s.classList.add('sel'); picked = s; sfx.tap?.(); ready(true);
    }));
    return { el, check: () => {
      const ok = !!picked?.dataset.hit;
      el.querySelectorAll('.abc-t').forEach(s => { if (s.dataset.hit) s.classList.add('ok'); else if (s === picked) s.classList.add('bad'); });
      return { ok, sol: `<span class="ar abc-sol">${spelled(W.word, L)}</span>` };
    } };
  },
  /** Par quelle lettre commence ce mot ? */
  abcWord(ex, ready) {
    const L = ex.L, opts = options(L, ex.pool);
    const el = h(`<div class="abc-exo"><h1>Par quelle lettre commence ce mot ?</h1>
      <div class="abc-ex"><span class="emo">${L.emoji}</span><span class="abc-word ar">${esc(L.word)}</span><span class="fr">${esc(L.fr)}</span><button class="speak" data-abc-word="${esc(L.l)}" aria-label="Écouter le mot">🔊</button></div>
      <div class="choices grid abc-choices">${opts.map((o, i) => `<button class="choice" data-i="${i}"><span class="abc-l ar">${esc(o.l)}</span></button>`).join('')}</div></div>`);
    bindAbc(el); setTimeout(() => sayWord(L), 300);
    const verdict = choose(el, ready, opts, o => o === L, o => sayName(o));
    return { el, check: () => ({ ok: verdict(), sol: `<span class="ar abc-sol">${spelled(L.word, L)}</span>` }) };
  },
  /** Tracer la lettre au doigt : la mémoire du geste aide à la retenir. */
  abcTrace(ex, ready, api) {
    const L = ex.L;
    const el = h(`<div><h1>Trace « ${esc(L.nameLat)} » avec ton doigt</h1>
      <div class="abc-trace"><canvas class="m"></canvas><canvas class="d"></canvas></div>
      <div class="row center"><button class="btn small ghost" data-clear>Effacer</button>${nameBtn(L)}</div>
      <div style="text-align:center;margin-top:6px"><button class="link" data-skip>Je ne peux pas maintenant</button></div></div>`);
    bindAbc(el);
    const box = el.querySelector('.abc-trace'), cm = el.querySelector('canvas.m'), cd = el.querySelector('canvas.d');
    let W = 0, dpr = 1, drawn = false;
    const font = px => `700 ${px}px "Naskh","Noto Naskh Arabic",serif`;
    const model = (ctx, color) => {
      ctx.save(); ctx.setTransform(dpr, 0, 0, dpr, 0, 0); ctx.clearRect(0, 0, W, W);
      ctx.font = font(W * 0.62); ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.direction = 'rtl';
      ctx.fillStyle = color; ctx.fillText(L.l, W / 2, W * 0.5); ctx.restore();
    };
    const setup = () => {
      W = Math.min(box.clientWidth || 300, 340); dpr = window.devicePixelRatio || 1;
      for (const c of [cm, cd]) { c.width = W * dpr; c.height = W * dpr; c.style.width = c.style.height = W + 'px'; }
      model(cm.getContext('2d'), 'rgba(34,181,115,.22)');
    };
    const ctx = cd.getContext('2d');
    let last = null;
    const at = e => { const r = cd.getBoundingClientRect(); return [(e.clientX - r.left), (e.clientY - r.top)]; };
    cd.addEventListener('pointerdown', e => { cd.setPointerCapture(e.pointerId); last = at(e); });
    cd.addEventListener('pointermove', e => {
      if (!last) return;
      const p = at(e);
      ctx.save(); ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.strokeStyle = '#1D72A6'; ctx.lineWidth = W * 0.07; ctx.lineCap = ctx.lineJoin = 'round';
      ctx.beginPath(); ctx.moveTo(...last); ctx.lineTo(...p); ctx.stroke(); ctx.restore();
      last = p; if (!drawn) { drawn = true; ready(true); }
    });
    const up = () => { last = null; };
    cd.addEventListener('pointerup', up); cd.addEventListener('pointercancel', up);
    el.querySelector('[data-clear]').onclick = () => { ctx.clearRect(0, 0, cd.width, cd.height); drawn = false; ready(false); };
    el.querySelector('[data-skip]').onclick = () => api.skip();
    requestAnimationFrame(setup);
    ready(false);
    return { el, check: () => {
      // Couverture : part de la lettre recouverte par le tracé ; précision : part du tracé posée sur la lettre (élargie).
      const N = 80, off = new OffscreenCanvas(N, N), o = off.getContext('2d');
      const mask = (draw) => { o.clearRect(0, 0, N, N); draw(); return o.getImageData(0, 0, N, N).data; };
      const sc = N / W;
      const glyph = mask(() => { o.font = font(N * 0.62); o.textAlign = 'center'; o.textBaseline = 'middle'; o.direction = 'rtl'; o.fillStyle = '#000'; o.fillText(L.l, N / 2, N * 0.5); });
      const wide = mask(() => { o.font = font(N * 0.62); o.textAlign = 'center'; o.textBaseline = 'middle'; o.direction = 'rtl'; o.lineWidth = N * 0.12; o.strokeStyle = '#000'; o.fillStyle = '#000'; o.fillText(L.l, N / 2, N * 0.5); o.strokeText(L.l, N / 2, N * 0.5); });
      const ink = mask(() => { o.drawImage(cd, 0, 0, N, N); });
      let g = 0, gc = 0, d = 0, dc = 0;
      for (let i = 3; i < glyph.length; i += 4) {
        if (glyph[i] > 60) { g++; if (ink[i] > 30) gc++; }
        if (ink[i] > 30) { d++; if (wide[i] > 30) dc++; }
      }
      const cover = g ? gc / g : 0, prec = d ? dc / d : 0, ok = cover >= 0.5 && prec >= 0.6;
      return { ok, noHeart: true, sol: `<span class="ar abc-sol">${esc(L.l)}</span> ${ok ? '' : cover < 0.5 ? 'Suis bien toute la forme verte.' : 'Reste sur la forme verte.'}` };
    } };
  },
};
addRenderers(RA);

/* ---------- construction d'une étape ---------- */
export function buildEtape(i) {
  const E = ETAPES[i], pool = seenUpTo(i).filter(L => !L.extra), ex = [];
  const push = (type, L, extra = {}) => ex.push({ type, L, pool: pool.length >= 4 ? pool : CORE, words: [{ id: L.id }], ...extra });
  if (E.final) {
    weakest(CORE, 20).forEach((L, k) => push(['abcHear', 'abcName', 'abcForm', 'abcWord', 'abcDots'][k % 5], L));
    return shuffle(ex);
  }
  const fresh = E.review ? E.letters.filter(L => !ETAPES.slice(0, i).some(e => e.letters.includes(L))) : E.letters;
  for (const L of fresh) {
    push('abcCard', L);
    push(L.extra ? 'abcWord' : 'abcHear', L);
    if (!L.extra) push('abcDots', L);
  }
  const all = E.letters.filter(L => !L.extra);
  shuffle(all).forEach((L, k) => {
    push(['abcName', 'abcForm', 'abcWord'][k % 3], L);
    const W = LETTERS.find(x => x !== L && !x.extra && clusters(x.word).some(c => same(c, L))) || L;
    if (k < 3) push('abcFind', L, { W });
  });
  shuffle(all).slice(0, 2).forEach(L => push('abcTrace', L));
  // Révision des lettres déjà vues les plus fragiles.
  const old = seenUpTo(i - 1).filter(L => !L.extra && !E.letters.includes(L));
  weakest(old, Math.min(4, old.length)).forEach((L, k) => push(k % 2 ? 'abcName' : 'abcHear', L));
  // Les présentations d'abord, dans l'ordre ; le reste mélangé.
  const cards = ex.filter(x => x.type === 'abcCard'), rest = ex.filter(x => x.type !== 'abcCard');
  const out = [];
  cards.forEach(c => { out.push(c); const i2 = rest.findIndex(x => x.L === c.L && x.type !== 'abcTrace'); if (i2 >= 0) out.push(...rest.splice(i2, 1)); });
  // Une dizaine de minutes : 22 exercices au plus, en gardant au moins un tracé.
  const room = Math.max(0, 22 - out.length), trace = rest.filter(x => x.type === 'abcTrace').slice(0, 1);
  const others = shuffle(rest.filter(x => !trace.includes(x))).slice(0, Math.max(0, room - trace.length));
  return [...out, ...shuffle([...others, ...trace])];
}

/* ---------- onglet ---------- */
const isDone = E => !!store.me?.done?.[E.id];
const etapeState = (E, k) => (isDone(E) ? 'done' : store.settings.unlockAll || k === 0 || isDone(ETAPES[k - 1]) ? 'open' : 'locked');
export const known = () => CORE.filter(L => strength(L) >= 3).length;

export function abcTab(main, { start, flash }) {
  // 1. Le tableau : toucher une lettre la lit ; « Réciter » lit tout l'alphabet en allumant chaque lettre.
  main.append(h(`<div class="card abc-board">
    <div class="abc-sticky"><div class="abc-scene" aria-live="polite">
      <div class="abc-now ar"></div>
      <div class="abc-info">
        <div class="l1"><b class="lt"></b><span class="ar nm"></span></div>
        <div class="l2"></div>
        <div class="l3"><span class="em"></span><span class="ar wd"></span><span class="fr"></span></div>
        <button type="button" class="link l4">Voir la fiche</button>
      </div>
    </div>
    <div class="abc-ctrl">
      <button class="btn blue" data-recite><span class="a">▶ Réciter l'alphabet</span><span class="b">⏸ Arrêter</span></button>
      <label class="abc-opt"><input type="checkbox" data-slow> 🐢 Lent</label>
      <label class="abc-opt"><input type="checkbox" data-echo> Répète après moi</label>
    </div></div>
    <div class="abc-rows">${GROUPS.map((g, gi) => `<div class="abc-row" data-g="${gi}"><button class="abc-play" data-g="${gi}" aria-label="Réciter ce groupe">▶</button>${[...g].map(c => tile(byL[c])).join('')}</div>`).join('')}</div>
    <p class="muted abc-bonus-t">Trois signes à connaître aussi :</p>
    <div class="abc-grid bonus">${LETTERS.filter(L => L.extra).map(L => tile(L)).join('')}</div>
  </div>`));
  const board = main.querySelector('.abc-board'), scene = board.querySelector('.abc-scene');
  // L'encadré garde sa structure et ses dimensions : seuls les textes changent (aucun saut visuel).
  const slot = k => scene.querySelector(k);
  let current = CORE[0];
  const setName = txt => { const n = document.createElement('span'); n.className = 'ar nm'; n.textContent = txt; slot('.nm').replaceWith(n); };
  const show = L => {
    current = L;
    scene.classList.remove('chunk');
    slot('.abc-now').textContent = L.l;
    setName(L.name); slot('.lt').textContent = L.nameLat;
    slot('.l2').textContent = L.son;
    slot('.em').textContent = L.emoji; slot('.wd').textContent = L.word; slot('.fr').textContent = L.fr;
    slot('.l4').style.visibility = 'visible';
    board.querySelectorAll('.abc-tile').forEach(t => t.classList.toggle('now', t.dataset.l === L.l));
  };
  const showChunk = gi => {
    scene.classList.add('chunk');
    slot('.abc-now').textContent = [...GROUPS[gi]].join(' ');
    setName(''); slot('.lt').textContent = 'À toi !';
    slot('.l2').textContent = 'Redis à voix haute : ' + [...GROUPS[gi]].map(c => byL[c].nameLat).join(', ');
    slot('.em').textContent = '🗣️'; slot('.wd').textContent = ''; slot('.fr').textContent = '';
    slot('.l4').style.visibility = 'hidden';
    board.querySelectorAll('.abc-tile.now').forEach(t => t.classList.remove('now'));
  };
  slot('.l4').onclick = () => { stopRecite(); openLetter(current); };
  // Fin ou arrêt de la récitation : l'encadré revient sur la dernière lettre dite.
  afterRecite = () => { board.querySelectorAll('.abc-row.echo').forEach(r => r.classList.remove('echo')); if (scene.isConnected) show(current); };
  // L'encadré reste visible sous la barre du haut pendant que les lignes défilent.
  const top = document.querySelector('.topbar')?.offsetHeight || 64;
  board.style.setProperty('--stick', top + 'px');
  requestAnimationFrame(() => board.style.setProperty('--sticky-h', (board.querySelector('.abc-sticky').offsetHeight + 8) + 'px'));
  show(CORE[0]);
  board.querySelectorAll('.abc-tile').forEach(t => t.onclick = () => {
    stopRecite();
    const L = byL[t.dataset.l]; show(L);
    tts.speak(L.name, { slow: board.querySelector('[data-slow]').checked });
  });
  const btn = board.querySelector('[data-recite]');
  const opt = k => board.querySelector(`[data-${k}]`).checked;
  // Récitation par paquets (comme la chanson de l'alphabet) : chaque lettre s'allume pendant qu'elle est dite,
  // à un rythme régulier ; en « Répète après moi », l'enfant redit le paquet entier pendant qu'il reste allumé.
  const recite = async groups => {
    stopRecite();
    const tok = reciting = { stop: false, btn };
    btn.classList.add('on');
    const sleep = ms => new Promise(r => setTimeout(r, ms));
    for (const gi of groups) {
      const row = board.querySelector(`.abc-row[data-g="${gi}"]`);
      row.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
      for (const c of GROUPS[gi]) {
        if (tok.stop || !btn.isConnected) break;
        const L = byL[c], t0 = performance.now();
        show(L);
        await tts.speak(L.name, { slow: opt('slow') });
        await sleep(Math.max(150, (opt('slow') ? 1500 : 950) - (performance.now() - t0)));
      }
      if (tok.stop || !btn.isConnected) break;
      if (opt('echo')) {
        row.classList.add('echo'); showChunk(gi);
        await sleep(GROUPS[gi].length * (opt('slow') ? 1100 : 800) + 700);
        row.classList.remove('echo');
      } else await sleep(450);
    }
    if (reciting === tok) { reciting = null; btn.classList.remove('on'); afterRecite?.(); }
  };
  btn.onclick = () => (reciting ? stopRecite() : recite(GROUPS.map((_, i) => i)));
  board.querySelectorAll('.abc-play').forEach(b => b.onclick = () => recite([+b.dataset.g]));

  // 2. Apprendre : progression, étapes, défi éclair.
  const next = ETAPES.findIndex((E, k) => etapeState(E, k) === 'open');
  const n = known();
  main.append(h(`<div class="card abc-hero">${mascot('happy')}<div style="flex:1">
      <h2>Apprendre par cœur</h2>
      <p class="muted" style="margin:4px 0 10px">9 étapes, par familles de lettres qui se ressemblent. 10 minutes par jour suffisent.</p>
      <div class="abc-meter"><i style="width:${Math.round(100 * n / 28)}%"></i></div>
      <p class="muted" style="margin:6px 0 12px"><b>${n}</b> lettres sur 28 bien connues</p>
      <div class="row" style="justify-content:flex-start">${next >= 0 ? `<button class="btn blue" data-go="${next}">${isDone(ETAPES[0]) ? 'Continuer' : 'Commencer'} : étape ${next + 1}</button>` : ''}
      <button class="btn ghost" data-flash ${isDone(ETAPES[0]) ? '' : 'disabled title="Après l\u2019étape 1"'}>⚡ Défi éclair</button></div>
    </div></div>`));
  main.append(h('<h3 class="section-t">Les étapes</h3>'));
  main.append(h(`<div class="abc-steps">${ETAPES.map((E, k) => { const st = etapeState(E, k); return `<button class="card abc-step ${st}" data-go="${k}" ${st === 'locked' ? 'disabled' : ''}>
      <span class="num">${st === 'done' ? '✓' : st === 'locked' ? '🔒' : k + 1}</span>
      <span class="t">${esc(E.t)}</span><span class="ls ar">${E.final ? 'أ ب ت … ي' : E.letters.map(L => esc(L.l)).join(' ')}</span></button>`; }).join('')}</div>`));
  main.querySelectorAll('[data-go]').forEach(b => b.onclick = () => { stopRecite(); start(+b.dataset.go); });
  main.querySelector('[data-flash]')?.addEventListener('click', () => { stopRecite(); flash(); });
}
const tile = L => `<button class="abc-tile s${Math.min(5, strength(L))}${L.extra ? ' extra' : ''}" data-l="${esc(L.l)}" aria-label="${esc(L.nameLat)}"><span class="ar">${esc(L.l)}</span><small>${esc(L.nameLat)}</small></button>`;
let reciting = null, afterRecite = null;
export function stopRecite() {
  if (!reciting) return;
  reciting.stop = true; reciting.btn.classList.remove('on'); reciting = null; tts.stop(); afterRecite?.();
}

export function openLetter(L) {
  const host = h(`<div class="modal-letter">${letterCardHtml(L)}</div>`);
  bindAbc(host);
  const m = modal(`<div class="abc-modal"></div><div class="row"><button class="btn ghost" data-x>Fermer</button></div>`);
  m.querySelector('.abc-modal').append(host);
  m.querySelector('[data-x]').onclick = () => m.close();
  sayName(L);
}

/* ---------- défi éclair : 60 secondes, reconnaître un maximum de lettres ---------- */
export function flashRound(onEnd) {
  const pool = seenUpTo(ETAPES.findIndex((E, k) => etapeState(E, k) !== 'done') - 1).filter(L => !L.extra);
  const letters = pool.length >= 4 ? pool : CORE.slice(0, 4);
  const key = `ar.abcBest.${store.me.id}`;
  const best = +(localStorage.getItem(key) || 0);
  const root = h(`<div class="lesson abc-flash"><div class="lesson-top"><button class="iconbtn" data-quit aria-label="Quitter">✕</button>
      <div class="bar"><i style="width:100%"></i></div><div class="stat">⚡ <span data-sc>0</span></div></div>
    <div class="ex"><h1>Touche la lettre que tu entends</h1><div class="bigspeak"><button class="speak" data-rep aria-label="Réécouter">🔊</button></div>
      <div class="choices grid abc-choices" data-ch></div><p class="muted center">Record : ${best}</p></div></div>`);
  document.body.append(root);
  const bar = root.querySelector('.bar i'), sc = root.querySelector('[data-sc]'), ch = root.querySelector('[data-ch]');
  let score = 0, cur = null, t0 = performance.now(), over = false;
  const T = 60000;
  const round = () => {
    cur = weakest(letters, Math.min(6, letters.length))[Math.floor(Math.random() * Math.min(6, letters.length))];
    const opts = options(cur, letters);
    ch.innerHTML = opts.map((o, i) => `<button class="choice" data-i="${i}"><span class="abc-l ar">${esc(o.l)}</span></button>`).join('');
    ch.querySelectorAll('.choice').forEach(b => b.onclick = () => {
      if (over) return;
      const ok = opts[+b.dataset.i] === cur;
      store.mark(cur.id, ok);
      b.classList.add(ok ? 'ok' : 'bad'); (ok ? sfx.ok : sfx.bad)?.();
      if (ok) sc.textContent = ++score;
      setTimeout(round, ok ? 250 : 700);
    });
    sayName(cur);
  };
  root.querySelector('[data-rep]').onclick = () => cur && sayName(cur);
  const tick = () => {
    const left = Math.max(0, 1 - (performance.now() - t0) / T);
    bar.style.width = (left * 100) + '%';
    if (left > 0 && !over) requestAnimationFrame(tick); else finish(true);
  };
  const finish = (full) => {
    if (over) return; over = true; tts.stop();
    store.persist();
    if (full && score > best) localStorage.setItem(key, String(score));
    const xp = full ? Math.min(10, Math.floor(score / 2)) : 0;
    if (xp) store.addXp(xp);
    root.querySelector('.ex').innerHTML = `<div class="endscreen">${mascot(score > best && full ? 'fete' : 'happy', 'mascot-l')}
      <h1>${score} lettre${score > 1 ? 's' : ''} en une minute</h1><p class="muted">${full && score > best ? 'Nouveau record !' : `Record : ${Math.max(best, full ? score : 0)}`}${xp ? ` · ⚡ +${xp} XP` : ''}</p>
      <button class="btn block" data-close style="max-width:360px;margin:16px auto 0">Continuer</button></div>`;
    root.querySelector('[data-close]').onclick = () => { root.remove(); onEnd?.(); };
  };
  root.querySelector('[data-quit]').onclick = () => { finish(false); root.remove(); onEnd?.(); };
  round(); requestAnimationFrame(tick);
}
