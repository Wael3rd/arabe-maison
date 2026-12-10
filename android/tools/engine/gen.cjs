// Harnais Node : génère les fixtures des tests Kotlin à partir du VRAI code de la PWA.
// Les fonctions de js/util.js et js/engine.js sont extraites telles quelles (texte identique, aucune recopie
// à la main) puis évaluées sans les modules qui touchent au DOM.
//   node gen.cjs               -> node-ids.txt, text-fixture.json
//   node gen.cjs --permanent   -> en plus permanent-ids.txt (à ne refaire que pour AJOUTER des identifiants)
const fs = require('fs');
const path = require('path');
const root = path.resolve(__dirname, '../../..');
const out = path.resolve(__dirname, '../../app/src/test/resources');
fs.mkdirSync(out, { recursive: true });
const read = f => fs.readFileSync(path.join(root, f), 'utf8');

function between(src, from, to) {
  const a = src.indexOf(from);
  const b = src.indexOf(to, a);
  if (a < 0 || b < 0) throw new Error('repère introuvable : ' + from + ' / ' + to);
  return src.slice(a, b);
}
const strip = s => s.replace(/^export /gm, '');

const util = read('js/util.js');
const utilSrc = strip(
  between(util, '/* ---------- normalisation pour comparer', '/* ---------- mini markdown') +
  between(util, 'const NUM = {', '/** Journal des dernières'));
const T = new Function(utilSrc + '\nreturn { normAr, normFr, similarity, arLetters, tokensAr, tokensFr, speechMatch };')();

const eng = read('js/engine.js');
const engSrc = strip(between(eng, 'const NODE_ICON', 'export function allNodes'));
const E = new Function(engSrc + '\nreturn { unitNodes };')();

const content = JSON.parse(read('content.json'));
const nodes = content.units.flatMap(u => E.unitNodes(u));

// ---- 1. identifiants d'étapes
const nodeLines = nodes.map(n => [n.id, n.type, n.label, n.day].join('|'));
fs.writeFileSync(path.join(out, 'node-ids.txt'), nodeLines.join('\n') + '\n');

// ---- 2. fixture du texte
const strings = new Set();
const add = s => { if (typeof s === 'string' && s.length) strings.add(s); };
const words = content.units.flatMap(u => u.vocab || []);
const lines = content.units.flatMap(u => u.dialogue || []);
for (const w of words) ['ar', 'tn', 'fr', 'lat', 'tnLat'].forEach(k => add(w[k]));
for (const l of lines) ['ar', 'tn', 'fr', 'tnLat'].forEach(k => add(l[k]));
// cas limites écrits à la main
['  ', 'À l\'école ! Où ça ?', 'Ça va, très bien.', 'ÉLÈVE  naïve', 'مَرْحَبًا،  كَيْفَ حَالُكَ؟', 'ـي', 'أَنَا بِخَيْرٍ.', 'اِسْمِي : وَلِيد ؟', 'آ إ أ ٱ ى ة ؤ ئ ء', '، . ؟ !', 'l’eau', 'ﷲ', 'سَلَامٌ/سَلامٌ'].forEach(add);
const list = [...strings];
const fixture = {
  strings: list.map(s => ({ s, normAr: T.normAr(s), normFr: T.normFr(s), letters: T.arLetters(s), tokensAr: T.tokensAr(s), tokensFr: T.tokensFr(s) })),
  similarity: [],
  speech: [],
};
const norms = list.map(T.normAr);
for (let i = 0; i < list.length; i++) {
  const pairs = [[list[i], list[i]], [list[i], list[(i + 1) % list.length]], [norms[i], norms[(i * 7 + 3) % list.length]]];
  for (const [a, b] of pairs) fixture.similarity.push({ a, b, v: T.similarity(a, b) });
}
const sp = (alts, ar, lat = '') => fixture.speech.push({ alts, ar, lat, r: T.speechMatch(alts, ar, lat) });
for (const w of words) {
  if (!w.ar) continue;
  const bare = T.normAr(w.ar);
  sp([w.ar], w.ar, w.lat);
  sp([bare], w.ar, w.lat);
  sp([bare.slice(0, -1)], w.ar, w.lat);
  sp([bare.replace(/ا/g, '').replace(/^ال/, '')], w.ar, w.lat);
  sp(['xx', bare, 'yy'], w.ar, w.lat);
  sp([bare.replace(/س/g, 'ث').replace(/ز/g, 'ذ'), 'اه'], w.ar, w.lat);
  sp(['كلمة ' + bare + ' اخرى'], w.ar, w.lat);
  if (w.lat) { sp([w.lat], w.ar, w.lat); sp([w.lat.toLowerCase().replace(/ou/g, 'o')], w.ar, w.lat); sp(['Bonjour'], w.ar, w.lat); sp([w.lat.replace(/[aeiou]/g, '')], w.ar, w.lat); }
}
const numWords = words.filter(w => w.ar).slice(0, 60);
for (const w of numWords) for (let n = 0; n <= 13; n++) {
  sp([String(n)], w.ar, w.lat);
  sp([String(n).replace(/\d/g, d => '٠١٢٣٤٥٦٧٨٩'[d])], w.ar, w.lat);
}
for (const [alts, ar, lat] of [
  [['1 2'], 'وَاحِدٌ اثْنَانِ'], [['3 4 5'], 'ثَلَاثَةٌ أَرْبَعَةٌ خَمْسَةٌ'], [['12'], 'اثْنَا عَشَرَ'], [['11'], 'أَحَدَ عَشَرَ'],
  [['عشرة 9'], 'تِسْعَةٌ'], [['007'], 'سَبْعَةٌ'], [['99999999999999999999'], 'تِسْعَةٌ'], [['', ' '], 'تِسْعَةٌ'], [[], 'تِسْعَةٌ'],
  [['صباح الخير', 'sabah el khir'], 'صَبَاحُ الْخَيْرِ / صَبَاحُ النُّورِ', 'sabaahu l-khayr / sabaahu n-nuur'],
  [['صباح النور'], 'صَبَاحُ الْخَيْرِ / صَبَاحُ النُّورِ'], [['sabah'], 'صَبَاحُ الْخَيْرِ / صَبَاحُ النُّورِ', 'sabaahu l-khayr / sabaahu n-nuur'],
  [['والكتاب', 'لكتاب'], 'الْكِتَابُ'], [['كتاب'], 'وَالْكِتَابُ'], [['ثلاثة'], 'سَلَاثَةٌ'],
]) sp(alts, ar, lat || "");
fs.writeFileSync(path.join(out, 'text-fixture.json'), JSON.stringify(fixture));

// ---- 3. identifiants permanents (génération explicite seulement)
if (process.argv.includes('--permanent')) {
  const ids = [
    ...content.units.map(u => 'unit ' + u.id),
    ...words.map(w => 'word ' + w.id),
    ...nodes.map(n => 'node ' + n.id),
  ];
  fs.writeFileSync(path.join(out, 'permanent-ids.txt'), ids.join('\n') + '\n');
}
console.log(`étapes: ${nodes.length}, chaînes: ${list.length}, similarités: ${fixture.similarity.length}, voix: ${fixture.speech.length}`);
