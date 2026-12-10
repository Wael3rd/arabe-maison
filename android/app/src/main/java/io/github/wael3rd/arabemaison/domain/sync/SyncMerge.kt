package io.github.wael3rd.arabemaison.domain.sync

import io.github.wael3rd.arabemaison.domain.model.Counter
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import kotlinx.serialization.json.JsonObject
import java.text.Normalizer

/**
 * Fusion de la progression entre appareils : portage exact de js/cloud.js (fromRemote, mergeInto,
 * recompute, applyRemote), pour que l'appli native et la PWA puissent écrire sur le même compte.
 *
 *  - XP, jours, semaines : compteurs par appareil, fusionnés par maximum puis additionnés ;
 *  - étapes terminées, cases cochées, jours gelés : union ;
 *  - mots : la révision la plus récente l'emporte ; cœurs et identité : le dernier changement l'emporte ;
 *  - remise à zéro (rev) et suppression (gone) : propagées.
 *
 * Différence voulue avec la PWA (faille 10 du playbook) : les champs inconnus sont gardés.
 */
object SyncMerge {

    fun maxMap(a: Map<String, Int>, b: Map<String, Int>): Map<String, Int> {
        val o = a.toMutableMap()
        for ((k, v) in b) o[k] = maxOf(o[k] ?: 0, v)
        return o
    }

    fun maxCounter(a: Counter?, b: Counter?): Counter = Counter(
        xp = maxOf(a?.xp ?: 0, b?.xp ?: 0),
        days = maxMap(a?.days ?: emptyMap(), b?.days ?: emptyMap()),
        weeks = maxMap(a?.weeks ?: emptyMap(), b?.weeks ?: emptyMap()),
    )

    /** Totaux = compteur de cet appareil + compteurs des autres appareils. */
    fun recompute(p: Profile, deviceId: String): Profile {
        val all = listOf(p.mine) + p.dev.filterKeys { it != deviceId }.values
        var xp = 0
        val days = mutableMapOf<String, Int>()
        val weeks = mutableMapOf<String, Int>()
        for (c in all) {
            xp += c.xp
            for ((k, v) in c.days) days[k] = (days[k] ?: 0) + v
            for ((k, v) in c.weeks) weeks[k] = (weeks[k] ?: 0) + v
        }
        return p.copy(xp = xp, days = days, weeks = weeks)
    }

    /** Profil local à partir de sa version distante ([r] lu au format distant). */
    fun fromRemote(r: Profile, deviceId: String): Profile {
        val p = r.copy(
            mine = maxCounter(Counter(), r.dev[deviceId]),
            dev = r.dev - deviceId,
        )
        return recompute(p, deviceId)
    }

    /** Fusionne la version distante [r] dans le profil local [p]. */
    fun mergeInto(p: Profile, r: Profile, deviceId: String): Profile {
        if (r.rev > p.rev) return fromRemote(r, deviceId).copy(id = p.id) // remis à zéro ailleurs
        if (p.rev > r.rev) return p // remis à zéro ici : notre version fait foi
        var q = p
        if (r.imt > p.imt) q = q.copy(name = r.name, avatar = r.avatar, color = r.color, imt = r.imt)
        if (r.created.isNotEmpty() && (q.created.isEmpty() || r.created < q.created)) q = q.copy(created = r.created)
        var mine = q.mine
        val dev = q.dev.toMutableMap()
        for ((d, c) in r.dev) {
            if (d == deviceId) mine = maxCounter(mine, c) else dev[d] = maxCounter(dev[d], c)
        }
        q = recompute(q.copy(mine = mine, dev = dev), deviceId)

        val done = q.done.toMutableMap()
        for ((id, d) in r.done) {
            val l = done[id]
            done[id] = if (l != null) DoneMark(maxOf(l.n, d.n), maxOf(l.at, d.at)) else d
        }
        val words = q.words.toMutableMap()
        for ((id, w) in r.words) {
            val l = words[id]
            if (l == null || w.t > l.t) words[id] = w
        }
        val checks = q.checks.toMutableMap()
        for ((k, v) in r.checks) if (v) checks[k] = true
        val frozen = q.frozen.toMutableMap()
        for ((k, v) in r.frozen) if (v) frozen[k] = true
        q = q.copy(done = done, words = words, checks = checks, frozen = frozen)

        if (r.freezeWeek > q.freezeWeek) q = q.copy(freezeWeek = r.freezeWeek, freezes = r.freezes)
        else if (r.freezeWeek == q.freezeWeek) q = q.copy(freezes = minOf(q.freezes, r.freezes))

        if (r.hmt > q.hmt) q = q.copy(hearts = r.hearts, heartsTs = r.heartsTs, hmt = r.hmt)

        // Faille 10 : un champ inconnu d'ici mais présent dans le compte n'est pas effacé.
        val extra = r.extra.toMutableMap().apply { putAll(q.extra) }
        return q.copy(extra = JsonObject(extra))
    }

