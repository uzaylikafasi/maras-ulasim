package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class ReminderTripsTest {
    private val model = OfflineModel.parse(testModelJson())
    private val favorites = listOf(Line(500, 1, "T/1", "BAŞLANGIÇ - SON", "Gidiş"), Line(999, 1, "YOK", "X", "Gidiş"))
    private fun at(time: String) = ZonedDateTime.parse("2026-11-11T$time:00+03:00[Europe/Istanbul]")

    @Test fun nextDepartureOfAFavoriteLine() {
        assertEquals("İlk duraktan sıradaki sefer: T/1 10:30", nextTripsText(model, favorites, at("10:05")))
    }

    @Test fun nothingWhenNoTripIsLeftOrNoFavorite() {
        assertNull(nextTripsText(model, favorites, at("11:00")))
        assertNull(nextTripsText(model, emptyList(), at("09:00")))
    }
}
