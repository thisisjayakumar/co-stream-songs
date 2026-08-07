package com.syncplay.app.feature.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserTest {

    private val parser = LrcParser()

    @Test
    fun testLrcParserSampleContent() {
        val lrc = """
            [00:02.00] Line one
            [00:05.50] Line two
            [00:10.00] Line three
        """.trimIndent()

        val parsed = parser.parse(lrc)
        assertEquals(3, parsed.size)
        assertEquals(2000L, parsed[0].timestampMs)
        assertEquals("Line one", parsed[0].text)
        assertEquals(5500L, parsed[1].timestampMs)
        assertEquals(10000L, parsed[2].timestampMs)
    }

    @Test
    fun testActiveLineIndexCalculation() {
        val lrc = """
            [00:02.00] Line one
            [00:05.50] Line two
            [00:10.00] Line three
        """.trimIndent()

        val parsed = parser.parse(lrc)

        assertEquals(-1, parser.getCurrentLineIndex(parsed, 1000L))
        assertEquals(0, parser.getCurrentLineIndex(parsed, 3000L))
        assertEquals(1, parser.getCurrentLineIndex(parsed, 6000L))
        assertEquals(2, parser.getCurrentLineIndex(parsed, 12000L))
    }
}
