package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import org.junit.Assert.*
import org.junit.Test

class NeighbourhoodTest {
    private fun stop(id: Long) = Stop(id, "$id", "Durak $id", 37.5, 36.9)
    private val all = groupNeighbourhoods(listOf(stop(1) to "Bahçeli Evler", stop(2) to "Bahçelievler", stop(3) to "Bahçeli Evler",
        stop(4) to "Şazi Bey", stop(5) to "Yeni Şehir", stop(6) to "Şehit Abdullah Çavuş"))

    @Test fun `spellings of the same neighbourhood are merged`() {
        val b = all.single { foldTr(it.name) == "bahcelievler" }
        assertEquals("Bahçeli Evler", b.name); assertEquals(3, b.stops.size)
    }
    @Test fun `search ignores turkish letters spaces and the word mahalle`() {
        assertEquals("Şazi Bey", matchNeighbourhoods("sazibey mah", all).single().name)
        assertEquals("Şazi Bey", matchNeighbourhoods("ŞAZİ BEY MAHALLESİ", all).single().name)
        assertEquals(listOf("Şehit Abdullah Çavuş", "Yeni Şehir"), matchNeighbourhoods("şehi", all).map { it.name }) // başlayan önce
        assertTrue(matchNeighbourhoods("ba", all).isEmpty()) // 3 harften kısa aranmaz
    }
    @Test fun `history keeps newest first without duplicates`() {
        var h = emptyList<String>()
        listOf("H/1", "Piazza", "h/1", " ", "Otogar").forEach { h = pushHistory(h, it) }
        assertEquals(listOf("Otogar", "h/1", "Piazza"), h)
        assertEquals(8, (1..20).fold(emptyList<String>()) { acc, i -> pushHistory(acc, "arama $i") }.size)
    }
}
