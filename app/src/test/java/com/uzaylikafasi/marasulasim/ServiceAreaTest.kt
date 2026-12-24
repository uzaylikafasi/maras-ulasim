package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ServiceAreaTest {
    private fun asset(name: String) = File("src/main/assets/$name")

    @Test fun `every bundled stop and route shape is inside the map area`() {
        val stops = JSONObject(asset("all-stops.json").readText()).getJSONArray("stops")
        for (i in 0 until stops.length()) stops.getJSONObject(i).let { assertTrue(ServiceArea.contains(Coordinate(it.getDouble("lat"), it.getDouble("lng")))) }
        val model = OfflineModel.parse(String(gunzip(asset("offline-model.json.gz").readBytes()), Charsets.UTF_8))
        model.stops.values.forEach { assertTrue(it.name, ServiceArea.contains(Coordinate(it.latitude, it.longitude))) }
        var points = 0
        model.lines.forEach { line -> line.shape?.let { shape ->
            for (i in 0 until shape.length()) shape.getJSONArray(i).let { p -> points++; assertTrue(line.code, ServiceArea.contains(Coordinate(p.getDouble(1), p.getDouble(0)))) }
        } }
        assertTrue(points > 1000)
    }

    private fun JSONArray.points() = (0 until length()).map { getJSONArray(it).let { p -> Coordinate(p.getDouble(1), p.getDouble(0)) } }
    /** Artı: saat yönünün tersine; eksi: saat yönünde. */
    private fun signedArea(ring: List<Coordinate>) = ring.zipWithNext().sumOf { (a, b) -> a.longitude * b.latitude - b.longitude * a.latitude } / 2

    @Test fun `mask is the world with the service area cut out`() {
        val geometry = JSONObject(ServiceArea.outsideMask()).getJSONObject("geometry")
        assertEquals("Polygon", geometry.getString("type"))
        val rings = geometry.getJSONArray("coordinates")
        assertEquals(2, rings.length())
        val world = rings.getJSONArray(0).points(); val hole = rings.getJSONArray(1).points()
        listOf(world, hole).forEach { assertEquals(5, it.size); assertEquals(it.first(), it.last()) }
        assertTrue(signedArea(world) > 0); assertTrue(signedArea(hole) < 0) // GeoJSON: delik dış halkanın tersine döner
        assertEquals(ServiceArea.MIN_LATITUDE, hole.minOf { it.latitude }, 0.0); assertEquals(ServiceArea.MAX_LATITUDE, hole.maxOf { it.latitude }, 0.0)
        assertEquals(ServiceArea.MIN_LONGITUDE, hole.minOf { it.longitude }, 0.0); assertEquals(ServiceArea.MAX_LONGITUDE, hole.maxOf { it.longitude }, 0.0)
        assertTrue(world.all { !ServiceArea.contains(it) })
    }

    @Test fun `recorded routes are inside the hole`() {
        val recorded = JSONObject(asset("recorded-routes.json").readText())
        var points = 0
        recorded.keys().forEach { path ->
            val data = recorded.getJSONObject(path).getJSONObject("data")
            data.optJSONObject("geometry")?.getJSONArray("coordinates")?.points()?.forEach { points++; assertTrue(path, ServiceArea.contains(it)) }
            data.optJSONArray("lineStops")?.objects()?.map(::parseStop)?.forEach { points++; assertTrue(path, ServiceArea.contains(Coordinate(it.latitude!!, it.longitude!!))) }
        }
        assertTrue(points > 0)
    }

    @Test fun `other cities are outside`() {
        assertFalse(ServiceArea.contains(Coordinate(37.06, 37.38))) // Gaziantep
        assertFalse(ServiceArea.contains(Coordinate(39.93, 32.86))) // Ankara
        assertTrue(ServiceArea.contains(Coordinate(37.577, 36.877)))
    }
}
