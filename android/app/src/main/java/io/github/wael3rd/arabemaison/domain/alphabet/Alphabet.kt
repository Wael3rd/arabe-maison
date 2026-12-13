package io.github.wael3rd.arabemaison.domain.alphabet

import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat

/**
 * Une lettre de l'alphabet (js/alphabet-data.js). [id] : identifiant de progression dans Profile.words,
 * partagé avec la version web : ne jamais en renommer un. [name] : nom court lu par la voix (« bâ, tâ, râ »,
 * sans hamza finale). [joins] : s'attache à la lettre suivante. [extra] : signe bonus (pas une des 28 lettres).
 */
data class Letter(
    val id: String,
    val l: String,
    val name: String,
    val nameLat: String,
    val lat: String,
    val son: String,
    val tip: String,
    val word: String,
    val fr: String,
    val emoji: String,
    val joins: Boolean,
    val extra: Boolean = false,
)

/** Une étape de l'apprentissage (js/alphabet.js ETAPES). [fam] : familles de « sœurs » (mêmes formes, points différents). */
data class Etape(
    val i: Int,
    val id: String,
    val t: String,
    val fam: List<String>,
    val review: Boolean,
    val final: Boolean,
    val letters: List<Letter>,
)

enum class EtapeState { DONE, OPEN, LOCKED }

/** Une lettre d'un mot découpé : [text] est affichable seul (liaisons gardées par des ZWJ), [raw] est le texte d'origine. */
data class Cluster(val raw: String, val text: String, val hit: Boolean)

/** Position d'une forme dans le mot. */
enum class FormPos(val label: String) { INI("au début"), MED("au milieu"), FIN("à la fin") }

/**
 * L'alphabet arabe : 28 lettres (et 3 signes en bonus), appris par familles de formes, en 9 étapes (portage de
 * js/alphabet-data.js et js/alphabet.js). Progression : Profile.words["ab:<lettre>"] (force 0..5) et
 * Profile.done["ab:etape<n>"] ; aucun identifiant du cours (content.json) n'est touché.
 *
 * Tout est en lecture seule sur le profil : lire la force d'une lettre ne crée jamais d'entrée.
 */
object Alphabet {
    const val PREFIX = "ab:"
    const val ZWJ = "‍"

    /** Progression de l'alphabet, comptée à part de celle du cours. */
    fun isAbc(id: String): Boolean = id.startsWith(PREFIX)

