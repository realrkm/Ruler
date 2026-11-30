package com.ruler.ar.domain.format

import com.ruler.ar.domain.model.InchFractionPrecision
import com.ruler.ar.domain.model.LengthUnit
import com.ruler.ar.domain.model.VolumeUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class ProUnitFormatterTest {

    @Test
    fun `formats granular metric units accurately`() {
        assertEquals("1425 mm", ProUnitFormatter.formatLength(1.425f, LengthUnit.MM))
        assertEquals("142.5 cm", ProUnitFormatter.formatLength(1.425f, LengthUnit.CM))
        assertEquals("5.25 cm", ProUnitFormatter.formatLength(0.0525f, LengthUnit.CM))
        assertEquals("1.43 m", ProUnitFormatter.formatLength(1.425f, LengthUnit.M))
    }

    @Test
    fun `formats imperial fractional precisions and yards accurately`() {
        // 13.5 inches = 0.3429 m -> 1' 1 1/2"
        val meters = 13.5f * 0.0254f
        assertEquals(
            "1' 1 1/2\"",
            ProUnitFormatter.formatLength(meters, LengthUnit.FEET_INCHES, InchFractionPrecision.SIXTEENTH)
        )
        assertEquals(
            "13 1/2\"",
            ProUnitFormatter.formatLength(meters, LengthUnit.INCH, InchFractionPrecision.EIGHTH)
        )
        assertEquals(
            "13.50 in",
            ProUnitFormatter.formatLength(meters, LengthUnit.INCH, InchFractionPrecision.DECIMAL)
        )
        // 3 yards = 2.7432 m
        assertEquals("3.00 yd", ProUnitFormatter.formatLength(2.7432f, LengthUnit.YARD))
    }

    @Test
    fun `formats area and volume units accurately`() {
        assertEquals("2.50 m²", ProUnitFormatter.formatArea(2.5f, LengthUnit.M))
        assertEquals("250.0 L", ProUnitFormatter.formatVolume(0.25f, VolumeUnit.LITER))
        assertEquals("1.000 m³", ProUnitFormatter.formatVolume(1.0f, VolumeUnit.CUBIC_METER))
        assertEquals("35.31 ft³", ProUnitFormatter.formatVolume(1.0f, VolumeUnit.CUBIC_FOOT))
    }
}
