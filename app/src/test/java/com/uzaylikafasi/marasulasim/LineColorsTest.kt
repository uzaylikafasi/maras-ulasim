package com.uzaylikafasi.marasulasim

import com.uzaylikafasi.marasulasim.data.*
import org.junit.Assert.*
import org.junit.Test

class LineColorsTest {
    private fun luminance(color: String): Double {
        val rgb = color.removePrefix("#").toInt(16)
        fun linear(shift: Int): Double {
            val c = ((rgb shr shift) and 255) / 255.0
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
    }
    private fun contrast(a: String, b: String): Double {
        val (x, y) = luminance(a) to luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }
    private fun hue(color: String): Double {
        val rgb = color.removePrefix("#").toInt(16)
        val r = (rgb shr 16) and 255; val g = (rgb shr 8) and 255; val b = rgb and 255
        val max = maxOf(r, g, b); val delta = (max - minOf(r, g, b)).toDouble()
        return ((when (max) { r -> (g - b) / delta; g -> (b - r) / delta + 2; else -> (r - g) / delta + 4 } * 60) + 360) % 360
    }

    // Harita zeminleri: tools/harita_stili.py PALET (zemin, park, ara yol, su).
    private val dayMap = listOf("#F1F3F4", "#D7ECD1", "#FFFFFF", "#B7D6EA")
    private val nightMap = listOf("#0F1724", "#13271F", "#223048", "#2C3D58", "#0B2236")

    @Test fun linesStandOutOnTheMap() {
        lineColors.forEach { c -> dayMap.forEach { bg -> assertTrue("$c / $bg", contrast(c, bg) >= 3.0) } }
        darkLineColors.forEach { c -> nightMap.forEach { bg -> assertTrue("$c / $bg", contrast(c, bg) >= 3.0) } }
    }

    @Test fun badgeTextIsReadable() {
        lineColors.forEach { assertEquals("#FFFFFF", lineTextColorFor(it)); assertTrue(contrast(it, "#FFFFFF") >= 4.5) }
        darkLineColors.forEach { assertEquals("#000000", lineTextColorFor(it)); assertTrue(contrast(it, "#000000") >= 4.5) }
    }

    @Test fun noOrangeAndNoBlueAtNight() {
        (lineColors + darkLineColors).forEach { assertFalse("Turuncu olmamalı: $it", hue(it) in 15.0..45.0) }
        darkLineColors.forEach { assertFalse("Mavi/camgöbeği olmamalı: $it", hue(it) in 170.0..250.0) }
        assertEquals(6, lineColors.distinct().size); assertEquals(6, darkLineColors.distinct().size)
    }

    @Test fun routesAndBadgesUseTheChosenPalette() {
        val codes = (0..12).map { "H/$it" }
        listOf(false, true).forEach { dark ->
            val colors = if (dark) darkLineColors else lineColors
            codes.forEachIndexed { index, code ->
                assertEquals(colors[index % colors.size], lineColorFor(code, codes, dark))
                assertEquals(colors[Math.floorMod(code.hashCode(), colors.size)], badgeColorFor(code, dark))
            }
        }
    }

    @Test fun textChoosesTheHigherContrastColor() {
        assertEquals("#000000", lineTextColorFor("#FFFFFF"))
        assertEquals("#FFFFFF", lineTextColorFor("#000000"))
    }

    @Test fun removingALineKeepsTheOthersColour() {
        val before = keepColorSlots(emptyList(), listOf("1", "2", "3"))
        val after = keepColorSlots(before, listOf("1", "3"))
        assertEquals(lineColorFor("3", before), lineColorFor("3", after))
        assertEquals(listOf("1", "4", "3"), keepColorSlots(after, listOf("1", "3", "4")))
    }
}