    val LETTERS: List<Letter> = listOf(
        Letter("ab:alif", "ا", "أَلِفْ", "alif", "a", "« a » long, ou support d’une voyelle", "Un bâton tout droit, comme le chiffre 1.", "أَسَد", "lion", "🦁", joins = false),
        Letter("ab:ba", "ب", "بَا", "ba", "b", "« b » comme bateau", "Un bateau avec un point dessous : le passager.", "بَيْت", "maison", "🏠", joins = true),
        Letter("ab:ta", "ت", "تَا", "ta", "t", "« t » comme tapis", "Le même bateau, avec deux points au-dessus.", "تُفّاحَة", "pomme", "🍎", joins = true),
        Letter("ab:tha", "ث", "ثَا", "tha", "th", "« th » doux, langue entre les dents (comme « think »)", "Le bateau avec trois points au-dessus.", "ثَعْلَب", "renard", "🦊", joins = true),
        Letter("ab:jim", "ج", "جِيمْ", "jim", "j", "« dj » comme jean", "Un crochet avec un point dans le ventre.", "جَمَل", "chameau", "🐪", joins = true),
        Letter("ab:7a", "ح", "حَا", "7a", "7", "« h » soufflé du fond de la gorge, comme pour faire de la buée", "Le crochet sans aucun point.", "حَليب", "lait", "🥛", joins = true),
        Letter("ab:kha", "خ", "خَا", "kha", "kh", "« kh », un r raclé comme la jota espagnole", "Le crochet avec un point sur la tête.", "خُبْز", "pain", "🍞", joins = true),
        Letter("ab:dal", "د", "دَالْ", "dal", "d", "« d » comme dos", "Un petit coude.", "دُبّ", "ours", "🐻", joins = false),
        Letter("ab:dhal", "ذ", "ذَالْ", "dhal", "dh", "« th » sonore, langue entre les dents (comme « this »)", "Le petit coude avec un point dessus.", "ذُرَة", "maïs", "🌽", joins = false),
        Letter("ab:ra", "ر", "رَا", "ra", "r", "« r » roulé", "Un toboggan qui descend sous la ligne.", "رِجْل", "jambe", "🦵", joins = false),
        Letter("ab:zay", "ز", "زَايْ", "zay", "z", "« z » comme zèbre", "Le toboggan avec un point.", "زَرافَة", "girafe", "🦒", joins = false),
        Letter("ab:sin", "س", "سِينْ", "sin", "s", "« s » comme soleil", "Trois petites dents, comme des vagues.", "سَمَكَة", "poisson", "🐟", joins = true),
        Letter("ab:chin", "ش", "شِينْ", "chin", "ch", "« ch » comme chat", "Les vagues avec trois points au-dessus.", "شَمْس", "soleil", "☀️", joins = true),
        Letter("ab:sad", "ص", "صَادْ", "sad", "S", "« s » grave et épais, la bouche bien ronde", "Une boucle couchée suivie d’une petite dent.", "صابون", "savon", "🧼", joins = true),
        Letter("ab:dad", "ض", "ضَادْ", "dad", "D", "« d » grave et épais", "La même boucle, avec un point.", "ضِفْدَع", "grenouille", "🐸", joins = true),
        Letter("ab:tta", "ط", "طَا", "Ta", "T", "« t » grave et épais", "La boucle avec un bâton debout.", "طائِرَة", "avion", "✈️", joins = true),
        Letter("ab:dha", "ظ", "ظَا", "DHa", "DH", "« th » sonore, grave et épais", "La boucle, le bâton et un point.", "ظَرْف", "enveloppe", "✉️", joins = true),
        Letter("ab:3ayn", "ع", "عَيْنْ", "3ayn", "3", "son serré du fond de la gorge : c’est le 3 du 3arbizi", "Un petit 3 ouvert à l’envers.", "عَيْن", "œil", "👁️", joins = true),
        Letter("ab:ghayn", "غ", "غَيْنْ", "ghayn", "gh", "« r » grasseyé, comme le r de Paris", "Le même 3, avec un point dessus.", "غَيْمَة", "nuage", "☁️", joins = true),
        Letter("ab:fa", "ف", "فَا", "fa", "f", "« f » comme fusée", "Une petite tête ronde avec un point dessus.", "فيل", "éléphant", "🐘", joins = true),
        Letter("ab:9af", "ق", "قَافْ", "9af", "9", "« k » tout au fond de la gorge : c’est le 9 du 3arbizi", "La tête ronde avec deux points, la queue descend plus bas.", "قِطَّة", "chat", "🐱", joins = true),
        Letter("ab:kaf", "ك", "كَافْ", "kaf", "k", "« k » comme kangourou", "Un grand crochet avec un petit signe dedans.", "كِتاب", "livre", "📖", joins = true),
        Letter("ab:lam", "ل", "لَامْ", "lam", "l", "« l » comme lune", "Un grand bâton qui tourne en bas, comme un hameçon.", "لَيْمون", "citron", "🍋", joins = true),
        Letter("ab:mim", "م", "مِيمْ", "mim", "m", "« m » comme maman", "Une petite boule avec une queue.", "مَوْز", "banane", "🍌", joins = true),
        Letter("ab:noun", "ن", "نُونْ", "noun", "n", "« n » comme nez", "Un bol avec un point au-dessus.", "نَجْمَة", "étoile", "⭐", joins = true),
        Letter("ab:ha", "ه", "هَا", "ha", "h", "« h » léger, comme quand on rit : ha ha", "Une petite boucle, comme un œuf.", "هِلال", "croissant de lune", "🌙", joins = true),
        Letter("ab:waw", "و", "وَاوْ", "waw", "w", "« w » comme wapiti, ou « ou » long", "Une petite tête avec une queue, comme une virgule.", "وَرْدَة", "rose", "🌹", joins = false),
        Letter("ab:ya", "ي", "يَا", "ya", "y", "« y » comme yoyo, ou « i » long", "Deux points dessous, comme deux pieds.", "يَد", "main", "✋", joins = true),
        Letter("ab:tamarbouta", "ة", "تَا مَرْبُوطَةْ", "ta marbouta", "a / t", "fin de mot féminin : « a », ou « t » quand on enchaîne", "Un ه avec les deux points du ت : on ne la trouve qu’à la fin.", "شَجَرَة", "arbre", "🌳", joins = false, extra = true),
        Letter("ab:hamza", "ء", "هَمْزَةْ", "hamza", "’", "petit arrêt de la voix, comme entre « a » et « a » dans « Ha ! Ha ! »", "Une toute petite tête : elle s’assoit souvent sur ا, و ou ي.", "ماء", "eau", "💧", joins = false, extra = true),
        Letter("ab:lamalif", "لا", "لَامْ أَلِفْ", "lam-alif", "la", "« la » : le ل et le ا collés ensemble", "Le ل et le ا se croisent comme des ciseaux.", "لا", "non", "🙅", joins = false, extra = true),
    )

