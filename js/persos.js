// Sarah la fennec et Youssef le hérisson, animés avec Lottie (lottie-web 5.13.0, licence MIT : js/vendor).
// mascot() pose un <span class="char"> dans le HTML ; ce module l'anime dès qu'il entre dans la page,
// le fait parler pendant la lecture de son texte (data-says) et libère l'animation quand il disparaît.
import { fennecSvg } from './util.js';

const FILE = { sarah: 'fennec', youssef: 'herisson' };
/** États en boucle ; les autres jouent une fois puis restent sur leur dernière image. */
const LOOPS = new Set(['repos', 'parle', 'reflechit']);
/** Image de la pose fixe quand le système demande moins d'animations. */
const POSE = { repos: 0, parle: 28, content: 20, fete: 28, etonne: 12, triste: 45, reflechit: 46, salut: 17, niveau: 45 };

/** Le hérisson n'a pas d'animation « niveau » : il prend « content ». */
const effective = (who, state) => (who === 'youssef' && state === 'niveau' ? 'content' : state);
export const fileOf = (who, state) => `persos/${FILE[who] || FILE.sarah}_${effective(who, state)}.json`;

let lib = null;
function loadLib() {
  return lib ||= new Promise((ok, ko) => {
    if (window.lottie) return ok(window.lottie);
    const s = document.createElement('script');
    s.src = 'js/vendor/lottie.min.js';
    s.onload = () => (window.lottie ? ok(window.lottie) : ko(new Error('lottie absent')));
    s.onerror = ko;
    document.head.append(s);
  }).catch(e => { lib = null; throw e; });
}

const texts = new Map();
function loadAnim(url) {
  if (!texts.has(url)) {
    texts.set(url, fetch(url).then(r => { if (!r.ok) throw new Error(`${url} : ${r.status}`); return r.text(); })
      .catch(e => { texts.delete(url); throw e; }));
  }
  return texts.get(url);
}

const reduced = () => matchMedia('(prefers-reduced-motion: reduce)').matches;
const live = new Set();
let seq = 0;

async function mount(el) {
  const token = el._tok = ++seq;
  const who = el.dataset.who || 'sarah', state = effective(who, el.dataset.state || 'content');
  try {
    const [lottie, txt] = await Promise.all([loadLib(), loadAnim(fileOf(who, state))]);
    if (el._tok !== token) return;
    if (!el.isConnected) { el._tok = 0; return; }
    // destroy() vide le conteneur : on retire l'ancienne animation avant de poser la nouvelle (même tâche, pas de clignotement).
    el._anim?.destroy();
    el.textContent = '';
    const still = reduced();
    const anim = lottie.loadAnimation({
      container: el, renderer: 'svg', loop: LOOPS.has(state), autoplay: !still,
      animationData: JSON.parse(txt), rendererSettings: { preserveAspectRatio: 'xMidYMid meet' },
    });
    if (still) anim.goToAndStop(POSE[state] ?? 0, true);
    el._anim = anim; live.add(el);
  } catch (e) {
    console.warn('personnage', e);
    if (el._tok === token && !el._anim && !el.firstChild && who === 'sarah') el.innerHTML = fennecSvg(el.dataset.state);
  }
}

function setState(el, state) {
  if (el.dataset.state === state) return;
  el.dataset.state = state;
  mount(el);
}

function scan(node) {
  if (node.nodeType !== 1) return;
  if (node.matches('.char')) { if (!node._tok) mount(node); return; }
  node.querySelectorAll('.char').forEach(el => { if (!el._tok) mount(el); });
}

new MutationObserver(ms => {
  for (const m of ms) m.addedNodes.forEach(scan);
  for (const el of live) {
    if (!el.isConnected) { el._anim?.destroy(); el._anim = null; el._tok = 0; live.delete(el); }
  }
}).observe(document.documentElement, { childList: true, subtree: true });
if (document.body) scan(document.body);

// Le personnage dont le texte est lu passe en « parle », puis revient à son état.
document.addEventListener('voix', e => {
  const { text, on } = e.detail || {};
  const t = String(text || '').trim();
  document.querySelectorAll('.char[data-says]').forEach(el => {
    if (el.dataset.says.trim() !== t) return;
    el.dataset.state0 ??= el.dataset.state;
    setState(el, on ? 'parle' : el.dataset.state0);
  });
});
