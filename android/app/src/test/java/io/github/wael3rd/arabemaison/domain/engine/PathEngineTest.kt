package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.TestSupport
import io.github.wael3rd.arabemaison.content.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PathEngineTest {
    private val content = TestSupport.content

    @Test fun identifiantsDEtapesIdentiquesALaPwa() {
        val expected = TestSupport.resource("node-ids.txt").trim().lines()
        val actual = PathEngine.allNodes(content).map { "${it.id}|${it.type.name.lowercase()}|${it.label}|${it.day?.key}" }
        assertEquals(expected, actual)
        assertEquals(81, actual.size)
    }

    @Test fun identifiantsPermanentsToujoursPresents() {
        val ids = TestSupport.resource("permanent-ids.txt").trim().lines()
        assertTrue(ids.size > 200)
        val units = content.units.map { it.id }.toSet()
        val words = content.allWords.map { it.id }.toSet()
        val nodes = PathEngine.allNodes(content).map { it.id }.toSet()
        val missing = ids.filter { line ->
            val (kind, id) = line.split(' ')
            when (kind) { "unit" -> id !in units; "word" -> id !in words; "node" -> id !in nodes; else -> true }
        }
        assertEquals("identifiants disparus (progression perdue)", emptyList<String>(), missing)
    }

    @Test fun copieEmbarqueeIdentiqueAuContentJsonDeLaRacine() {
        val root = File("../../content.json")
        assertTrue("content.json racine introuvable : ${root.absolutePath}", root.isFile)
        assertTrue("assets/content.json a dérivé de ../../content.json", root.readBytes().contentEquals(TestSupport.assetFile.readBytes()))
    }

    @Test fun progressionNormale() {
        val nodes = PathEngine.allNodes(content)
        var st = PathEngine.state(content, TestSupport.profile(), unlockAll = false)
        assertEquals("u1-learn1", st.currentId)
        assertEquals(NodeState.CURRENT, st.states["u1-learn1"])
        assertEquals(NodeState.LOCKED, st.states["u1-learn2"])
        st = PathEngine.state(content, TestSupport.profile(listOf("u1-learn1")), false)
        assertEquals(NodeState.DONE, st.states["u1-learn1"])
        assertEquals("u1-learn2", st.currentId)
        assertEquals(NodeState.LOCKED, st.states["u1-dialogue"])
        assertEquals("Unité 1 · ⭐ Nouveaux mots 2/3", PathEngine.whereIs(content, TestSupport.profile(listOf("u1-learn1"))))
        val all = TestSupport.profile(nodes.map { it.id })
        assertNull(PathEngine.state(content, all, false).currentId)
        assertEquals("Parcours terminé 🏆", PathEngine.whereIs(content, all))
    }

    @Test fun defiNeBloquePas() {
        val upToReview = listOf("u1-learn1", "u1-learn2", "u1-learn3", "u1-dialogue", "u1-tn", "u1-review")
        val st = PathEngine.state(content, TestSupport.profile(upToReview), unlockAll = false)
        assertEquals(NodeState.PENDING, st.states["u1-defi"])
        assertEquals(listOf("u1-defi"), st.pending.map { it.id })
        assertEquals("u2-learn1", st.currentId)
        // un défi plus loin reste verrouillé
        assertEquals(NodeState.LOCKED, st.states["u2-defi"])
    }

    @Test fun deverrouillerToutOuvreTout() {
        val st = PathEngine.state(content, TestSupport.profile(), unlockAll = true)
        assertEquals(NodeState.CURRENT, st.states["u1-learn1"])
        assertEquals(NodeState.OPEN, st.states["u1-learn2"])
        assertEquals(NodeState.OPEN, st.states["u12-checklist"])
        assertEquals(NodeState.PENDING, st.states["u3-defi"])
        assertTrue(st.states.values.none { it == NodeState.LOCKED })
    }

    @Test fun motAjouteAUneUniteDejaFaiteNeFaitJamaisReculer() {
        val u5 = content.units.first { it.id == "u5" }
        assertEquals(15, u5.vocab.size)
        val extra = Word(id = "u5w16", fr = "ajouté", ar = "جَدِيدٌ", lat = "jadiid")
        val grown = content.copy(units = content.units.map { if (it.id == "u5") it.copy(vocab = it.vocab + extra) else it })
        val nodes = PathEngine.allNodes(grown)
        assertEquals(listOf("u5-learn1", "u5-learn2", "u5-learn3", "u5-learn4"), nodes.filter { it.id.startsWith("u5-learn") }.map { it.id })
        val done = nodes.takeWhile { it.unit.num < 5 }.filter { it.type != NodeType.DEFI }.map { it.id } +
            listOf("u5-learn1", "u5-learn2", "u5-learn3", "u5-dialogue", "u5-tn", "u5-review", "u6-learn1")
        val st = PathEngine.state(grown, TestSupport.profile(done), unlockAll = false)
        assertEquals(NodeState.BONUS, st.states["u5-learn4"])
        assertEquals("u6-learn2", st.currentId)
        assertEquals(NodeState.LOCKED, st.states["u6-learn3"])
        assertEquals(NodeState.DONE, st.states["u5-review"])
        // l'étape bonus reste jouable : on la fait, elle devient DONE sans bouger la position courante
        val after = PathEngine.state(grown, TestSupport.profile(done + "u5-learn4"), false)
        assertEquals(NodeState.DONE, after.states["u5-learn4"])
        assertEquals("u6-learn2", after.currentId)
    }
}
