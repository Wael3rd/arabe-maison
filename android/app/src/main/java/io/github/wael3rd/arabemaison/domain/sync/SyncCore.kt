package io.github.wael3rd.arabemaison.domain.sync

import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.data.SyncLocalState
import io.github.wael3rd.arabemaison.domain.model.Counter
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.ProfileCodec
import kotlinx.serialization.json.JsonObject

/** Le compte famille vu par la synchro (Firestore). Une implémentation Firebase, une fausse pour les tests. */
interface CloudGateway {
    /** familles/{uid}, null s'il n'existe pas. */
    suspend fun readFamily(uid: String): FamilyDoc?

    /** familles/{uid}/profils/ * : id du document -> champ `p` brut (JSON en texte). */
    suspend fun readProfiles(uid: String): Map<String, String>

    /**
     * Transaction sur familles/{uid}/profils/{id} : [compute] reçoit le `p` actuel (null si absent ou
     * sans champ p) et renvoie le nouveau `p`, ou null pour ne rien écrire. L'implémentation écrit
     * { p, at: maintenant, by: deviceId } comme la PWA. Renvoie ce qui a été écrit (null = rien).
     * [compute] peut être rappelé si la transaction est rejouée : il doit être pur.
     */
    suspend fun transactProfile(uid: String, id: String, deviceId: String, compute: (String?) -> String?): String?

    suspend fun deleteProfile(uid: String, id: String)

    /**
     * setDoc(familles/{uid}, { gone, pin, pinAt, email, at }, { merge: true }), sauf ce qui pourrait remplacer le
     * compte par moins : [gone] vide n'est pas envoyé (en fusion, une carte vide remplace celle du compte) et un
     * [pin] null n'est pas envoyé (pin et pinAt restent ceux du compte).
     */
    suspend fun mergeFamily(uid: String, gone: Map<String, Long>, pin: String?, pinAt: Long, email: String)

    /**
     * Écoute en direct la collection des profils et le document famille. [onRemoteChange] est appelé
     * quand un autre appareil a écrit (pas pour nos propres écritures en attente). Fermer pour arrêter.
     */
    fun listen(uid: String, onRemoteChange: () -> Unit): AutoCloseable = AutoCloseable {}
}

data class FamilyDoc(val gone: Map<String, Long>, val pin: String?, val pinAt: Long)

data class CloudUser(val uid: String, val email: String, val name: String = "")

sealed interface SyncOutcome {
    /** [changed] : la progression locale a changé grâce au compte (à redessiner). */
    data class Done(val changed: Boolean, val wrote: Int) : SyncOutcome
    /** Les profils de l'appareil appartiennent à un autre compte : rien n'est mélangé (faille 11). */
    data class AccountMismatch(val localAccount: String, val signedIn: String) : SyncOutcome
}

/**
 * Une passe de synchro : portage de js/cloud.js syncNow, avec en plus
 * - le rattachement des profils à un compte (faille 11),
 * - la confirmation des envois (un profil reste « à envoyer » tant que le compte n'a pas la même version),
 * - la garde des champs inconnus (faille 10, dans SyncMerge),
 * - zéro perte face au compte : copie de sauvegarde avant qu'une suppression ou une remise à zéro venue du
 *   compte touche cet appareil, et les progrès pas encore envoyés ne sont jamais effacés (SyncMerge.applyRemote),
 * - un document du compte illisible est mis de côté sur l'appareil, jamais réécrit ni supprimé.
 * Aucun appel réseau ne se fait sous le verrou du dépôt.
 */
