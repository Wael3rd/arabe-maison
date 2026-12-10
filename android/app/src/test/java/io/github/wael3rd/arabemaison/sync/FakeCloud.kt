package io.github.wael3rd.arabemaison.sync

import io.github.wael3rd.arabemaison.data.InMemoryProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock
import io.github.wael3rd.arabemaison.domain.ProfileOps
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.sync.CloudGateway
import io.github.wael3rd.arabemaison.domain.sync.CloudUser
import io.github.wael3rd.arabemaison.domain.sync.FamilyDoc
import io.github.wael3rd.arabemaison.domain.sync.SyncCore
import io.github.wael3rd.arabemaison.domain.sync.SyncMerge
import io.github.wael3rd.arabemaison.domain.sync.SyncOutcome
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.time.ZoneId
import java.time.ZoneOffset

/** Horloge des tests : le temps n'avance que quand le test le dit. */
class TestClock(var t: Long = 1_765_000_000_000L) : AppClock {
    override fun now(): Long = t
    override fun zone(): ZoneId = ZoneOffset.UTC
    fun advance(ms: Long = 60_000) { t += ms }
}

/** Document d'un profil dans le faux compte, comme Firestore : { p, at, by }. */
data class FakeDoc(val p: String, val at: Long, val by: String)

/**
 * Faux Firestore en mémoire, partagé par plusieurs appareils : familles/{uid} et leurs profils, avec des
 * transactions optimistes (relues et rejouées si le document a changé entre la lecture et l'écriture,
 * comme runTransaction) et la fusion du document famille (setDoc merge : les champs inconnus restent,
 * les cartes imbriquées comme gone sont fusionnées).
 */
class FakeCloud(val clock: TestClock) {
    val profiles = mutableMapOf<String, LinkedHashMap<String, FakeDoc>>()
    val families = mutableMapOf<String, MutableMap<String, Any?>>()
    private val versions = mutableMapOf<String, Int>()
    var writes = 0
    var retries = 0
    /** Appelé une fois dans la prochaine transaction, entre la lecture et l'écriture (écriture concurrente). */
    var interleave: (suspend () -> Unit)? = null
    /** Écoutes en direct (comme onSnapshot) : prévenues après chaque écriture dans le compte. */
    val listeners = mutableListOf<Pair<String, () -> Unit>>()
    fun notify(uid: String) { listeners.toList().filter { it.first == uid }.forEach { it.second() } }

    @Synchronized fun version(uid: String, id: String) = versions["$uid/$id"] ?: 0
    @Synchronized fun put(uid: String, id: String, doc: FakeDoc) {
        profiles.getOrPut(uid) { LinkedHashMap() }[id] = doc
        versions["$uid/$id"] = version(uid, id) + 1
        writes++
    }
    @Synchronized fun remove(uid: String, id: String) {
        profiles[uid]?.remove(id)
        versions["$uid/$id"] = version(uid, id) + 1
    }
    fun doc(uid: String, id: String): FakeDoc? = profiles[uid]?.get(id)
    fun profile(uid: String, id: String): Profile? = doc(uid, id)?.let { ProfileCodec.decodeLocal(it.p) }
    fun raw(uid: String, id: String): JsonObject? = doc(uid, id)?.let { ProfileCodec.json.parseToJsonElement(it.p) as JsonObject }
    /** XP du profil dans le compte : somme des compteurs de tous les appareils. */
    fun xp(uid: String, id: String): Int = profile(uid, id)?.dev?.values?.sumOf { it.xp } ?: 0
}

/**
 * [pwaWrites] : écrit le document famille comme js/cloud.js ({ gone, pin, pinAt, email, at } tels quels),
 * au lieu de [familyPatch] de l'appli native.
 */
class FakeGateway(private val cloud: FakeCloud, private val pwaWrites: Boolean = false) : CloudGateway {
    var online = true
    /** Lectures possibles, écritures refusées (réseau coupé au milieu d'une passe). */
    var failWrites = false
    var reads = 0
    /** Si présent, readFamily attend son ouverture (pour tenir une passe en cours). */
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    private fun net() { if (!online) throw IOException("hors ligne") }
    private fun netWrite() { net(); if (failWrites) throw IOException("écriture impossible") }

