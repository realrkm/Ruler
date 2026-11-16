package com.ruler.ar.domain.format

import com.ruler.ar.domain.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitFormatterTest {

    private companion object {
        const val INCH_IN_METERS = 1f / 39.3700787f
    }

    @Test
    fun `formatLength clamps negative and zero values`() {
        assertEquals("0 mm", UnitFormatter.formatLength(0f, UnitSystem.METRIC))
        assertEquals("0 mm", UnitFormatter.formatLength(-1.5f, UnitSystem.METRIC))
        assertEquals("0\"", UnitFormatter.formatLength(0f, UnitSystem.IMPERIAL))
        assertEquals("0\"", UnitFormatter.formatLength(-2.0f, UnitSystem.IMPERIAL))
    }

    @Test
    fun `formatLength formats metric boundaries mm cm and m`() {
        assertEquals("45 mm", UnitFormatter.formatLength(0.045f, UnitSystem.METRIC))
        assertEquals("99 mm", UnitFormatter.formatLength(0.099f, UnitSystem.METRIC))
        assertEquals("10.0 cm", UnitFormatter.formatLength(0.10f, UnitSystem.METRIC))
        assertEquals("52.3 cm", UnitFormatter.formatLength(0.523f, UnitSystem.METRIC))
        assertEquals("99.9 cm", UnitFormatter.formatLength(0.999f, UnitSystem.METRIC))
        assertEquals("1.00 m", UnitFormatter.formatLength(1.00f, UnitSystem.METRIC))
        assertEquals("2.45 m", UnitFormatter.formatLength(2.45f, UnitSystem.METRIC))
    }

    @Test
    fun `formatLength formats imperial fractional inches and feet`() {
        assertEquals("1/16\"", UnitFormatter.formatLength(INCH_IN_METERS / 16f, UnitSystem.IMPERIAL))
        assertEquals("1/8\"", UnitFormatter.formatLength(INCH_IN_METERS / 8f, UnitSystem.IMPERIAL))
        assertEquals("1/4\"", UnitFormatter.formatLength(INCH_IN_METERS / 4f, UnitSystem.IMPERIAL))
        assertEquals("1/2\"", UnitFormatter.formatLength(INCH_IN_METERS / 2f, UnitSystem.IMPERIAL))
        assertEquals("3 3/4\"", UnitFormatter.formatLength(3.75f * INCH_IN_METERS, UnitSystem.IMPERIAL))
        assertEquals("6\"", UnitFormatter.formatLength(6f * INCH_IN_METERS, UnitSystem.IMPERIAL))
        assertEquals("1' 0\"", UnitFormatter.formatLength(12f * INCH_IN_METERS, UnitSystem.IMPERIAL))
        assertEquals("2' 6 1/2\"", UnitFormatter.formatLength(30.5f * INCH_IN_METERS, UnitSystem.IMPERIAL))
    }

    @Test
    fun `formatArea clamps negative and zero values`() {
        assertEquals("0.00 m²", UnitFormatter.formatArea(0f, UnitSystem.METRIC))
        assertEquals("0.00 m²", UnitFormatter.formatArea(-3.5f, UnitSystem.METRIC))
        assertEquals("0.00 ft²", UnitFormatter.formatArea(0f, UnitSystem.IMPERIAL))
        assertEquals("0.00 ft²", UnitFormatter.formatArea(-3.5f, UnitSystem.IMPERIAL))
    }

    @Test
    fun `formatArea formats metric and imperial areas`() {
        assertEquals("1.50 m²", UnitFormatter.formatArea(1.5f, UnitSystem.METRIC))
        assertEquals("10.00 m²", UnitFormatter.formatArea(10f, UnitSystem.METRIC))
        assertEquals("16.15 ft²", UnitFormatter.formatArea(1.5f, UnitSystem.IMPERIAL))
        assertEquals("107.64 ft²", UnitFormatter.formatArea(10f, UnitSystem.IMPERIAL))
    }
}
