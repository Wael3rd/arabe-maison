package io.github.wael3rd.arabemaison

import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.ContentPolicy
import io.github.wael3rd.arabemaison.domain.model.DoneMark
import io.github.wael3rd.arabemaison.domain.model.Profile
import io.github.wael3rd.arabemaison.domain.model.WordStat
import java.io.File

/** Le cours réel, lu depuis la copie embarquée (le dossier de travail des tests est android/app). */
object TestSupport {
    val assetFile = File("src/main/assets/content.json")
    val content: Content by lazy { ContentPolicy.parse(assetFile.readText())!! }

    fun resource(name: String): String =
        checkNotNull(TestSupport::class.java.classLoader.getResourceAsStream(name)) { "ressource absente : $name" }
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun profile(done: Collection<String> = emptyList(), words: Map<String, WordStat> = emptyMap()) =
        Profile(id = "p1", done = done.associateWith { DoneMark(1, 1L) }, words = words)
}
