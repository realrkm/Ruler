package com.ruler.ar.domain.format

import com.ruler.ar.domain.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitFormatterTest {

    @Test
    fun `formatLength formats metric mm cm and m`() {
        assertEquals("45 mm", UnitFormatter.formatLength(0.045f, UnitSystem.METRIC))
        assertEquals("52.3 cm", UnitFormatter.formatLength(0.523f, UnitSystem.METRIC))
        assertEquals("2.45 m", UnitFormatter.formatLength(2.45f, UnitSystem.METRIC))
    }

    @Test
    fun `formatLength formats imperial feet and fractional inches`() {
        assertEquals("1' 0\"", UnitFormatter.formatLength(0.3048f, UnitSystem.IMPERIAL))
        assertEquals("6\"", UnitFormatter.formatLength(0.1524f, UnitSystem.IMPERIAL))
    }

    @Test
    fun `formatArea formats metric and imperial areas`() {
        assertEquals("10.00 m²", UnitFormatter.formatArea(10f, UnitSystem.METRIC))
        assertEquals("107.64 ft²", UnitFormatter.formatArea(10f, UnitSystem.IMPERIAL))
    }
}
