package io.github.wael3rd.arabemaison

import io.github.wael3rd.arabemaison.data.PingPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SerializationTest {
    @Test
    fun roundTrip() {
        val p = PingPayload("a", "salam")
        assertEquals(p, Json.decodeFromString<PingPayload>(Json.encodeToString(p)))
    }
}
