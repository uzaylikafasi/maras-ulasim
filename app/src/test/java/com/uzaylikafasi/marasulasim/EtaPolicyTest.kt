package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import org.junit.Assert.*
import org.junit.Test

class EtaPolicyTest {
    @Test fun `source time is stretched by the measured ratio`() {
        assertEquals(451, Eta.corrected(300)) // kaynak 5 dk -> 7,5 dk
        assertEquals(1092, Eta.corrected(1050)); assertEquals(1248, Eta.corrected(1200)) // uzak otobüste oran 1.04'te kalır
    }
    @Test fun `a bus at the stop is not pushed away`() {
        assertEquals(0, Eta.corrected(0)); assertEquals(34, Eta.corrected(30))
        assertTrue((0..1500 step 30).zipWithNext().all { (a, b) -> Eta.corrected(a) <= Eta.corrected(b) }) // süre hiç geri gitmez
    }
    @Test fun `timetable estimates are shown as they are`() {
        val a = Arrival("H/1", "P", "5 dk", "", seconds = 300)
        assertEquals(300, displaySeconds(a, offline = true)); assertEquals(Eta.corrected(300), displaySeconds(a, offline = false))
        assertNull(displaySeconds(Arrival("H/1", "P", "Kalkış bekleniyor", ""), offline = false))
    }
}
