package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicInteger

class StopArrivalsTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun result(seconds: Int, offline: Boolean = false) = ApiResult(JSONObject().put("buses", org.json.JSONArray().put(
        JSONObject().put("busCode", "H/1").put("plate", "46 A 1").put("remaining_time", "${seconds / 60} dk").put("timeToStop", seconds))), "2026-12-08T10:00:00Z", offline = offline)

    @Test fun `widgets and notification asking the same stop share one request`() = runBlocking {
        val calls = AtomicInteger()
        val cache = StopArrivals({ calls.incrementAndGet(); delay(100); result(300) }, tmp.root)
        (1..5).map { async { cache.get(42) } }.awaitAll()
        assertEquals(1, calls.get())
        cache.get(42, force = true)
        assertEquals(2, calls.get())
    }

    @Test fun `remaining time counts down from the fetch time and drops passed buses`() = runBlocking {
        var now = 1_000_000L
        val cache = StopArrivals({ result(300) }, null, shared = true, clock = { now })
        val e = cache.get(1)
        assertEquals(300, e.upcoming(now).single().second) // süre depodan hazır gelir, burada yeniden pay eklenmez
        assertEquals(300 - 120, e.upcoming(now + 120_000).single().second)
        assertTrue(e.upcoming(now + 600_000).isEmpty())
    }

    @Test fun `switch off adds waiting while showing live data but not to an estimate`() = runBlocking {
        val live = StopArrivals({ result(300) }, null, shared = false, clock = { 0L }).get(1)
        assertEquals(451 - 60, live.upcoming(60_000).single().second)
        val estimate = StopArrivals({ result(300, offline = true) }, null, shared = false, clock = { 0L }).get(1)
        assertEquals(300 - 60, estimate.upcoming(60_000).single().second)
    }

    @Test fun `last live answer survives a restart but an estimate is not saved`() = runBlocking {
        StopArrivals({ result(240) }, tmp.root).get(7)
        val restored = StopArrivals({ error("ağ yok") }, tmp.root).peek(7)
        assertNotNull(restored); assertEquals(240, restored!!.arrivals.single().seconds)
        StopArrivals({ result(60, offline = true) }, tmp.root).get(8)
        assertNull(StopArrivals({ error("ağ yok") }, tmp.root).peek(8))
    }
}