    /** Prénom normalisé pour le premier jumelage (minuscules, sans accents). */
    fun normName(s: String): String =
        Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "")

    data class RemoteDoc(val gone: Map<String, Long>, val profiles: Map<String, Profile>)

    data class LocalSide(
        val profiles: List<Profile>,
        val gone: Map<String, Long>,
        val currentId: String?,
    )

    /** [renamed] : ancien identifiant local -> identifiant du compte, pour les profils jumelés par prénom. */
    data class Applied(val local: LocalSide, val changed: Boolean, val renamed: Map<String, String> = emptyMap())

    /**
     * Applique le compte sur les profils locaux (js/cloud.js applyRemote).
     * [firstSync] : premier passage de cet appareil avec ce compte -> un profil local du même prénom
     * qu'un profil du compte devient ce profil (jumelage).
     */
    fun applyRemote(local: LocalSide, doc: RemoteDoc, deviceId: String, firstSync: Boolean): Applied {
        val gone = doc.gone + local.gone
        val remote = doc.profiles.filterKeys { it !in gone }
        val profiles = local.profiles.filter { it.id !in gone }.toMutableList()
        var currentId = local.currentId?.takeIf { it !in gone }
        val renamed = mutableMapOf<String, String>()

        if (firstSync) {
            val taken = profiles.map { it.id }.toMutableSet()
            for (i in profiles.indices) {
                val p = profiles[i]
                if (remote.containsKey(p.id)) continue
                val twin = remote.values.firstOrNull { it.id !in taken && normName(it.name) == normName(p.name) } ?: continue
                val old = p.id
                profiles[i] = p.copy(id = twin.id, rev = twin.rev, name = twin.name, avatar = twin.avatar, color = twin.color, imt = twin.imt)
                taken.add(twin.id)
                renamed[old] = twin.id
                if (currentId == old) currentId = twin.id
            }
        }
        for (r in remote.values) {
            val i = profiles.indexOfFirst { it.id == r.id }
            if (i >= 0) profiles[i] = mergeInto(profiles[i], r, deviceId) else profiles.add(fromRemote(r, deviceId))
        }
        val out = LocalSide(profiles, gone, currentId)
        val changed = out.profiles != local.profiles || out.currentId != local.currentId
        return Applied(out, changed, renamed)
    }

    /**
     * Restauration d'un fichier ou d'une copie (faille 2 et 3 du playbook) : « restaurer, c'est fusionner ».
     * - un profil supprimé (gone) revient sous un nouvel identifiant, sinon la suppression le reprendrait ;
     * - le numéro de remise à zéro passe au niveau du profil actuel : la remise à zéro ne l'emporte plus ;
     * - le compteur de l'appareil d'origine est rangé sous une clé fixe [importKey], pour qu'importer le même
     *   fichier sur deux appareils ne double pas les XP.
     */
    fun restore(
        current: List<Profile>,
        gone: Map<String, Long>,
        imported: Profile,
        deviceId: String,
        importKey: String,
        newId: () -> String,
    ): List<Profile> {
        val asRemote = imported.copy(
            mine = Counter(),
            dev = imported.dev + (importKey to maxCounter(imported.dev[importKey], imported.mine)),
        )
        val id = if (imported.id in gone) newId() else imported.id
        val existing = current.firstOrNull { it.id == id }
        return if (existing != null) {
            val r = asRemote.copy(id = id, rev = existing.rev)
            current.map { if (it.id == id) mergeInto(it, r, deviceId) else it }
        } else {
            current + fromRemote(asRemote.copy(id = id), deviceId)
        }
    }
}
