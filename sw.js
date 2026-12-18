// Service worker : l'appli marche hors ligne ; content.json est toujours rafraîchi quand le réseau est là.
const VERSION = 'arabe-v18';
const SHELL = [
  './', 'index.html', 'manifest.webmanifest', 'css/app.css',
  'js/app.js', 'js/engine.js', 'js/parent.js', 'js/store.js', 'js/tts.js', 'js/util.js', 'js/sync.js', 'js/cloud.js', 'js/relay.js', 'js/firebase-config.js',
  'js/persos.js', 'js/dual.js', 'js/alphabet.js', 'js/alphabet-data.js', 'js/vendor/lottie.min.js',
  'content.json', 'icons/icon-192.png', 'icons/icon-512.png',
  'fonts/noto-naskh-arabic-arabic-400-normal.woff2', 'fonts/noto-naskh-arabic-arabic-700-normal.woff2',
  'fonts/nunito-latin-400-normal.woff2', 'fonts/nunito-latin-700-normal.woff2',
  'fonts/nunito-latin-800-normal.woff2', 'fonts/nunito-latin-900-normal.woff2',
];

// Personnages et voix tunisiennes : mis en cache à l'installation pour marcher hors ligne,
// sans bloquer l'installation si un fichier manque (l'appli lit alors avec la voix de l'appareil).
const PERSOS = ['repos', 'parle', 'content', 'fete', 'etonne', 'triste', 'reflechit', 'salut', 'niveau']
  .flatMap(s => ['fennec', ...(s === 'niveau' ? [] : ['herisson'])].map(w => `persos/${w}_${s}.json`));
async function cacheMedia(c) {
  try {
    await c.addAll(PERSOS.map(fresh));
    for (const dir of ['tn', 'ar']) {
      const r = await fetch(`audio/${dir}/index.json`, { cache: 'no-cache' });
      if (!r.ok) continue;
      const ix = await r.json();
      await c.addAll([...new Set(Object.values(ix.byText || {}))].map(id => fresh(`audio/${dir}/${id}.mp3?v=${ix.v}`)));
    }
  } catch (err) { console.warn('cache des voix et personnages incomplet', err); }
}
// Toujours depuis le serveur, jamais depuis le cache HTTP du navigateur : sinon une copie hors ligne
// toute neuve pourrait mélanger des fichiers de l'ancienne version et de la nouvelle.
const fresh = u => new Request(u, { cache: 'reload' });
self.addEventListener('install', e => {
  e.waitUntil(caches.open(VERSION).then(c => c.addAll(SHELL.map(fresh)).then(() => cacheMedia(c))).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== VERSION).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin) return;
  // Relais du jeton : toujours le réseau, jamais le cache.
  if (url.pathname.endsWith('relais-jeton.json')) return;
  // Contenu et code : réseau d'abord (mises à jour immédiates), cache si hors ligne.
  if (/content\.json$|audio\/(tn|ar)\/index\.json$|\.js$|\.css$|\.html$|\/$/.test(url.pathname)) {
    // no-cache : le serveur confirme chaque fichier (réponse 304 légère s'il n'a pas changé), donc tout le code vient de la même version.
    e.respondWith(fetch(e.request, { cache: 'no-cache' }).then(r => {
      const copy = r.clone(); caches.open(VERSION).then(c => c.put(e.request, copy)); return r;
    }).catch(() => caches.match(e.request, { ignoreSearch: true }).then(r => r || caches.match('index.html'))));
    return;
  }
  // Polices, icônes : cache d'abord.
  e.respondWith(caches.match(e.request).then(r => r || fetch(e.request).then(res => {
    const copy = res.clone(); caches.open(VERSION).then(c => c.put(e.request, copy)); return res;
  })));
});
