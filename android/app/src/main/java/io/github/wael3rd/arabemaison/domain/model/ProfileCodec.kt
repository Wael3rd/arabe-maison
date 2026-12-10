package io.github.wael3rd.arabemaison.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Lecture et écriture des profils au format de la PWA.
 *
 * - Format local (localStorage `ar.profiles`, fichier « Sauvegarder la progression ») : avec `mine` et `dev`.
 * - Format distant (Firestore familles/{uid}/profils/{id}, champ `p`) : sans `mine`, le compteur de
 *   l'appareil qui écrit est dans `dev[deviceId]` (js/cloud.js toRemote).
 *
 * La lecture est tolérante (valeurs absentes, nulles ou de mauvais type -> valeur par défaut, comme
 * normalizeProfile) et garde tout champ inconnu dans [Profile.extra].
 */
object ProfileCodec {

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    /** Clés gérées par ce modèle. Toute autre clé est conservée telle quelle. */
    val KNOWN_KEYS = setOf(
        "id", "name", "avatar", "color", "xp", "days", "weeks", "hearts", "heartsTs", "done", "words",
        "freezes", "freezeWeek", "frozen", "checks", "created", "mine", "dev", "rev", "imt", "hmt",
    )

    /** Lit un profil au format local. Renvoie null si ce n'est pas un objet avec un identifiant texte. */
    fun decodeLocal(el: JsonElement?): Profile? {
        val o = el as? JsonObject ?: return null
        val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return null
        val xp = o.int("xp") ?: 0
        val days = o.intMap("days")
        val weeks = o.intMap("weeks")
        val mine = (o["mine"] as? JsonObject)?.let(::decodeCounter)
            ?: Counter(xp, days, weeks) // normalizeProfile : profil d'avant la synchro
        return Profile(
            id = id,
            name = o.str("name") ?: "",
            avatar = o.str("avatar") ?: "",
            color = o.str("color") ?: "",
            xp = xp,
            days = days,
            weeks = weeks,
            hearts = o.int("hearts") ?: 5,
            heartsTs = o.long("heartsTs") ?: 0L,
            done = o.obj("done").mapNotNull { (k, v) ->
                val d = v as? JsonObject ?: return@mapNotNull null
                k to DoneMark(d.int("n") ?: 0, d.long("at") ?: 0L)
            }.toMap(),
            words = o.obj("words").mapNotNull { (k, v) ->
                val w = v as? JsonObject ?: return@mapNotNull null
                k to WordStat(w.int("s") ?: 0, w.int("n") ?: 0, w.long("t") ?: 0L)
            }.toMap(),
            freezes = o.int("freezes") ?: 2,
            freezeWeek = o.str("freezeWeek") ?: "",
            frozen = o.boolMap("frozen"),
            checks = o.boolMap("checks"),
            created = o.str("created") ?: "",
            mine = mine,
            dev = o.obj("dev").mapNotNull { (k, v) -> (v as? JsonObject)?.let { k to decodeCounter(it) } }.toMap(),
            rev = o.int("rev") ?: 0,
            imt = o.long("imt") ?: 0L,
            hmt = o.long("hmt") ?: 0L,
            extra = JsonObject(o.filterKeys { it !in KNOWN_KEYS }),
        )
    }

    fun decodeLocal(text: String): Profile? = runCatching { decodeLocal(json.parseToJsonElement(text)) }.getOrNull()

    /** Écrit un profil au format local (avec mine et dev), comme `JSON.stringify(p)` dans la PWA. */
    fun encodeLocal(p: Profile): JsonObject = JsonObject(buildMap {
        putKnown(p)
        put("mine", encodeCounter(p.mine))
        put("dev", JsonObject(p.dev.mapValues { encodeCounter(it.value) }))
        p.extra.forEach { (k, v) -> if (k !in KNOWN_KEYS) put(k, v) }
    })

    /** Écrit un profil au format distant (js/cloud.js toRemote) : sans mine, avec dev[deviceId] = mine. */
    fun encodeRemote(p: Profile, deviceId: String): JsonObject = JsonObject(buildMap {
        putKnown(p)
        put("dev", JsonObject((p.dev + (deviceId to p.mine)).mapValues { encodeCounter(it.value) }))
        p.extra.forEach { (k, v) -> if (k !in KNOWN_KEYS) put(k, v) }
    })

    fun encodeLocalString(p: Profile): String = json.encodeToString(JsonObject.serializer(), encodeLocal(p))
    fun encodeRemoteString(p: Profile, deviceId: String): String =
        json.encodeToString(JsonObject.serializer(), encodeRemote(p, deviceId))

    /**
     * Profil pour un fichier exporté ou une copie de sauvegarde : format local de la PWA (mêmes clés, rien en plus),
     * mais le compteur de cet appareil est rangé sous sa vraie clé `dev[deviceId]` et `mine` est vide.
     *
     * Ainsi le fichier dit à qui appartient chaque XP : réimporté ici, sur un autre appareil du même compte ou dans
     * la PWA (normalizeProfile garde un `mine` présent, même vide), chaque compteur se fusionne par maximum avec
     * celui du même appareil au lieu de s'additionner sous une clé inventée. Les totaux (`xp`, `days`, `weeks`)
     * restent ceux du profil.
     */
    fun encodePortable(p: Profile, deviceId: String): JsonObject = JsonObject(buildMap {
        putKnown(p)
        put("mine", encodeCounter(Counter()))
        put("dev", JsonObject((p.dev + (deviceId to p.mine)).mapValues { encodeCounter(it.value) }))
        p.extra.forEach { (k, v) -> if (k !in KNOWN_KEYS) put(k, v) }
    })

