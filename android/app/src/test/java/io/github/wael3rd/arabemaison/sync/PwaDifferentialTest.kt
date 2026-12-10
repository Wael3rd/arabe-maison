package io.github.wael3rd.arabemaison.sync

import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import io.github.wael3rd.arabemaison.domain.sync.SyncMerge
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.zip.GZIPInputStream

/**
 * Différentiel avec la PWA : chaque scénario de sync/pwa-scenarios.json.gz a été joué par le vrai code de
 * fusion de js/cloud.js (android/tools/sync/pwa-harness.mjs, texte copié tel quel). On rejoue le même
 * scénario avec SyncMerge et on compare la structure obtenue : profils, suppressions, profil choisi,
 * document écrit dans le compte (toRemote) et fusion dans la transaction.
 *
 * Seul écart admis : les champs inconnus du compte sont gardés par l'appli native (faille 10), la PWA
 * les oublie. Les scénarios marqués unknownFields le prouvent.
 *
 * Écarts voulus que ces scénarios ne rencontrent pas, donc sans exemption ici (prouvés par ReviewProbeTest et
 * SyncNoLossTest) :
 *  - un champ inconnu présent des deux côtés avec deux valeurs : la PWA garde la sienne, le natif prend celle du
 *    compte (aucun scénario n'a la même clé inconnue des deux côtés) ;
 *  - un profil « à envoyer » supprimé ou remis à zéro par le compte n'est pas perdu : ce différentiel appelle
 *    applyRemote sans profil à envoyer, cas où le natif fait exactement comme la PWA.
 */
class PwaDifferentialTest {

