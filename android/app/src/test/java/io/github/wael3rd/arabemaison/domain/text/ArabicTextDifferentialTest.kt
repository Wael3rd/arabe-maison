package io.github.wael3rd.arabemaison.domain.text

import io.github.wael3rd.arabemaison.TestSupport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Compare chaque résultat à celui des fonctions de js/util.js (fixture générée par android/tools/engine/gen.cjs). */
class ArabicTextDifferentialTest {
    private val fx: JsonObject = Json.parseToJsonElement(TestSupport.resource("text-fixture.json")).jsonObject
    private fun JsonArray.strings() = map { it.jsonPrimitive.content }

    @Test fun normalisationsEtDecoupes() {
        val items = fx["strings"]!!.jsonArray
        assertTrue(items.size > 500)
        for (e in items) {
            val o = e.jsonObject
            val s = o["s"]!!.jsonPrimitive.content
            assertEquals("normAr($s)", o["normAr"]!!.jsonPrimitive.content, ArabicText.normAr(s))
            assertEquals("normFr($s)", o["normFr"]!!.jsonPrimitive.content, ArabicText.normFr(s))
            assertEquals("arLetters($s)", o["letters"]!!.jsonArray.strings(), ArabicText.arLetters(s))
            assertEquals("tokensAr($s)", o["tokensAr"]!!.jsonArray.strings(), ArabicText.tokensAr(s))
            assertEquals("tokensFr($s)", o["tokensFr"]!!.jsonArray.strings(), ArabicText.tokensFr(s))
        }
    }

    @Test fun similarite() {
        val items = fx["similarity"]!!.jsonArray
        assertTrue(items.size > 1000)
        for (e in items) {
            val o = e.jsonObject
            val a = o["a"]!!.jsonPrimitive.content
            val b = o["b"]!!.jsonPrimitive.content
            assertEquals("similarity($a,$b)", o["v"]!!.jsonPrimitive.double, ArabicText.similarity(a, b), 0.0)
        }
    }

    @Test fun reconnaissanceVocale() {
        val items = fx["speech"]!!.jsonArray
        assertTrue(items.size > 2000)
        var oks = 0
        for (e in items) {
            val o = e.jsonObject
            val alts = o["alts"]!!.jsonArray.strings()
            val ar = o["ar"]!!.jsonPrimitive.content
            val lat = o["lat"]!!.jsonPrimitive.content
            val want = o["r"]!!.jsonObject
            val got = ArabicText.speechMatch(alts, ar, lat)
            val msg = "speechMatch($alts, $ar, $lat)"
            assertEquals(msg, want["ok"]!!.jsonPrimitive.boolean, got.ok)
            assertEquals(msg, want["score"]!!.jsonPrimitive.double, got.score, 0.0)
            assertEquals(msg, want["heard"]!!.jsonPrimitive.content, got.heard)
            if (got.ok) oks++
        }
        assertTrue("il faut des cas reconnus ET refusés", oks > 100 && oks < items.size - 100)
    }
}