    override fun listen(uid: String, onRemoteChange: () -> Unit): AutoCloseable {
        val l = uid to onRemoteChange
        synchronized(cloud) { cloud.listeners += l }
        return AutoCloseable { synchronized(cloud) { cloud.listeners -= l } }
    }

    override suspend fun readFamily(uid: String): FamilyDoc? {
        net(); reads++
        gate?.await()
        val f = cloud.families[uid] ?: return null
        @Suppress("UNCHECKED_CAST")
        return FamilyDoc((f["gone"] as? Map<String, Long>).orEmpty(), f["pin"] as String?, f["pinAt"] as Long? ?: 0)
    }

    override suspend fun readProfiles(uid: String): Map<String, String> {
        net()
        return LinkedHashMap(cloud.profiles[uid].orEmpty().mapValues { it.value.p })
    }

    override suspend fun transactProfile(uid: String, id: String, deviceId: String, compute: (String?) -> String?): String? {
        repeat(5) {
            netWrite()
            val before = cloud.version(uid, id)
            val cur = cloud.doc(uid, id)?.p
            cloud.interleave?.let { cloud.interleave = null; it() }
            val next = compute(cur) ?: return null
            require(next.length < 900_000)
            synchronized(cloud) {
                if (cloud.version(uid, id) == before) {
                    cloud.put(uid, id, FakeDoc(next, cloud.clock.now(), deviceId))
                    cloud.notify(uid)
                    return next
                }
                cloud.retries++
            }
        }
        throw IOException("transaction abandonnée")
    }

    override suspend fun deleteProfile(uid: String, id: String) { netWrite(); cloud.remove(uid, id); cloud.notify(uid) }

    override suspend fun mergeFamily(uid: String, gone: Map<String, Long>, pin: String?, pinAt: Long, email: String) {
        netWrite()
        val at = cloud.clock.now()
        val patch = if (pwaWrites) mapOf("gone" to gone, "pin" to pin, "pinAt" to pinAt, "email" to email, "at" to at)
        else familyPatch(gone, pin, pinAt, email, at)
        synchronized(cloud) { firestoreMergeSet(cloud.families.getOrPut(uid) { mutableMapOf() }, patch) }
        cloud.notify(uid)
    }
}

/**
 * setDoc(..., { merge: true }) de Firestore : une carte non vide est fusionnée champ par champ, toute autre
 * valeur (y compris une carte vide, ou null) remplace le champ.
 */
@Suppress("UNCHECKED_CAST")
fun firestoreMergeSet(doc: MutableMap<String, Any?>, patch: Map<String, Any?>) {
    for ((k, v) in patch) {
        if (v is Map<*, *> && v.isNotEmpty()) {
            val cur = (doc[k] as? Map<String, Any?>).orEmpty().toMutableMap()
            firestoreMergeSet(cur, v as Map<String, Any?>)
            doc[k] = cur
        } else doc[k] = v
    }
}

/** Un appareil avec l'appli native : dépôt en mémoire + SyncCore sur le faux compte. */
class NativeDevice(val deviceId: String, cloud: FakeCloud, val clock: TestClock) {
    val repo = InMemoryProgressRepository(clock, deviceId)
    val gateway = FakeGateway(cloud)
    val core = SyncCore(repo, gateway)

    suspend fun sync(user: CloudUser): SyncOutcome = core.syncOnce(user)
    suspend fun add(name: String): Profile = repo.addProfile(name, "🐱", "#2a9d8f").also { clock.advance() }
    fun byName(name: String): Profile? = repo.state.value.profiles.firstOrNull { it.name == name }
    fun byId(id: String): Profile? = repo.state.value.profiles.firstOrNull { it.id == id }
    suspend fun earn(id: String, xp: Int) { repo.updateProfile(id) { ProfileOps.addXp(it, xp, clock.today()) }; clock.advance() }
    suspend fun learnWord(id: String, word: String, ok: Boolean) { repo.updateProfile(id) { ProfileOps.mark(it, word, ok, clock.now()) }; clock.advance() }
    val pending get() = repo.state.value.dirtyIds
}

