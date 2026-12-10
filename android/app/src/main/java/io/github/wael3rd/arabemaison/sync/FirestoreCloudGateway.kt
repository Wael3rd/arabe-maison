package io.github.wael3rd.arabemaison.sync

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import io.github.wael3rd.arabemaison.domain.sync.CloudGateway
import io.github.wael3rd.arabemaison.domain.sync.FamilyDoc
import kotlinx.coroutines.tasks.await

/**
 * Le compte famille dans Firestore, exactement comme js/cloud.js :
 *  - familles/{uid} : { gone, pin, pinAt, email, at }, écrit en fusion (les champs inconnus restent) ;
 *  - familles/{uid}/profils/{id} : { p: <profil au format distant, en texte JSON>, at: <ms>, by: <deviceId> }.
 * Les règles firestore.rules exigent que p soit un texte de moins de 900 000 caractères.
 *
 * Les lectures passent par le serveur (Source.SERVER) : hors ligne, elles échouent tout de suite au lieu de
 * rendre un cache périmé ; le cache de Firestore ne sert à rien ici, la vérité locale est dans Room.
 */
class FirestoreCloudGateway(
    private val db: FirebaseFirestore,
    private val now: () -> Long = System::currentTimeMillis,
) : CloudGateway {

    private fun famRef(uid: String) = db.collection(FAMILIES).document(uid)
    private fun profCol(uid: String) = famRef(uid).collection(PROFILES)

    override suspend fun readFamily(uid: String): FamilyDoc? {
        val snap = famRef(uid).get(Source.SERVER).await()
        if (!snap.exists()) return null
        val gone = (snap.get("gone") as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
            val key = k as? String ?: return@mapNotNull null
            val at = (v as? Number)?.toLong() ?: return@mapNotNull null
            key to at
        }.toMap()
        return FamilyDoc(gone, snap.get("pin") as? String, (snap.get("pinAt") as? Number)?.toLong() ?: 0L)
    }

    override suspend fun readProfiles(uid: String): Map<String, String> {
        val snap = profCol(uid).get(Source.SERVER).await()
        val out = LinkedHashMap<String, String>()
        // Un document sans texte p est rendu tel quel (illisible) : la synchro le met de côté et ne l'écrase pas.
        for (d in snap.documents) out[d.id] = d.get("p") as? String ?: unreadableText(d.data)
        return out
    }

    override suspend fun transactProfile(uid: String, id: String, deviceId: String, compute: (String?) -> String?): String? {
        val ref = profCol(uid).document(id)
        return db.runTransaction { tx ->
            // null seulement si le document n'existe pas : un document existant mais illisible n'est jamais écrasé.
            val cur = tx.get(ref).let { if (it.exists()) it.get("p") as? String ?: unreadableText(it.data) else null }
            val next = compute(cur)
            if (next != null) {
                require(next.length < MAX_P) { "Profil trop gros pour le compte (${next.length} caractères)" }
                tx.set(ref, mapOf("p" to next, "at" to now(), "by" to deviceId))
            }
            next
        }.await()
    }

    override suspend fun deleteProfile(uid: String, id: String) {
        profCol(uid).document(id).delete().await()
    }

    override suspend fun mergeFamily(uid: String, gone: Map<String, Long>, pin: String?, pinAt: Long, email: String) {
        famRef(uid).set(familyPatch(gone, pin, pinAt, email, now()), SetOptions.merge()).await()
    }

    override fun listen(uid: String, onRemoteChange: () -> Unit): AutoCloseable {
        val a = profCol(uid).addSnapshotListener(MetadataChanges.EXCLUDE) { s, e ->
            if (e == null && s != null && !s.metadata.hasPendingWrites()) onRemoteChange()
        }
        val b = famRef(uid).addSnapshotListener(MetadataChanges.EXCLUDE) { s, e ->
            if (e == null && s != null && !s.metadata.hasPendingWrites()) onRemoteChange()
        }
        return AutoCloseable { a.remove(); b.remove() }
    }

    companion object {
        const val FAMILIES = "familles"
        const val PROFILES = "profils"
        /** Limite des règles Firestore (request.resource.data.p.size() < 900000). */
        const val MAX_P = 900_000
    }
}

/**
 * Ce que la synchro écrit dans familles/{uid}, en fusion (set + merge). En fusion, Firestore fusionne une carte
 * non vide champ par champ mais remplace le champ par une carte vide : gone vide n'est donc jamais envoyé (il
 * effacerait les suppressions écrites entre-temps par un autre appareil). Un code parent absent n'est jamais
 * envoyé non plus : le code du compte reste.
 */
fun familyPatch(gone: Map<String, Long>, pin: String?, pinAt: Long, email: String, at: Long): Map<String, Any> = buildMap {
    if (gone.isNotEmpty()) put("gone", gone)
    if (pin != null) { put("pin", pin); put("pinAt", pinAt) }
    put("email", email)
    put("at", at)
}

/** Texte d'un document de profil sans champ p lisible (jamais du JSON de profil : la synchro le met de côté). */
fun unreadableText(data: Map<String, Any?>?): String = "document sans texte p : $data"