    private val fixture: JsonObject by lazy {
        val stream = javaClass.classLoader!!.getResourceAsStream("sync/pwa-scenarios.json.gz")
            ?: error("sync/pwa-scenarios.json.gz absent : lancer node tools/sync/pwa-harness.mjs")
        val text = GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText() }
        ProfileCodec.json.parseToJsonElement(text).jsonObject
    }

    private fun decode(el: JsonElement?): Profile = ProfileCodec.decodeLocal(el) ?: error("profil illisible : $el")

    private fun goneOf(el: JsonElement?): Map<String, Long> =
        (el as? JsonObject)?.mapValues { it.value.jsonPrimitive.long } ?: emptyMap()

    private fun withoutKeys(o: JsonObject, keys: Set<String>) = JsonObject(o.filterKeys { it !in keys })
    private fun Profile.known() = copy(extra = JsonObject(emptyMap()))

    @Test
    fun syncMergeEqualsPwaOnEveryScenario() {
        val scenarios = fixture["scenarios"] as JsonArray
        assertTrue("au moins 300 scénarios (${scenarios.size})", scenarios.size >= 300)
        val failures = mutableListOf<String>()
        var profilesCompared = 0
        var remoteDocsCompared = 0
        var txCompared = 0
        var unknownKept = 0

        for (el in scenarios) {
            val sc = el.jsonObject
            val i = sc["i"]!!.jsonPrimitive.int
            val me = sc["me"]!!.jsonPrimitive.content
            val firstSync = sc["firstSync"]!!.jsonPrimitive.boolean
            val unknown = sc["unknownFields"]!!.jsonPrimitive.boolean
            val currentId = (sc["currentId"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            val local = (sc["local"] as JsonArray).map(::decode)
            val remoteRaw = sc["remote"]!!.jsonObject
            val remote = LinkedHashMap<String, Profile>().apply { for ((id, r) in remoteRaw) put(id, decode(r)) }
            val exp = sc["expected"]!!.jsonObject

            val applied = SyncMerge.applyRemote(
                SyncMerge.LocalSide(local, goneOf(sc["localGone"]), currentId),
                SyncMerge.RemoteDoc(goneOf(sc["remoteGone"]), remote),
                me, firstSync,
            )
            val got = applied.local
            val expProfiles = (exp["profiles"] as JsonArray).map(::decode)
            val expCurrent = (exp["currentId"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

            fun bad(what: String, k: Any?, js: Any?) {
                failures += "scénario $i ($what)\n  natif : $k\n  PWA   : $js"
            }
            if (got.gone != goneOf(exp["gone"])) bad("suppressions", got.gone, exp["gone"])
            if (got.currentId != expCurrent) bad("profil choisi", got.currentId, expCurrent)
            if (got.profiles.map { it.id } != expProfiles.map { it.id }) {
                bad("liste des profils", got.profiles.map { it.id }, expProfiles.map { it.id }); continue
            }
            val expRemote = exp["toRemote"] as JsonArray
            for ((k, p) in got.profiles.withIndex()) {
                val js = expProfiles[k]
                profilesCompared++
                val remoteExtra = remote[p.id]?.extra?.keys ?: emptySet()
                if (!unknown) {
                    if (p != js) bad("profil ${p.id}", ProfileCodec.encodeLocal(p), (exp["profiles"] as JsonArray)[k])
                } else {
                    // Faille 10 : mêmes champs connus ; natif = champs inconnus de la PWA + ceux du compte.
                    if (p.known() != js.known()) bad("profil ${p.id} (champs connus)", ProfileCodec.encodeLocal(p), (exp["profiles"] as JsonArray)[k])
                    for ((key, v) in js.extra) if (p.extra[key] != v) bad("champ inconnu $key perdu", p.extra, js.extra)
                    for (key in p.extra.keys - js.extra.keys) {
                        if (key !in remoteExtra) bad("champ inconnu $key inventé", p.extra, js.extra) else unknownKept++
                    }
                }
                // Document écrit dans le compte : même structure que toRemote(p).
                val mine = ProfileCodec.encodeRemote(p, me)
                val theirs = expRemote[k].jsonObject
                val added = if (unknown) p.extra.keys - js.extra.keys else emptySet()
                if (withoutKeys(mine, added) != theirs) bad("toRemote ${p.id}", mine, theirs)
                remoteDocsCompared++
            }
            // Transaction : relire le compte, fusionner, écrire.
            val tx = exp["tx"]!!.jsonObject
            val txRemote = sc["txRemote"]!!.jsonObject
            for ((id, t) in tx) {
                val p = got.profiles.first { it.id == id }
                val r = decode(txRemote[id])
                val q = SyncMerge.mergeInto(p, r, me)
                val js = decode(t.jsonObject["profile"])
                val ok = if (unknown) q.known() == js.known() else q == js
                if (!ok) bad("transaction $id", ProfileCodec.encodeLocal(q), t.jsonObject["profile"])
                val added = if (unknown) q.extra.keys - js.extra.keys else emptySet()
                val mine = withoutKeys(ProfileCodec.encodeRemote(q, me), added)
                if (mine != t.jsonObject["toRemote"]) bad("transaction toRemote $id", mine, t.jsonObject["toRemote"])
                txCompared++
            }
        }
        println(
            "Différentiel PWA ${fixture["pwaHash"]} : ${scenarios.size} scénarios, $profilesCompared profils, " +
                "$remoteDocsCompared documents du compte, $txCompared transactions, " +
                "$unknownKept champs inconnus gardés en plus par le natif, ${failures.size} écarts",
        )
        if (failures.isNotEmpty()) fail("${failures.size} écarts avec la PWA :\n" + failures.take(6).joinToString("\n\n"))
        assertTrue("les scénarios unknownFields doivent montrer l'écart admis", unknownKept > 0)
    }

    /** Faille 10, scénario dédié : un champ que la PWA ne connaît pas encore survit à une fusion native. */
    @Test
    fun unknownRemoteFieldIsKeptByNativeButDroppedByPwa() {
        val sc = (fixture["scenarios"] as JsonArray).map { it.jsonObject }.first { s ->
            s["unknownFields"]!!.jsonPrimitive.boolean && s["local"]!!.let { it as JsonArray }.any { l ->
                val id = l.jsonObject["id"]!!.jsonPrimitive.content
                val r = s["remote"]!!.jsonObject[id]?.jsonObject
                r != null && "futur" in r && "futur" !in l.jsonObject &&
                    (r["rev"]?.jsonPrimitive?.int ?: 0) == (l.jsonObject["rev"]?.jsonPrimitive?.int ?: 0) &&
                    s["remoteGone"]!!.jsonObject[id] == null && s["localGone"]!!.jsonObject[id] == null
            }
        }
        val me = sc["me"]!!.jsonPrimitive.content
        val l = (sc["local"] as JsonArray).map(::decode).first { p ->
            val r = sc["remote"]!!.jsonObject[p.id]?.jsonObject
            r != null && "futur" in r && "futur" !in p.extra && decode(r).rev == p.rev &&
                sc["remoteGone"]!!.jsonObject[p.id] == null && sc["localGone"]!!.jsonObject[p.id] == null
        }
        val r = decode(sc["remote"]!!.jsonObject[l.id])
        val merged = SyncMerge.mergeInto(l, r, me)
        assertEquals(r.extra["futur"], merged.extra["futur"])
        assertEquals(r.extra["futur"], ProfileCodec.encodeRemote(merged, me)["futur"])
        val pwa = (sc["expected"]!!.jsonObject["profiles"] as JsonArray).first { it.jsonObject["id"]!!.jsonPrimitive.content == l.id }.jsonObject
        assertTrue("la PWA, elle, l'oublie (écart connu et voulu)", "futur" !in pwa)
    }
}
