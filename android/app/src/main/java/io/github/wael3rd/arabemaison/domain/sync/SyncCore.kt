package io.github.wael3rd.arabemaison.domain.sync

import io.github.wael3rd.arabemaison.data.ProgressRepository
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

    /** setDoc(familles/{uid}, { gone, pin, pinAt, email, at }, { merge: true }). */
    suspend fun mergeFamily(uid: String, gone: Map<String, Long>, pin: String?, pinAt: Long, email: String)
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
 * - la garde des champs inconnus (faille 10, dans SyncMerge).
 * Aucun appel réseau ne se fait sous le verrou du dépôt.
 */
class SyncCore(
    private val repo: ProgressRepository,
    private val gateway: CloudGateway,
) {
    suspend fun syncOnce(user: CloudUser): SyncOutcome {
        // 1. Lire le compte.
        val fam = gateway.readFamily(user.uid) ?: FamilyDoc(emptyMap(), null, 0)
        val rawRemote = gateway.readProfiles(user.uid)
        val remoteJson = mutableMapOf<String, JsonObject>()
        val remote = mutableMapOf<String, Profile>()
        for ((id, raw) in rawRemote) {
            val obj = runCatching { ProfileCodec.json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: continue
            val p = ProfileCodec.decodeLocal(obj) ?: continue
            remoteJson[id] = obj
            remote[p.id] = p
        }

        val before = repo.syncSnapshot()
        if (before.accountUid != null && before.accountUid != user.uid && before.profiles.isNotEmpty()) {
            return SyncOutcome.AccountMismatch(before.accountUid, user.uid)
        }

        // 2. Fusionner le compte dans les profils locaux.
        var changed = false
        repo.applySync { s ->
            val applied = SyncMerge.applyRemote(
                SyncMerge.LocalSide(s.profiles, s.gone, s.currentId),
                SyncMerge.RemoteDoc(fam.gone, remote),
                s.deviceId,
                firstSync = user.uid !in s.syncedOnce,
            )
            changed = applied.changed
            var next = s.copy(
                profiles = applied.local.profiles,
                gone = applied.local.gone,
                currentId = applied.local.currentId,
                syncedOnce = s.syncedOnce + user.uid,
                accountUid = user.uid,
                goneDirty = s.goneDirty || !fam.gone.keys.containsAll(applied.local.gone.keys),
            )
            // Code parent : le plus récent (appareil ou compte) l'emporte.
            if (fam.pin != null && fam.pinAt > s.pinAt) next = next.copy(pinHash = fam.pin, pinAt = fam.pinAt)
            next
        }

        // 3. Écrire ce qui diffère, chaque profil dans une transaction (relire, fusionner, écrire).
        val mid = repo.syncSnapshot()
        val deviceId = mid.deviceId
        var wrote = 0
        val confirmed = mutableMapOf<String, Profile>()
        for (p in mid.profiles) {
            val mine = ProfileCodec.encodeRemote(p, deviceId)
            if (remoteJson[p.id] == mine) { confirmed[p.id] = p; continue }
            var merged: Profile? = null
            val written = gateway.transactProfile(user.uid, p.id, deviceId) { cur ->
                var q = p
                if (cur != null) {
                    val r = ProfileCodec.decodeLocal(cur)
                    if (r != null) {
                        if (r.id in mid.gone) return@transactProfile null
                        q = SyncMerge.mergeInto(p, r, deviceId)
                    }
                }
                merged = q
                ProfileCodec.encodeRemoteString(q, deviceId)
            }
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

        // 4. Suppressions et code parent.
        val end = repo.syncSnapshot()
        for (id in end.gone.keys) if (rawRemote.containsKey(id)) gateway.deleteProfile(user.uid, id)
        val famDiffers = fam.gone != end.gone || fam.pin != end.pinHash || fam.pinAt != end.pinAt
        if (famDiffers) gateway.mergeFamily(user.uid, end.gone, end.pinHash, end.pinAt, user.email)
        repo.applySync { it.copy(goneDirty = false) }
        return SyncOutcome.Done(changed, wrote)
    }

    /** Le profil tel que le compte le voit après l'écriture (dev[deviceId] = mine). */
    private fun Profile.asRemote(deviceId: String): Profile = copy(dev = dev + (deviceId to mine), mine = io.github.wael3rd.arabemaison.domain.model.Counter())
}
