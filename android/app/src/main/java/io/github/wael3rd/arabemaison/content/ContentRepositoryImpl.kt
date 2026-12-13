package io.github.wael3rd.arabemaison.content

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.wael3rd.arabemaison.audio.TnClips
import io.github.wael3rd.arabemaison.audio.withTnLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Règles pour accepter une nouvelle version du cours (jamais de perte de progression) : elle se lit,
 * a des unités, garde TOUS les identifiants d'unités et de mots du contenu actuel, et n'est pas plus ancienne.
 */
object ContentPolicy {
    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    fun parse(text: String): Content? = runCatching { json.decodeFromString(Content.serializer(), text) }.getOrNull()

    fun unitIds(c: Content): Set<String> = c.units.map { it.id }.toSet()
    fun wordIds(c: Content): Set<String> = c.allWords.map { it.id }.toSet()

    fun accepts(current: Content, candidate: Content): Boolean =
        candidate.units.isNotEmpty() &&
            candidate.updatedAt >= current.updatedAt &&
            unitIds(candidate).containsAll(unitIds(current)) &&
            wordIds(candidate).containsAll(wordIds(current))
}

/**
 * Le cours : copie embarquée (assets/content.json), puis copie en cache (filesDir/content-cache.json) si elle
 * existe et est valide, puis [refresh] depuis la version publiée.
 */
class ContentRepositoryImpl internal constructor(
    private val readAsset: () -> String,
    private val cacheFile: File,
    private val fetch: () -> String?,
    /** Tunisien en lettres arabes des répliques enregistrées (identifiant <unité>d<n> → texte). */
    private val tnLines: () -> Map<String, String> = { emptyMap() },
) : ContentRepository {

    @Inject
    constructor(@ApplicationContext ctx: Context) : this(
        readAsset = { ctx.assets.open("content.json").bufferedReader().use { it.readText() } },
        cacheFile = File(ctx.filesDir, "content-cache.json"),
        fetch = ::httpGet,
        tnLines = { TnClips.load(ctx).lines },
    )

    private val flow = MutableStateFlow<Content?>(null)
    override val content: StateFlow<Content?> = flow

    override suspend fun load() {
        if (flow.value != null) return
        flow.value = withContext(Dispatchers.IO) {
            val embedded = ContentPolicy.parse(readAsset()) ?: error("content.json embarqué illisible")
            val cached = runCatching { cacheFile.takeIf { it.isFile }?.readText() }.getOrNull()?.let(ContentPolicy::parse)
            (if (cached != null && ContentPolicy.accepts(embedded, cached)) cached else embedded).withTnLines(tnLines())
        }
    }

    override suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        load()
        val current = flow.value ?: return@withContext false
        val text = runCatching { fetch() }.getOrNull() ?: return@withContext false
        val candidate = ContentPolicy.parse(text) ?: return@withContext false
        if (!ContentPolicy.accepts(current, candidate)) return@withContext false
        if (!writeCacheAtomically(text)) return@withContext false
        val filled = candidate.withTnLines(tnLines())
        val changed = filled != current
        flow.value = filled
        changed
    }

    private fun writeCacheAtomically(text: String): Boolean = runCatching {
        cacheFile.parentFile?.mkdirs()
        val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
        tmp.writeText(text)
        Files.move(tmp.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }.isSuccess

    companion object {
        const val URL_ONLINE = "https://wael3rd.github.io/arabe-maison/content.json"

        /** GET avec délai de 8 s, à appeler hors du thread principal. */
        internal fun httpGet(): String? {
            val c = URL(URL_ONLINE).openConnection() as HttpURLConnection
            return try {
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.requestMethod = "GET"
                if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
            } finally {
                c.disconnect()
            }
        }
    }
}
