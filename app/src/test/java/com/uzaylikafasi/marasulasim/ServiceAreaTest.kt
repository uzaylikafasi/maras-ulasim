package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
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

    @Test fun `other cities are outside`() {
        assertFalse(ServiceArea.contains(Coordinate(37.06, 37.38))) // Gaziantep
        assertFalse(ServiceArea.contains(Coordinate(39.93, 32.86))) // Ankara
        assertTrue(ServiceArea.contains(Coordinate(37.577, 36.877)))
    }
}
