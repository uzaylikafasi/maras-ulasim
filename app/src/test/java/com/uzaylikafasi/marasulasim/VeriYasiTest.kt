package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class VeriYasiTest {
    @get:Rule val tmp = TemporaryFolder()
    private val taken = Instant.parse("2026-12-08T10:00:00Z")
    private fun result(seconds: Int = 300, stale: Boolean = false, offline: Boolean = false) = ApiResult(JSONObject().put("buses", JSONArray().put(
        JSONObject().put("busCode", "H/1").put("plate", "46 A 1").put("lineId", "9").put("timeToStop", seconds))), taken.toString(), stale = stale, offline = offline)

    @Test fun `live data waiting on the screen is marked old only when the switch is on`() {
        val later = taken.plusSeconds(120)
        assertFalse(VeriYasi.waitedOnScreen(result(), taken.plusSeconds(20), on = true))
        assertFalse(VeriYasi.waitedOnScreen(result(), taken.plusSeconds(60), on = true)) // yavaş yenilemede etiket gidip gelmez
        assertTrue(VeriYasi.waitedOnScreen(result(), later, on = true)); assertFalse(VeriYasi.waitedOnScreen(result(), later, on = false))
        // Geri sayım ve tarife tahmini kendi etiketini taşır
        assertFalse(VeriYasi.waitedOnScreen(result(stale = true), later, on = true)); assertFalse(VeriYasi.waitedOnScreen(result(offline = true), later, on = true))
    }

    @Test fun `counted down answer shows the clock of the data and keeps it after a restart`() = runBlocking {
        val now = taken.plusSeconds(600).toEpochMilli()
        val e = StopArrivals({ result(stale = true) }, null, shared = true, clock = { now }).get(1)
        assertEquals(taken.toEpochMilli(), VeriYasi.clockOf(e, on = true)); assertEquals(now, VeriYasi.clockOf(e, on = false))
        StopArrivals({ result() }, tmp.root, shared = true, clock = { taken.toEpochMilli() + 5_000 }).get(2)
        val restored = StopArrivals({ error("ağ yok") }, tmp.root, shared = true).peek(2)!!
        assertEquals(taken.toEpochMilli(), restored.dataAt); assertEquals(taken.toEpochMilli() + 5_000, restored.fetchedAt)
    }

    @Test fun `widget does not claim to be live`() {
        assertEquals("son veri", VeriYasi.widgetLabel(estimate = false, on = true)); assertEquals("canlı", VeriYasi.widgetLabel(estimate = false, on = false))
        assertEquals("tahmin", VeriYasi.widgetLabel(estimate = true, on = true))
        assertEquals("14:05 · Gözde", VeriYasi.narrowName("Gözde", "14:05", on = true)); assertEquals("Gözde", VeriYasi.narrowName("Gözde", "14:05", on = false))
    }

    @Test fun `tracking card says old when polling stopped`() {
        val item = ArrivalAlert(id = "a", stop = Stop(1, "1", "Durak", null, null), arrival = Arrival("H/1", "46 A 1", "", "", lineId = "9"),
            minutes = 5, status = "Tahmini varış: 5 dk", checkedAt = 1_000_000)
        assertEquals("Tahmini varış: 5 dk", VeriYasi.trackingStatus(item, 1_000_000 + 60_000, on = true))
        assertEquals("Tahmini varış: 5 dk · veri eski", VeriYasi.trackingStatus(item, 1_000_000 + 600_000, on = true))
        assertEquals("Tahmini varış: 5 dk", VeriYasi.trackingStatus(item, 1_000_000 + 600_000, on = false))
        assertEquals("Takip durdu", VeriYasi.trackingStatus(item.copy(active = false, status = "Takip durdu"), 9_000_000, on = true))
    }

    @Test fun `open bus sheet follows the refreshed stop answer`() {
        val opened = Arrival("H/1", "46 A 1", "5 dk", "", seconds = 300, lineId = "9")
        val fresh = VeriYasi.latest(opened, result(200), on = true)
        assertEquals(200, fresh.arrival.seconds); assertFalse(fresh.old)
        assertEquals(VeriYasi.Open(opened, false), VeriYasi.latest(opened, null, on = true)) // yenileniyor
    }

    @Test fun `bus that left the list keeps its last time but is not called live`() {
        val last = Arrival("H/1", "46 B 2", "1 dk", "", seconds = 60, lineId = "9")
        assertEquals(VeriYasi.Open(last, true), VeriYasi.latest(last, result(200), on = true))
        assertEquals(VeriYasi.Open(last, true), VeriYasi.latest(last, null, failed = true, on = true))
        assertEquals(VeriYasi.Open(last, false), VeriYasi.latest(last, result(200), on = false)); assertEquals(VeriYasi.Open(last, false), VeriYasi.latest(last, null, failed = true, on = false))
    }
}