    /** Paquets de la récitation traditionnelle (la chanson de l'alphabet). */
    val GROUPS: List<String> = listOf("ابتث", "جحخ", "دذرز", "سشصض", "طظعغ", "فقكل", "منهوي")

    val byL: Map<String, Letter> = LETTERS.associateBy { it.l }
    val CORE: List<Letter> = LETTERS.filter { !it.extra }
    val BONUS: List<Letter> = LETTERS.filter { it.extra }

    fun group(gi: Int): List<Letter> = GROUPS[gi].map { byL.getValue(it.toString()) }

    val ETAPES: List<Etape> = listOf(
        E("Le bâton et le bateau", "ابتث", listOf("بتثني")),
        E("Les petites dents", "نيبت", listOf("بتثني"), review = true),
        E("La famille du crochet", "جحخ", listOf("جحخ")),
        E("Les lettres qui ne s’attachent pas", "دذرزو", listOf("دذ", "رز")),
        E("Les vagues et les boucles", "سشصض", listOf("سش", "صض")),
        E("Les boucles debout et le 3", "طظعغ", listOf("طظ", "عغ")),
        E("Les têtes rondes et les grands crochets", "فقكل", listOf("فق")),
        E("Les dernières, et trois signes bonus", "مه", emptyList(), extra = listOf("ة", "ء", "لا")),
        E("Grand défi : les 28 lettres", "", emptyList(), final = true),
    ).mapIndexed { i, e ->
        Etape(
            i = i, id = "ab:etape${i + 1}", t = e.t, fam = e.fam, review = e.review, final = e.final,
            letters = (e.l.map { it.toString() } + e.extra).mapNotNull { byL[it] },
        )
    }

    private class E(val t: String, val l: String, val fam: List<String>, val review: Boolean = false, val final: Boolean = false, val extra: List<String> = emptyList())

    /** Lettres vues jusqu'à l'étape [i] incluse (aucune si [i] < 0), sans doublon, dans l'ordre d'apparition. */
    fun seenUpTo(i: Int): List<Letter> = ETAPES.take((i + 1).coerceAtLeast(0)).flatMap { it.letters }.distinct()

    // ---------- formes ----------

    /** Les formes d'une lettre : seule, début, milieu, fin (2 seulement pour celles qui ne s'attachent pas). */
    fun forms(L: Letter): List<Pair<String, String>> = when {
        L.l == "ء" -> listOf("Seule" to L.l)
        L.l == "لا" -> listOf("Seule" to "لا", "Fin" to ZWJ + "لا")
        L.joins -> listOf("Seule" to L.l, "Début" to L.l + ZWJ, "Milieu" to ZWJ + L.l + ZWJ, "Fin" to ZWJ + L.l)
        else -> listOf("Seule" to L.l, "Attachée" to ZWJ + L.l)
    }

    fun form(L: Letter, pos: FormPos): String = when (pos) {
        FormPos.INI -> if (L.joins) L.l + ZWJ else L.l
        FormPos.MED -> if (L.joins) ZWJ + L.l + ZWJ else ZWJ + L.l
        FormPos.FIN -> ZWJ + L.l
    }

    // ---------- mots découpés en lettres ----------

    private fun isMark(c: Int) = c in 0x064B..0x0670
    private val NOJOIN = "اأإآدذرزوؤةء".map { it.toString() }.toSet()

