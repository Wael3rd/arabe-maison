// Bascule « Littéraire | Tunisien » : un mot ou une réplique s'affiche et se lit dans l'une ou l'autre langue.
// Le choix est commun à toute l'appli (réglage « view ») : basculer une carte bascule aussi les listes.
// Pas de bascule dans les questions des exercices : elle donnerait la réponse.
import { esc } from './util.js';
import { store } from './store.js';
import { tts, lineTn } from './tts.js';

let muet = false;   // l'appareil n'a pas su lire l'arabe littéraire pendant cette visite
export const view = () => (muet || store.settings.view === 'tn' ? 'tn' : 'ar');

/** Les deux boutons. Placés dans une carte ou au-dessus d'une liste. */
export function switchHtml(cls = '') {
  const m = view();
  return `<div class="dual-switch ${cls}" data-mode="${m}" role="group" aria-label="Langue affichée">
    <button type="button" data-view="ar" aria-pressed="${m === 'ar'}">Littéraire</button>
    <button type="button" data-view="tn" aria-pressed="${m === 'tn'}">🇹🇳 Tunisien</button></div>`;
}

/** Attributs d'un bloc bilingue : ses textes .d-ar / .d-tn s'affichent selon la langue choisie. */
export function dualAttrs(ar, tn) {
  return tn ? `data-ar="${esc(ar)}" data-tn="${esc(tn)}" data-mode="${view()}"` : `data-ar="${esc(ar)}" data-mode="ar" data-solo="1"`;
}
/** Bouton 🔊 (ou 🐢) qui lit le texte affiché du bloc, avec le karaoké. */
export const dualSpeak = (slow = false) =>
  `<button type="button" class="speak${slow ? ' slow' : ''}" data-dsay="${slow ? 'slow' : ''}" aria-label="${slow ? 'Écouter lentement' : 'Écouter'}">${slow ? '🐢' : '🔊'}</button>`;

/** Ligne de liste (guide, mes mots) pour un mot. */
export function wordRow(w, extra = '') {
  return `<div class="vrow dual" ${dualAttrs(w.ar, w.tn)}><span class="emo">${w.emoji || ''}</span>
    <div class="fr">${esc(w.fr)}<small><span class="d-ar">${esc(w.lat || '')}</span><span class="d-tn">${esc(w.tnLat || '')}</span>${extra}</small></div>
    <span class="ar d-ar">${esc(w.ar)}</span>${w.tn ? `<span class="ar d-tn">${esc(w.tn)}</span>` : ''}${dualSpeak()}</div>`;
}
/** Ligne de liste pour une réplique de dialogue (le tunisien vient des enregistrements). */
export function lineRow(l) {
  const tn = lineTn(l);
  return `<div class="vrow dual line" ${dualAttrs(l.ar, tn)}><b class="who">${esc(l.who)}</b>
    <div class="fr">${esc(l.fr)}<small class="d-tn">${esc(l.tnLat || '')}</small></div>
    <span class="ar d-ar">${esc(l.ar)}</span>${tn ? `<span class="ar d-tn">${esc(tn)}</span>` : ''}${dualSpeak()}</div>`;
}

/** Texte affiché d'un bloc, et l'élément à surligner. */
function shown(box) {
  const m = box.dataset.solo ? 'ar' : box.dataset.mode;
  const text = m === 'tn' ? box.dataset.tn : box.dataset.ar;
  const el = [...box.querySelectorAll(m === 'tn' ? '.ar.d-tn' : '.ar.d-ar')].find(e => e.closest('.dual') === box);
  return { text, el };
}
/** Lit le texte affiché d'un bloc bilingue. */
export function speakBox(box, slow = false) {
  const { text, el } = shown(box);
  if (text) tts.speak(text, { el, slow });
}

/** Change la langue affichée partout. */
export function setView(m, { save = true } = {}) {
  if (save) { store.settings.view = m; store.saveSettings(); }
  document.querySelectorAll('.dual:not([data-solo])').forEach(d => { d.dataset.mode = m; });
  document.querySelectorAll('.dual-switch').forEach(s => {
    s.dataset.mode = m;
    s.querySelectorAll('[data-view]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.view === m)));
  });
}

document.addEventListener('click', e => {
  const v = e.target.closest('[data-view]');
  if (v) {
    e.stopPropagation();
    if (view() === v.dataset.view) return;
    muet = false;   // choix explicite de l'enfant ou du parent
    setView(v.dataset.view);
    // Dans une carte, on fait entendre tout de suite l'autre langue.
    const card = v.closest('.dual-switch')?.closest('.dual');
    if (card) speakBox(card);
    return;
  }
  const s = e.target.closest('[data-dsay]');
  if (s) {
    e.stopPropagation();
    const box = s.closest('.dual');
    if (box) speakBox(box, s.dataset.dsay === 'slow');
  }
}, true);

// Appareil incapable de lire l'arabe littéraire : on affiche le tunisien, qu'on entend vraiment.
document.addEventListener('ar-muet', () => { muet = true; setView('tn', { save: false }); });