    /** Fichier d'un seul profil (bouton « Exporter ») : le profil seul, comme « Sauvegarder la progression » de la PWA. */
    fun encodeProfileFile(p: Profile, deviceId: String): String =
        json.encodeToString(JsonObject.serializer(), encodePortable(p, deviceId))

    private fun MutableMap<String, JsonElement>.putKnown(p: Profile) {
        put("id", JsonPrimitive(p.id))
        put("name", JsonPrimitive(p.name))
        put("avatar", JsonPrimitive(p.avatar))
        put("color", JsonPrimitive(p.color))
        put("xp", JsonPrimitive(p.xp))
        put("days", intMapJson(p.days))
        put("weeks", intMapJson(p.weeks))
        put("hearts", JsonPrimitive(p.hearts))
        put("heartsTs", JsonPrimitive(p.heartsTs))
        put("done", JsonObject(p.done.mapValues { (_, d) -> JsonObject(mapOf("n" to JsonPrimitive(d.n), "at" to JsonPrimitive(d.at))) }))
        put("words", JsonObject(p.words.mapValues { (_, w) ->
            JsonObject(mapOf("s" to JsonPrimitive(w.s), "n" to JsonPrimitive(w.n), "t" to JsonPrimitive(w.t)))
        }))
        put("freezes", JsonPrimitive(p.freezes))
        put("freezeWeek", JsonPrimitive(p.freezeWeek))
        put("frozen", JsonObject(p.frozen.mapValues { JsonPrimitive(it.value) }))
        put("checks", JsonObject(p.checks.mapValues { JsonPrimitive(it.value) }))
        put("created", JsonPrimitive(p.created))
        put("rev", JsonPrimitive(p.rev))
        put("imt", JsonPrimitive(p.imt))
        put("hmt", JsonPrimitive(p.hmt))
    }

    fun decodeCounter(o: JsonObject): Counter = Counter(o.int("xp") ?: 0, o.intMap("days"), o.intMap("weeks"))

    fun encodeCounter(c: Counter): JsonObject = JsonObject(mapOf(
        "xp" to JsonPrimitive(c.xp), "days" to intMapJson(c.days), "weeks" to intMapJson(c.weeks),
    ))

    /**
     * Contenu d'un fichier d'import. [deviceId] : appareil d'origine si le fichier le dit.
     * [accountUid] : compte famille auquel appartenaient les profils au moment de l'export ou de la copie
     * (null : pas de compte, ou fichier qui ne le dit pas).
     */
    data class ImportFile(val deviceId: String?, val profiles: List<Profile>, val accountUid: String? = null)

    /**
     * Lit un fichier d'import : un profil seul (export « Sauvegarder la progression » de la PWA),
     * une liste de profils, ou l'export complet de l'appli native { format, deviceId, profiles: [...] }.
     */
    fun decodeImport(text: String): ImportFile {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return ImportFile(null, emptyList())
        var deviceId: String? = null
        var accountUid: String? = null
        val items: List<JsonElement> = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["profiles"] as? JsonArray)?.also {
                deviceId = root.str("deviceId")
                accountUid = root.str("accountUid")?.takeIf { it.isNotBlank() }
            } ?: listOf(root)
            else -> emptyList()
        }
        val profiles = items.mapNotNull { el ->
            val p = decodeLocal(el) ?: return@mapNotNull null
            // Même contrôle que la PWA (parent.js) : un vrai profil a un id et des mots.
            if ((el as JsonObject)["words"] !is JsonObject) null else p
        }
        return ImportFile(deviceId, profiles, accountUid)
    }

    /**
     * Export complet (« Tout exporter », copies de sauvegarde), relisible par [decodeImport]. Les profils sont au
     * format [encodePortable]. [accountUid] (compte des profils au moment de l'export, absent sans compte) est un
     * champ du fichier, jamais du profil. La PWA n'importe pas ce fichier (elle attend un profil seul).
     */
    fun encodeExport(profiles: List<Profile>, deviceId: String, at: Long, accountUid: String? = null): String =
        json.encodeToString(JsonObject.serializer(), JsonObject(buildMap {
            put("format", JsonPrimitive("arabe-maison-export"))
            put("version", JsonPrimitive(1))
            put("deviceId", JsonPrimitive(deviceId))
            if (accountUid != null) put("accountUid", JsonPrimitive(accountUid))
            put("at", JsonPrimitive(at))
            put("profiles", JsonArray(profiles.map { encodePortable(it, deviceId) }))
        }))

    // ---- lecture tolérante ----
    private fun intMapJson(m: Map<String, Int>) = JsonObject(m.mapValues { JsonPrimitive(it.value) })

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.asLong()
    private fun JsonObject.int(k: String): Int? = long(k)?.toInt()
    private fun JsonObject.obj(k: String): Map<String, JsonElement> = (this[k] as? JsonObject) ?: emptyMap()
    private fun JsonObject.intMap(k: String): Map<String, Int> =
        obj(k).mapNotNull { (key, v) -> (v as? JsonPrimitive)?.asLong()?.let { key to it.toInt() } }.toMap()
    private fun JsonObject.boolMap(k: String): Map<String, Boolean> =
        obj(k).mapNotNull { (key, v) ->
            if (v is JsonNull) return@mapNotNull null
            val p = v as? JsonPrimitive ?: return@mapNotNull key to true
            key to (p.booleanOrNull ?: (p.asLong()?.let { it != 0L } ?: p.content.isNotEmpty()))
        }.toMap()

    private fun JsonPrimitive.asLong(): Long? {
        if (this is JsonNull) return null
        if (isString) return content.toDoubleOrNull()?.toLong()
        return longOrNull ?: doubleOrNull?.toLong()
    }
}