    /** Découpe un mot en lettres, chacune avec ses voyelles. */
    fun clusters(word: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < word.length) {
            val cp = word.codePointAt(i)
            val s = String(Character.toChars(cp))
            if (isMark(cp) && out.isNotEmpty()) out[out.size - 1] = out.last() + s else out += s
            i += Character.charCount(cp)
        }
        return out
    }

    /** La lettre sans ses voyelles. */
    fun base(c: String): String = buildString { c.codePoints().forEach { if (!isMark(it)) appendCodePoint(it) } }

    /** Ce morceau de mot est-il la lettre [L] ? (أ إ آ comptent pour ا) */
    fun same(c: String, L: Letter): Boolean {
        val b = base(c)
        return b == L.l || (L.l == "ا" && b.any { it in "أإآا" })
    }

    /** Le mot découpé en lettres séparées qui gardent leurs liaisons (js/alphabet.js spelled). */
    fun spelled(word: String, target: Letter? = null): List<Cluster> {
        val cs = clusters(word)
        return cs.mapIndexed { i, c ->
            val prev = if (i > 0) base(cs[i - 1]) else ""
            val prevJoins = i > 0 && prev.take(1) !in NOJOIN && prev != "ء"
            val nextExists = i < cs.size - 1 && base(c) != "ء"
            val thisJoins = base(c).take(1) !in NOJOIN
            val txt = (if (prevJoins) ZWJ else "") + c + (if (nextExists && thisJoins) ZWJ else "")
            Cluster(c, txt, target != null && same(c, target))
        }
    }

    /** Lettres de la même famille de formes que [L] (elles ne diffèrent que par les points). */
    fun sisters(L: Letter): List<Letter> {
        val fam = ETAPES.flatMap { it.fam }.firstOrNull { L.l in it } ?: return emptyList()
        return fam.mapNotNull { byL[it.toString()] }.filter { it != L }
    }

    /** Premier mot exemple (d'une autre lettre) qui contient [L] : pour « touche la lettre dans le mot ». */
    fun wordWith(L: Letter): Letter = LETTERS.firstOrNull { x -> x != L && !x.extra && clusters(x.word).any { same(it, L) } } ?: L

    // ---------- progression (lecture seule) ----------

    /** Force d'une lettre, sans jamais créer d'entrée. */
    fun strength(p: Profile?, L: Letter): Int = p?.words?.get(L.id)?.s ?: 0

    fun isDone(p: Profile?, E: Etape): Boolean = p?.done?.containsKey(E.id) == true

    fun etapeState(p: Profile?, k: Int, unlockAll: Boolean): EtapeState = when {
        isDone(p, ETAPES[k]) -> EtapeState.DONE
        unlockAll || k == 0 || isDone(p, ETAPES[k - 1]) -> EtapeState.OPEN
        else -> EtapeState.LOCKED
    }

    /** Étape à proposer : la première ouverte, -1 si tout est fait. */
    fun nextEtape(p: Profile?, unlockAll: Boolean): Int = ETAPES.indices.firstOrNull { etapeState(p, it, unlockAll) == EtapeState.OPEN } ?: -1

    /** Lettres bien connues : les 28 de base, force ≥ 3. */
    fun known(p: Profile?): Int = CORE.count { strength(p, it) >= 3 }

    /** Lettres bien connues, bonus compris (espace parent : « N lettres »). */
    fun knownAll(words: Map<String, WordStat>): Int =
        words.count { (id, w) -> isAbc(id) && w.s >= 3 }

    /** Lettres du défi éclair : celles des étapes réussies à la suite (4 premières lettres au minimum). */
    fun flashLetters(p: Profile?): List<Letter> {
        val firstNotDone = ETAPES.indices.firstOrNull { !isDone(p, ETAPES[it]) }
        val pool = (if (firstNotDone == null) seenUpTo(ETAPES.size - 1) else seenUpTo(firstNotDone - 1)).filter { !it.extra }
        return if (pool.size >= 4) pool else CORE.take(4)
    }

    // ---------- récitation ----------

    /** Ordre de la récitation des paquets [groups] : (paquet, lettre). */
    fun reciteOrder(groups: List<Int>): List<Pair<Int, Letter>> = groups.flatMap { gi -> group(gi).map { gi to it } }

    /** Attente après une lettre : la suivante part à max(fin de la voix + 150 ms, début + 950 ms), 1 500 ms en lent. */
    fun afterLetterMs(elapsedMs: Long, slow: Boolean): Long = maxOf(150L, (if (slow) 1500L else 950L) - elapsedMs)

    /** « Répète après moi » : temps laissé à l'enfant pour redire le paquet [gi]. */
    fun echoMs(gi: Int, slow: Boolean): Long = GROUPS[gi].length * (if (slow) 1100L else 800L) + 700L

    /** Pause entre deux paquets (sans « Répète après moi »). */
    const val GROUP_GAP_MS = 450L

    // ---------- tracé ----------

    /**
     * Note d'un tracé (js/alphabet.js abcTrace), à partir des opacités (0..255) de trois images de même taille :
     * la lettre, la lettre élargie, et le tracé de l'enfant. Couverture = part de la lettre recouverte par le tracé ;
     * précision = part du tracé posée sur la lettre élargie.
     */
    fun traceScore(glyph: IntArray, wide: IntArray, ink: IntArray): Pair<Float, Float> {
        var g = 0; var gc = 0; var d = 0; var dc = 0
        for (i in glyph.indices) {
            if (glyph[i] > 60) { g++; if (ink[i] > 30) gc++ }
            if (ink[i] > 30) { d++; if (wide[i] > 30) dc++ }
        }
        return (if (g > 0) gc.toFloat() / g else 0f) to (if (d > 0) dc.toFloat() / d else 0f)
    }

    fun traceOk(cover: Float, prec: Float): Boolean = cover >= 0.5f && prec >= 0.6f
}