/**
 * Un appareil avec la PWA, simulé au plus près de js/cloud.js syncNow : même fusion (SyncMerge, prouvée
 * identique par PwaDifferentialTest), écriture au format exact de toRemote (ordre des clés de la PWA,
 * dev en dernier) et décision d'écrire par comparaison du TEXTE JSON (sameJson), comme la PWA.
 */
class PwaDevice(
    val deviceId: String,
    private val cloud: FakeCloud,
    val clock: TestClock,
    /** Champs absents du profil de cette PWA (très vieux profil) : jamais écrits par elle. */
    private val omit: Set<String> = emptySet(),
) {
    val gateway = FakeGateway(cloud, pwaWrites = true)
    var profiles: List<Profile> = emptyList()
    var gone: Map<String, Long> = emptyMap()
    var pinHash: String? = null
    var pinAt = 0L
    private var synced = false
    var writes = 0

    fun add(name: String): Profile {
        val p = ProfileOps.newProfile(name, "🦁", "#e76f51", clock.now(), clock.today())
        profiles = profiles + p; clock.advance(); return p
    }
    fun earn(id: String, xp: Int) { profiles = profiles.map { if (it.id == id) ProfileOps.addXp(it, xp, clock.today()) else it }; clock.advance() }

    suspend fun sync(user: CloudUser) {
        val fam = gateway.readFamily(user.uid) ?: FamilyDoc(emptyMap(), null, 0)
        val raw = gateway.readProfiles(user.uid)
        val remote = LinkedHashMap<String, Profile>()
        for ((id, s) in raw) ProfileCodec.decodeLocal(s)?.let { remote[id] = it }
        val applied = SyncMerge.applyRemote(SyncMerge.LocalSide(profiles, gone, null), SyncMerge.RemoteDoc(fam.gone, remote), deviceId, !synced)
        profiles = applied.local.profiles; gone = applied.local.gone; synced = true
        if (fam.pin != null && fam.pinAt > pinAt) { pinHash = fam.pin; pinAt = fam.pinAt }
        val out = profiles.toMutableList()
        for ((i, p) in profiles.withIndex()) {
            val r = raw[p.id]
            if (r != null && restringify(r) == toRemote(p)) continue // sameJson(remote[p.id], toRemote(p))
            var q = p
            val w = gateway.transactProfile(user.uid, p.id, deviceId) { cur ->
                var x = p
                if (cur != null) {
                    val rr = ProfileCodec.decodeLocal(cur)
                    if (rr != null) { if (rr.id in gone) return@transactProfile null; x = SyncMerge.mergeInto(p, rr, deviceId) }
                }
                q = x
                toRemote(x)
            }
            if (w != null) { out[i] = q; writes++ }
        }
        profiles = out
        for (id in gone.keys) if (raw.containsKey(id)) gateway.deleteProfile(user.uid, id)
        if (fam.gone != gone || fam.pin != pinHash || fam.pinAt != pinAt) gateway.mergeFamily(user.uid, gone, pinHash, pinAt, user.email)
    }

    /** JSON.stringify(JSON.parse(texte)) : même texte, ordre des clés gardé. */
    private fun restringify(s: String) = ProfileCodec.json.encodeToString(JsonElement.serializer(), ProfileCodec.json.parseToJsonElement(s))

    /** toRemote(p) de la PWA : les clés dans l'ordre d'un profil de la PWA (addProfile puis normalizeProfile), dev à la fin. */
    fun toRemote(p: Profile): String {
        val o = ProfileCodec.encodeRemote(p, deviceId)
        val order = listOf("id", "name", "avatar", "color", "xp", "days", "weeks", "hearts", "heartsTs", "done", "words",
            "freezes", "freezeWeek", "frozen", "checks", "created", "imt", "rev", "hmt")
        val m = LinkedHashMap<String, JsonElement>()
        for (k in order) if (k !in omit) o[k]?.let { m[k] = it }
        for ((k, v) in o) if (k !in order && k != "dev" && k !in omit) m[k] = v
        m["dev"] = o["dev"]!!
        return ProfileCodec.json.encodeToString(JsonElement.serializer(), JsonObject(m))
    }

    fun byId(id: String) = profiles.firstOrNull { it.id == id }
}

fun JsonObject.with(key: String, value: JsonElement) = JsonObject(this + (key to value))
fun jsonInt(n: Int) = JsonPrimitive(n)
