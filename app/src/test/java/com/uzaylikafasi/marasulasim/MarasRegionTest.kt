package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MarasRegionTest {
    private val tileJson = """{"tiles":["https://tiles.openfreemap.org/planet/20261220_080001_pt/{z}/{x}/{y}.pbf"],"minzoom":0,"maxzoom":14,"attribution":"© OpenStreetMap"}"""

    @Test fun `region stays inside the limits of the tile provider`() {
        assertEquals(1853, MarasRegion.tileCount()); assertTrue(MarasRegion.tileCount() <= MarasRegion.MAX_TILES)
        assertEquals(7123, MarasRegion.tileCount(14)) // bir yakınlaştırma daha sınırı aşar
        assertTrue(MarasRegion.EXPECTED_MB * 1_000_000L <= MarasRegion.MAX_BYTES)
    }

    @Test fun `both map styles are pinned to the downloaded tiles and keep the attribution`() {
        listOf("gunduz", "gece").forEach { name ->
            val style = File("src/main/assets/harita/$name.json").readText()
            val pinned = JSONObject(MarasRegion.pinnedStyle(style, tileJson))
            val source = pinned.getJSONObject("sources").getJSONObject("openmaptiles")
            assertFalse(source.has("url")); assertEquals("https://tiles.openfreemap.org/planet/20261220_080001_pt/{z}/{x}/{y}.pbf", source.getJSONArray("tiles").getString(0))
            assertEquals("© OpenStreetMap", source.getString("attribution")); assertEquals(14, source.getInt("maxzoom"))
            assertEquals(JSONObject(style).getJSONArray("layers").length(), pinned.getJSONArray("layers").length())
            assertEquals(JSONObject(style).getString("glyphs"), pinned.getString("glyphs"))
        }
    }

    @Test fun `unknown tile address is refused`() {
        listOf("""{"tiles":["https://baska.example/{z}/{x}/{y}.pbf"]}""", """{"tiles":["https://tiles.openfreemap.org/planet"]}""", """{"tiles":[]}""")
            .forEach { assertTrue(it, runCatching { MarasRegion.tileTemplate(it) }.isFailure) }
    }

    @Test fun `tiles are asked again only for another version`() {
        assertTrue(MarasRegion.newTiles(null, tileJson)); assertFalse(MarasRegion.newTiles(tileJson, tileJson))
        assertTrue(MarasRegion.newTiles(tileJson, tileJson.replace("20261220", "20261227")))
        assertTrue(runCatching { MarasRegion.newTiles(tileJson, "{}") }.isFailure)
    }

    @Test fun `camera moves only when it is outside`() {
        assertNull(MarasRegion.cameraWhenOffline(Coordinate(38.2, 37.19))) // Elbistan
        assertEquals(MarasRegion.START, MarasRegion.cameraWhenOffline(Coordinate(39.93, 32.86))) // Ankara
        assertEquals(MarasRegion.START, MarasRegion.cameraWhenOffline(null))
    }

    @Test fun `settings line tells state and size`() {
        assertTrue(regionLine(RegionState()).startsWith("Yüklü değil"))
        assertEquals("İniyor · %50 · 10 MB", regionLine(RegionState(RegionPhase.DOWNLOADING, 1000, 2000, 10_000_000)))
        assertEquals("Bekliyor; Wi-Fi'da kendiliğinden sürer · 10 MB indi", regionLine(RegionState(RegionPhase.WAITING, bytes = 10_000_000)))
        assertTrue(regionLine(RegionState(RegionPhase.READY, bytes = 22_000_000, finishedAt = 1_798_100_000_000)).startsWith("Telefonda · 22 MB · "))
    }

    @Test fun `short drops do not switch the map back and forth`() = runTest {
        val raw = MutableStateFlow(false); val seen = mutableListOf<Boolean>()
        val job = launch { mapOffline(raw, on = true).collect(seen::add) }
        runCurrent(); assertEquals(listOf(false), seen)
        raw.value = true; advanceTimeBy(3_000); raw.value = false; advanceTimeBy(10_000)
        assertEquals(listOf(false), seen)
        raw.value = true; advanceTimeBy(4_100); assertEquals(listOf(false, true), seen)
        raw.value = false; advanceTimeBy(1_000); raw.value = true; advanceTimeBy(10_000); assertEquals(listOf(false, true), seen)
        raw.value = false; advanceTimeBy(2_100); assertEquals(listOf(false, true, false), seen)
        job.cancel()
    }

    @Test fun `starting without internet is offline at once and the switch turns it all off`() = runTest {
        val seen = mutableListOf<Boolean>(); val off = mutableListOf<Boolean>()
        val a = launch { mapOffline(MutableStateFlow(true), on = true).collect(seen::add) }
        val b = launch { mapOffline(MutableStateFlow(true), on = false).collect(off::add) }
        runCurrent(); advanceTimeBy(10_000)
        assertEquals(listOf(true), seen); assertEquals(listOf(false), off)
        a.cancel(); b.cancel()
    }
}
