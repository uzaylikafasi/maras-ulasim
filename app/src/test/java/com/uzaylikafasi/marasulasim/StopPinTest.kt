package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.Arrival
import org.junit.Assert.assertEquals
import org.junit.Test

class StopPinTest {
    private fun bus(code: String, dir: String = "", name: String = "", remaining: String = "") =
        Arrival(code, "46 A 1", remaining, "", name = name, direction = dir)

    @Test fun minutesRoundAndNow() {
        assertEquals("H/1 · Binevler · 3 dk", stopPinLine(bus("H/1", "Binevler"), 170))
        assertEquals("H/1 · Binevler · şimdi", stopPinLine(bus("H/1", "Binevler"), 59))
        assertEquals("H/1 · Binevler · 1 dk", stopPinLine(bus("H/1", "Binevler"), 60))
    }

    @Test fun fallbacks() {
        assertEquals("K/2 · Merkez · 5 dk", stopPinLine(bus("K/2", name = "Merkez", remaining = "5 dk"), null))
    }

    @Test fun atMostFourLines() {
        val list = (1..6).map { bus("H/$it", "Y") to (it * 120) as Int? }
        assertEquals(4, stopPinLines(list).size)
    }
}
