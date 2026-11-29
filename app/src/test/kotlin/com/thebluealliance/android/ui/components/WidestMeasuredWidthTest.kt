package com.thebluealliance.android.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.ceil
import kotlin.random.Random

class WidestMeasuredWidthTest {
    /** A fake font: per-character advances, a string's width is the ceiling of their sum. */
    private class FakeFont(
        private val advances: Map<Char, Float>,
        private val kerning: (String) -> Float = { 0f },
    ) {
        val measured = mutableListOf<String>()

        fun advance(text: String): Float = text.sumOf { advances.getValue(it).toDouble() }.toFloat()

        fun width(text: String): Int {
            measured += text
            return ceil(advance(text) + kerning(text)).toInt()
        }

        fun widest(values: Collection<String>) = widestMeasuredWidth(values, ::advance, ::width)
    }

    // Proportional digits: "1" is narrow, "8" is wide.
    private val proportional =
        mapOf(
            '0' to 9.1f,
            '1' to 4.3f,
            '2' to 8.7f,
            '3' to 8.8f,
            '4' to 9.0f,
            '5' to 8.6f,
            '6' to 9.0f,
            '7' to 8.2f,
            '8' to 9.3f,
            '9' to 9.0f,
            '#' to 9.9f,
            '-' to 5.1f,
            '—' to 14.2f,
        )

    private fun exhaustive(
        font: Map<Char, Float>,
        values: Collection<String>,
    ) = values.maxOf { v -> ceil(v.sumOf { font.getValue(it).toDouble() }).toInt() }

    @Test
    fun `a shorter value wins when its digits are wider`() {
        val font = FakeFont(proportional)

        assertEquals(38, font.widest(listOf("#1111", "#888")))
        assertEquals("#888", font.measured.first())
    }

    @Test
    fun `matches measuring every value across ranks, team numbers and points`() {
        val random = Random(254)
        val columns =
            listOf(
                (1..1946).map { "#$it" },
                List(1946) { "${random.nextInt(1, 11_999)}" },
                List(1946) { "${random.nextInt(0, 200)}" } + "—",
                List(
                    75,
                ) { "${random.nextInt(0, 13)}-${random.nextInt(0, 13)}-${random.nextInt(0, 3)}" },
            )
        for (values in columns) {
            val font = FakeFont(proportional)

            assertEquals(exhaustive(proportional, values), font.widest(values))
            assertTrue(font.measured.size <= 20, "measured ${font.measured.size}")
        }
    }

    @Test
    fun `tabular digits measure one value per tie`() {
        val tabular = proportional.mapValues { (c, w) -> if (c.isDigit()) 9.17f else w }
        val font = FakeFont(tabular)
        val teamNumbers = (1..11_999).map { "$it" }

        assertEquals(46, font.widest(teamNumbers))
        assertEquals(1, font.measured.size)
    }

    @Test
    fun `negative kerning never makes the result narrower than measuring every value`() {
        val font = FakeFont(proportional) { text -> if ("11" in text) -1.5f else 0f }
        val values = listOf("1111", "888", "#11", "47")

        val expected =
            values.maxOf {
                ceil(
                    font.advance(it) +
                        if ("11" in
                            it
                        ) {
                            -1.5f
                        } else {
                            0f
                        },
                ).toInt()
            }
        assertEquals(expected, font.widest(values))
    }

    @Test
    fun `values are measured once each and an empty column is zero`() {
        val font = FakeFont(proportional)

        assertEquals(0, font.widest(emptyList()))
        font.widest(listOf("88", "88", "88"))
        assertEquals(listOf("88"), font.measured)
    }

    @Test
    fun `values with surrogate pairs are always measured`() {
        val font =
            FakeFont(proportional + ('\uD83C' to 0f) + ('\uDFC6' to 0f)) { text ->
                if (text.any(Char::isSurrogate)) 60f else 0f
            }

        assertEquals(60, font.widest(listOf("88888", "🏆")))
    }
}
