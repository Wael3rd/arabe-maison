package io.github.wael3rd.arabemaison.content

import io.github.wael3rd.arabemaison.TestSupport
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ContentRepositoryTest {
    private val base = TestSupport.content
    private val json = Json { encodeDefaults = true }
    private lateinit var dir: File
    private lateinit var cache: File

    @Before fun setUp() { dir = Files.createTempDirectory("cr").toFile(); cache = File(dir, "content-cache.json") }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun text(c: Content) = json.encodeToString(Content.serializer(), c)
    private fun repo(fetch: () -> String?) = ContentRepositoryImpl({ TestSupport.assetFile.readText() }, cache, fetch)
    private fun newer(c: Content = base, date: String = "2099-01-01", f: (Content) -> Content = { it }) = f(c.copy(updatedAt = date))

    @Test fun chargeLaCopieEmbarquee() = runBlocking {
        val r = repo { null }
        assertEquals(null, r.content.value)
        r.load()
        assertEquals(base, r.content.value)
    }

    @Test fun refreshAccepteUneVersionPlusRecenteEtEcritLeCache() = runBlocking {
        val v2 = newer(base) { it.copy(title = "Nouveau") }
        val r = repo { text(v2) }
        r.load()
        assertTrue(r.refresh())
        assertEquals("Nouveau", r.content.value!!.title)
        assertTrue(cache.isFile)
        assertFalse(File(dir, "content-cache.json.tmp").exists())
        // un nouveau dépôt relit le cache
        val r2 = repo { null }
        r2.load()
        assertEquals("Nouveau", r2.content.value!!.title)
    }

    @Test fun refreshIdentiqueNeChangeRien() = runBlocking {
        val r = repo { text(base) }
        r.load()
        assertFalse(r.refresh())
    }

    @Test fun refreshRefuseUnIdentifiantDUniteManquant() = runBlocking {
        val r = repo { text(newer { it.copy(units = it.units.filter { u -> u.id != "u3" }) }) }
        r.load()
        assertFalse(r.refresh()); assertEquals(base, r.content.value); assertFalse(cache.exists())
    }

    @Test fun refreshRefuseUnIdentifiantDeMotManquant() = runBlocking {
        val r = repo { text(newer { c -> c.copy(units = c.units.map { u -> if (u.id == "u2") u.copy(vocab = u.vocab.drop(1)) else u }) }) }
        r.load()
        assertFalse(r.refresh()); assertEquals(base, r.content.value); assertFalse(cache.exists())
    }

    @Test fun refreshRefuseUneVersionPlusAncienne() = runBlocking {
        val r = repo { text(newer(date = "2020-01-01")) }
        r.load()
        assertFalse(r.refresh()); assertEquals(base, r.content.value)
    }

    @Test fun refreshRefuseIllisibleVideOuReseauEnPanne() = runBlocking {
        for (f in listOf<() -> String?>({ "pas du json" }, { text(newer { it.copy(units = emptyList()) }) }, { null }, { error("réseau") })) {
            val r = repo(f)
            r.load()
            assertFalse(r.refresh()); assertEquals(base, r.content.value); assertFalse(cache.exists())
        }
    }

    @Test fun refreshAccepteDuContenuEnPlus() = runBlocking {
        val extra = Word("u1w99", fr = "plus", ar = "زِيَادَةٌ", lat = "ziyaada")
        val v = newer { c -> c.copy(units = c.units.map { u -> if (u.id == "u1") u.copy(vocab = u.vocab + extra) else u }) }
        val r = repo { text(v) }
        r.load()
        assertTrue(r.refresh())
        assertNotNull(r.content.value!!.allWords.firstOrNull { it.id == "u1w99" })
    }

    @Test fun cacheInvalideOuPlusAncienQueLEmbarqueEstIgnore() = runBlocking {
        cache.writeText("{ cassé")
        val r = repo { null }; r.load()
        assertEquals(base, r.content.value)
        cache.writeText(text(newer(date = "2001-01-01")))
        val r2 = repo { null }; r2.load()
        assertEquals(base, r2.content.value)
        cache.writeText(text(newer { it.copy(units = it.units.drop(1)) }))
        val r3 = repo { null }; r3.load()
        assertEquals(base, r3.content.value)
    }
}
