package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EtaPolicyTest {
    @Test fun `source time is stretched by the measured waiting`() {
        assertEquals(451, Eta.arrival(300)) // kaynak 5 dk -> 7,5 dk
        assertEquals(1092, Eta.arrival(1050)); assertEquals(1248, Eta.arrival(1200)) // uzak otobüste oran 1.04'te kalır
    }
    @Test fun `no waiting is added when the bus is arriving or heading to this stop`() {
        assertEquals(0, Eta.arrival(-5)); assertEquals(60, Eta.arrival(60)); assertEquals(300, Eta.arrival(300, nextStopIsTarget = true))
    }
    @Test fun `waiting is bounded and a longer source never shows a shorter time`() {
        assertEquals(Eta.MAX_WAIT_SECONDS, Eta.arrival(40_000) - 40_000)
        assertTrue((0..3000 step 10).zipWithNext().all { (a, b) -> Eta.arrival(a) <= Eta.arrival(b) })
    }
    @Test fun `small bounces upwards are held but real delays and drops pass`() {
        assertEquals(300, Eta.steady(null, 300)); assertEquals(300, Eta.steady(300, 330)); assertEquals(360, Eta.steady(300, 360))
        assertEquals(280, Eta.steady(300, 280))
    }

    private fun raw(seconds: Int, nextStopId: Long = 1) = JSONObject().put("data", JSONObject().put("buses", JSONArray().put(
        JSONObject().put("busCode", "H/1").put("plate", "46 A 1").put("lineId", "9").put("timeToStop", seconds).put("nextStopId", nextStopId))))
        .put("meta", JSONObject().put("fetched_at", "2026-12-24T10:00:00Z")).toString()
    private fun bus(answer: String) = parseArrivals(decodeEnvelope(answer).objectData.requiredArray("buses")).single()

    @Test fun `live stop answer keeps the source time next to the shown one`() {
        val a = bus(StopEta { 0 }.apply(42, raw(300)))
        assertEquals(451, a.seconds); assertEquals(300, a.sourceSeconds); assertEquals("7 dk 31 sn", a.remaining)
    }
    @Test fun `refreshes do not jump back and forth`() {
        var now = 0L
        val eta = StopEta { now }
        assertEquals(451, bus(eta.apply(42, raw(300))).seconds)
        now = 15_000; assertEquals(451, bus(eta.apply(42, raw(315))).seconds) // küçük sıçrama tutulur
        now = 30_000; assertEquals(200, bus(eta.apply(42, raw(200, nextStopId = 42))).seconds) // sıradaki durak burası: pay yok
        now = 45_000; assertEquals(190, bus(eta.apply(42, raw(190, nextStopId = 41))).seconds) // kaynak geri alsa da uzamaz
        now = 600_000; assertEquals(451, bus(eta.apply(42, raw(300))).seconds) // eski hafıza kullanılmaz
    }
    @Test fun `waiting returns when the same bus is listed again for its next round`() {
        var now = 0L
        val eta = StopEta { now }
        assertEquals(90, bus(eta.apply(42, raw(90, nextStopId = 42))).seconds)
        now = 30_000; assertEquals(Eta.arrival(600), bus(eta.apply(42, raw(600, nextStopId = 7))).seconds)
    }
    @Test fun `unknown time and broken answer are left alone`() {
        assertEquals("yok", StopEta { 0 }.apply(1, "yok"))
        val unknown = JSONObject().put("data", JSONObject().put("buses", JSONArray().put(JSONObject().put("remaining_time", "Kalkış bekleniyor"))))
            .put("meta", JSONObject()).toString()
        assertNull(bus(StopEta { 0 }.apply(1, unknown)).seconds)
    }
    @Test fun `repository adds waiting once and the offline countdown keeps it`() = kotlinx.coroutines.runBlocking {
        val store = mutableMapOf<String, String>()
        val cache = object : ResponseCache {
            override fun read(key: String) = store[key]
            override fun write(key: String, raw: String) { store[key] = raw }
        }
        val server = okhttp3.mockwebserver.MockWebServer()
        server.enqueue(okhttp3.mockwebserver.MockResponse().setBody(raw(300)))
        server.start()
        val repository = TransportRepository(TransportApi(), cache, clock = { java.time.Instant.parse("2026-12-24T10:02:00Z") })
        val base = server.url("").toString().trimEnd('/')
        val live = bus(repository.fetch(base, "", "/v1/stops/42", true).data.let { JSONObject().put("data", it).put("meta", JSONObject()).toString() })
        assertEquals(451, live.seconds)
        server.shutdown()
        val fallback = repository.fetch(base, "", "/v1/stops/42", true)
        val counted = parseArrivals(fallback.objectData.requiredArray("buses")).single()
        assertTrue(fallback.stale); assertEquals(451 - 120, counted.seconds); assertNull(counted.sourceSeconds)
    }
}
