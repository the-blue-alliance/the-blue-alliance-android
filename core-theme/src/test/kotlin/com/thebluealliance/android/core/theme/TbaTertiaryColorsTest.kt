package com.thebluealliance.android.core.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TbaTertiaryColorsTest {
    private fun contrast(
        a: Color,
        b: Color,
    ): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    @Test
    fun `tertiary palette is the TBA Blue palette`() {
        with(TbaPaletteTokens) {
            listOf(
                Primary10 to Tertiary10,
                Primary20 to Tertiary20,
                Primary30 to Tertiary30,
                Primary40 to Tertiary40,
                Primary50 to Tertiary50,
                Primary60 to Tertiary60,
                Primary70 to Tertiary70,
                Primary80 to Tertiary80,
                Primary90 to Tertiary90,
                Primary95 to Tertiary95,
                Primary99 to Tertiary99,
            ).forEach { (primary, tertiary) -> assertEquals(primary, tertiary) }
        }
    }

    @Test
    fun `tertiary roles use standard tones of the TBA Blue palette`() {
        assertEquals(TbaPaletteTokens.Primary40, TbaLightColorTokens.Tertiary)
        assertEquals(TbaPaletteTokens.Primary100, TbaLightColorTokens.OnTertiary)
        assertEquals(TbaPaletteTokens.Primary90, TbaLightColorTokens.TertiaryContainer)
        assertEquals(TbaPaletteTokens.Primary30, TbaLightColorTokens.OnTertiaryContainer)
        assertEquals(TbaPaletteTokens.Primary80, TbaDarkColorTokens.Tertiary)
        assertEquals(TbaPaletteTokens.Primary20, TbaDarkColorTokens.OnTertiary)
        assertEquals(TbaPaletteTokens.Primary30, TbaDarkColorTokens.TertiaryContainer)
        assertEquals(TbaPaletteTokens.Primary90, TbaDarkColorTokens.OnTertiaryContainer)
    }

    @Test
    fun `tertiary fixed roles use standard tones of the TBA Blue palette in both modes`() {
        listOf(
            TbaPaletteTokens.Primary90 to
                listOf(TbaLightColorTokens.TertiaryFixed, TbaDarkColorTokens.TertiaryFixed),
            TbaPaletteTokens.Primary80 to
                listOf(TbaLightColorTokens.TertiaryFixedDim, TbaDarkColorTokens.TertiaryFixedDim),
            TbaPaletteTokens.Primary10 to
                listOf(TbaLightColorTokens.OnTertiaryFixed, TbaDarkColorTokens.OnTertiaryFixed),
            TbaPaletteTokens.Primary30 to
                listOf(
                    TbaLightColorTokens.OnTertiaryFixedVariant,
                    TbaDarkColorTokens.OnTertiaryFixedVariant,
                ),
        ).forEach { (tone, roles) -> roles.forEach { assertEquals(tone, it) } }
    }

    @Test
    fun `onTertiaryContainer meets AA on tertiaryContainer`() {
        val light =
            contrast(TbaLightColorTokens.OnTertiaryContainer, TbaLightColorTokens.TertiaryContainer)
        val dark =
            contrast(TbaDarkColorTokens.OnTertiaryContainer, TbaDarkColorTokens.TertiaryContainer)
        assertTrue(light >= 4.5f, "light is $light:1")
        assertTrue(dark >= 4.5f, "dark is $dark:1")
    }
}