class SyncCore(
    private val repo: ProgressRepository,
    private val gateway: CloudGateway,
    private val log: (String) -> Unit = {},
) {
    suspend fun syncOnce(user: CloudUser): SyncOutcome {
        // 1. Lire le compte. Un document illisible est copié de côté et n'est plus touché.
        val fam = gateway.readFamily(user.uid) ?: FamilyDoc(emptyMap(), null, 0)
        val rawRemote = gateway.readProfiles(user.uid)
        val remoteJson = mutableMapOf<String, JsonObject>()
        val remote = mutableMapOf<String, Profile>()
        val unreadable = mutableSetOf<String>()
        for ((id, raw) in rawRemote) {
            val obj = runCatching { ProfileCodec.json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            val p = obj?.let { ProfileCodec.decodeLocal(it) }
            if (obj == null || p == null) {
                unreadable += id
                setAside(user, id, raw)
                continue
            }
            remoteJson[id] = obj
            remote[p.id] = p
        }

        val before = repo.syncSnapshot()
        if (before.accountUid != null && before.accountUid != user.uid && before.profiles.isNotEmpty()) {
            return SyncOutcome.AccountMismatch(before.accountUid, user.uid)
        }

        // 2. Fusionner le compte dans les profils locaux, après une copie si le compte en supprime ou en remet à zéro.
        backupBeforeAccountOverwrites(before, fam, remote)
        var changed = false
        var applied: SyncMerge.Applied? = null
        repo.applySync { s ->
            // Suppressions d'un autre compte (appareil sans profil, autre compte connecté) : sans objet ici.
            val localGone = if (s.accountUid != null && s.accountUid != user.uid) emptyMap() else s.gone
            val a = SyncMerge.applyRemote(
                SyncMerge.LocalSide(s.profiles, localGone, s.currentId),
                SyncMerge.RemoteDoc(fam.gone, remote),
                s.deviceId,
                firstSync = user.uid !in s.syncedOnce,
                unsent = s.dirtyIds,
            )
            applied = a
            changed = a.changed
            var next = s.copy(
                // Un profil qui change d'identifiant (jumelé, ou gardé malgré une suppression) reste « à envoyer »,
                // et l'ancien identifiant mène au nouveau (une leçon en cours continue d'écrire au bon endroit).
                dirtyIds = s.dirtyIds.map { a.renamed[it] ?: it }.toSet(),
                aliases = s.aliases.mapValues { (_, to) -> a.renamed[to] ?: to } + a.renamed,
                profiles = a.local.profiles,
                gone = a.local.gone,
                currentId = a.local.currentId,
                syncedOnce = s.syncedOnce + user.uid,
                accountUid = user.uid,
                goneDirty = s.goneDirty || !fam.gone.keys.containsAll(a.local.gone.keys),
            )
            // Code parent : le plus récent (appareil ou compte) l'emporte. Un code du compte sans date (posé avant
            // le 24/10, pinAt = 0) est adopté par un appareil qui n'en a pas ; à égalité, le compte l'emporte.
            if (fam.pin != null && (s.pinHash == null || fam.pinAt > s.pinAt || (fam.pinAt == s.pinAt && fam.pin != s.pinHash))) {
                next = next.copy(pinHash = fam.pin, pinAt = fam.pinAt)
            }
            next
        }
        applied?.let { a ->
            val names = before.profiles.associate { it.id to it.name }
            for (id in a.kept) log("profil « ${names[id] ?: id} » supprimé dans le compte, mais avec des progrès pas encore envoyés : gardé sous l'identifiant ${a.renamed[id]}")
            for (id in a.resetKept) log("profil « ${names[id] ?: id} » remis à zéro dans le compte : les progrès pas encore envoyés de cet appareil sont gardés")
        }

        // 3. Écrire ce qui diffère, chaque profil dans une transaction (relire, fusionner, écrire).
        val mid = repo.syncSnapshot()
        val deviceId = mid.deviceId
        var wrote = 0
        val confirmed = mutableMapOf<String, Profile>()
        for (p in mid.profiles) {
            if (p.id in unreadable) continue // reste « à envoyer » : on n'écrit pas par-dessus ce qu'on n'a pas pu lire
            if (alreadyInAccount(p, remoteJson[p.id], remote[p.id], deviceId)) { confirmed[p.id] = p; continue }
            var merged: Profile? = null
            var unreadableNow: String? = null
            val written = gateway.transactProfile(user.uid, p.id, deviceId) { cur ->
                merged = null; unreadableNow = null
                var q = p
                if (cur != null) {
                    val r = ProfileCodec.decodeLocal(cur)
                    if (r == null) { unreadableNow = cur; return@transactProfile null }
                    if (r.id in mid.gone) return@transactProfile null
                    // Remis à zéro ailleurs pendant cette passe : rien n'est écrit, la passe suivante l'applique
                    // avec les mêmes garanties que l'étape 2 (copie, progrès non envoyés gardés).
                    if (r.rev > p.rev) return@transactProfile null
                    q = SyncMerge.mergeInto(p, r, deviceId)
                }
                merged = q
                ProfileCodec.encodeRemoteString(q, deviceId)
            }
            val bad = unreadableNow
            if (bad != null) { setAside(user, p.id, bad); continue }
            val m = merged
            if (written != null && m != null) {
                wrote++
                // Ce qui a été écrit revient dans le profil local, fusionné avec ce qui a pu changer entre-temps.
                repo.applySync { s ->
                    s.copy(profiles = s.profiles.map { if (it.id == m.id) SyncMerge.mergeInto(it, m.asRemote(deviceId), deviceId) else it })
                }
                confirmed[m.id] = m
            }
        }
        repo.confirmSent(confirmed)

        // 4. Suppressions et code parent. Rien n'est envoyé qui remplacerait le compte par moins : ni une liste
        // de suppressions vide, ni un code parent absent (le code du compte reste).
        val end = repo.syncSnapshot()
        for (id in end.gone.keys) if (rawRemote.containsKey(id) && id !in unreadable) gateway.deleteProfile(user.uid, id)
        val sendGone = end.gone.isNotEmpty() && fam.gone != end.gone
        val sendPin = end.pinHash != null && (fam.pin != end.pinHash || fam.pinAt != end.pinAt)
        if (sendGone || sendPin) {
            gateway.mergeFamily(
                user.uid,
                if (sendGone) end.gone else emptyMap(),
                if (sendPin) end.pinHash else null,
                end.pinAt,
                user.email,
            )
        }
        // Une suppression faite pendant la passe reste « à écrire ».
        repo.applySync { if (it.gone == end.gone) it.copy(goneDirty = false) else it }
        return SyncOutcome.Done(changed, wrote)
    }

    /** Copie de sauvegarde avant que le compte supprime ou remette à zéro un profil de cet appareil. */
    private suspend fun backupBeforeAccountOverwrites(before: SyncLocalState, fam: FamilyDoc, remote: Map<String, Profile>) {
        val hit = SyncMerge.overwrittenByAccount(before.profiles, SyncMerge.RemoteDoc(fam.gone, remote))
        if (hit.isEmpty()) return
        val deleted = hit.filter { it.id in fam.gone }
        val reasons = buildList {
            if (deleted.isNotEmpty()) add("avant suppression venue du compte")
            if (deleted.size < hit.size) add("avant remise à zéro venue du compte")
        }
        repo.backupNow(reasons.joinToString(" et "))
    }

    /** Document du compte illisible : copie sur l'appareil et journal ; il n'est jamais réécrit ni supprimé. */
    private suspend fun setAside(user: CloudUser, id: String, raw: String) {
        repo.quarantineRemote("compte:${user.uid}/profils/$id", raw, "document du compte illisible, gardé tel quel")
    }

    /**
     * Le compte a déjà tout ce que ce profil contient : fusionner notre version dans la sienne n'y changerait
     * rien (mêmes règles que SyncMerge). Alors on n'écrit pas.
     *
     * Pourquoi pas une simple comparaison du document : certains champs ne sont pas départagés par la fusion
     * (heartsTs à hmt égal, un champ absent d'un vieux profil de la PWA...). Chaque appareil garderait sa
     * valeur et réécrirait le document à chaque passe ; la PWA, qui compare le texte JSON, réécrirait à son
     * tour, et l'écoute en direct relancerait les deux sans fin. Ici on n'écrit que si le compte y gagne.
     */
    private fun alreadyInAccount(p: Profile, raw: JsonObject?, decoded: Profile?, deviceId: String): Boolean {
        if (raw == null || decoded == null) return false
        if (raw == ProfileCodec.encodeRemote(p, deviceId)) return true
        val account = decoded.copy(mine = Counter())
        val ours = p.copy(mine = Counter(), dev = p.dev + (deviceId to p.mine))
        // Vu du compte : pour un champ inconnu présent des deux côtés, sa valeur l'emporte (comme dans mergeInto).
        val merged = SyncMerge.mergeInto(account, ours, NO_DEVICE, localUnknownFirst = true)
        return ProfileCodec.encodeRemote(merged.withoutEmptyCounters(), NO_DEVICE) ==
            ProfileCodec.encodeRemote(account.withoutEmptyCounters(), NO_DEVICE)
    }

    /** Un compteur vide n'apporte rien (maximum avec zéro) : l'absent et le vide se valent. */
    private fun Profile.withoutEmptyCounters() = copy(dev = dev.filterValues { it != Counter() })

    /** Le profil tel que le compte le voit après l'écriture (dev[deviceId] = mine). */
    private fun Profile.asRemote(deviceId: String): Profile = copy(dev = dev + (deviceId to mine), mine = Counter())

    private companion object {
        /** Identifiant d'appareil qui n'existe nulle part : fusion vue du compte, sans « mine ». */
        const val NO_DEVICE = "\u0000compte"
    }
}
