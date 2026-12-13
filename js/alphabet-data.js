// Données de l'alphabet, sans dépendance : utilisées par js/alphabet.js, vérifiées par tests/alphabet.test.mjs.
// Les identifiants de progression (ab:…) sont partagés avec l'appli Android : ne jamais en renommer un.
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
// Identifiants à part quand le nom latin en donnerait un déjà pris (ت « ta » et ط « Ta »).
const IDS = { 'ط': 'tta' };
export const LETTERS = RAW.map(([l, name, nameLat, lat, son, tip, word, fr, emoji, joins, extra]) =>
  ({ id: 'ab:' + (IDS[l] || nameLat.replace(/[^a-z0-9]/gi, '').toLowerCase()), l, name, nameLat, lat, son, tip, word, fr, emoji, joins: !!joins, extra: !!extra }));

// Paquets de la récitation traditionnelle (la chanson de l'alphabet) : on retient mieux par petits groupes.
export const GROUPS = ['ابتث', 'جحخ', 'دذرز', 'سشصض', 'طظعغ', 'فقكل', 'منهوي'];
