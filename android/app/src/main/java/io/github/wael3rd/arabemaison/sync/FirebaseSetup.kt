package io.github.wael3rd.arabemaison.sync

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import io.github.wael3rd.arabemaison.BuildConfig

/**
 * Initialisation de Firebase à la main (pas de google-services.json) à partir de BuildConfig :
 * clé API, projet et appId de la config web de la PWA (js/firebase-config.js, valeurs publiques).
 *
 * Avec -Parabe.emulatorHost=<hôte> : projet demo-arabe-maison (le préfixe demo- interdit tout accès au vrai
 * projet), Firestore sur <hôte>:8080 et Auth sur <hôte>:9099. Rien ne peut alors toucher arabe-maison.
 */
object FirebaseSetup {
    const val DEMO_PROJECT = "demo-arabe-maison"
    const val FIRESTORE_PORT = 8080
    const val AUTH_PORT = 9099

    val config = SyncConfig(
        configured = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotEmpty() || BuildConfig.FIREBASE_EMULATOR_HOST.isNotEmpty(),
        emulatorHost = BuildConfig.FIREBASE_EMULATOR_HOST,
    )

    fun options(emulatorHost: String = BuildConfig.FIREBASE_EMULATOR_HOST): FirebaseOptions {
        val b = FirebaseOptions.Builder()
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
        return if (emulatorHost.isNotEmpty()) b.setProjectId(DEMO_PROJECT).build()
        else b.setProjectId(BuildConfig.FIREBASE_PROJECT_ID).build()
    }

    /** L'application Firebase [name] (DEFAULT par défaut), créée une seule fois. */
    @Synchronized
    fun app(context: Context, name: String = FirebaseApp.DEFAULT_APP_NAME, emulatorHost: String = BuildConfig.FIREBASE_EMULATOR_HOST): FirebaseApp {
        FirebaseApp.getApps(context).firstOrNull { it.name == name }?.let { return it }
        val app = FirebaseApp.initializeApp(context.applicationContext, options(emulatorHost), name)
        val db = FirebaseFirestore.getInstance(app)
        val auth = FirebaseAuth.getInstance(app)
        // La vérité locale est dans Room : pas de cache disque Firestore (pas d'écriture fantôme rejouée plus tard).
        db.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
            .build()
        // Émulateur à brancher avant tout autre usage des instances.
        if (emulatorHost.isNotEmpty()) {
            check(app.options.projectId?.startsWith("demo-") == true) { "émulateur sans projet demo-" }
            db.useEmulator(emulatorHost, FIRESTORE_PORT)
            auth.useEmulator(emulatorHost, AUTH_PORT)
        }
        auth.setLanguageCode("fr")
        return app
    }
}
