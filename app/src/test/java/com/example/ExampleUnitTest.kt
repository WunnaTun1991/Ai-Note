package com.example

import com.example.calc.LineDiffHelper
import com.example.calc.SmartCalculatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ExampleUnitTest {

    @Test
    fun `example 1 myanmar name with single day tag and addition`() {
        val input = "ဟိန်းဇာနည် 29D➡️1000+1000"
        val summary = SmartCalculatorEngine.evaluateNote(input)

        assertEquals(1, summary.validExpressionCount)
        assertEquals("2,000", summary.formattedGrandTotal)
        assertEquals(0, summary.grandTotal?.compareTo(BigDecimal("2000")))
    }

    @Test
    fun `example 2 multiple date based entries ignore all day labels`() {
        val input = "ဟိန်းဇာနည် 29D➡️1000+30D➡️1000+1D➡️2000"
        val summary = SmartCalculatorEngine.evaluateNote(input)

        assertEquals(1, summary.validExpressionCount)
        assertEquals("4,000", summary.formattedGrandTotal)
        assertEquals(0, summary.grandTotal?.compareTo(BigDecimal("4000")))
    }

    @Test
    fun `supports multiplication division parentheses decimals and operator precedence`() {
        val input = """
            Line1: (100 + 200) × 3 - 50
            Line2: 12.5 + 7.5 ÷ 2
        """.trimIndent()
        val summary = SmartCalculatorEngine.evaluateNote(input)

        assertEquals(2, summary.validExpressionCount)
        assertEquals("850", summary.lineResults[0].formattedResult)
        assertEquals("16.25", summary.lineResults[1].formattedResult)
        assertEquals("866.25", summary.formattedGrandTotal)
    }

    @Test
    fun `supports myanmar unicode numerals`() {
        val input = "စာရင်း 29D➡️၁၀၀၀+၂၅၀၀"
        val summary = SmartCalculatorEngine.evaluateNote(input)

        assertEquals(1, summary.validExpressionCount)
        assertEquals("3,500", summary.formattedGrandTotal)
    }

    @Test
    fun `ignores numbers embedded inside labels and calendar dates`() {
        val input = "User2 29/11/2026 Item5 30D➡️500+250"
        val summary = SmartCalculatorEngine.evaluateNote(input)

        assertEquals(1, summary.validExpressionCount)
        assertEquals("750", summary.formattedGrandTotal)
    }

    @Test
    fun `incomplete expression while typing is flagged incomplete without crashing`() {
        val summary = SmartCalculatorEngine.evaluateNote("ဟိန်းဇာနည် 29D➡️1000+")

        assertEquals(0, summary.validExpressionCount)
        assertNull(summary.grandTotal)
        assertEquals(1, summary.lineResults.size)
        assertTrue(summary.lineResults[0].isIncomplete)
    }

    @Test
    fun `division by zero produces error message cleanly`() {
        val summary = SmartCalculatorEngine.evaluateNote("Test 100/0")
        assertEquals(0, summary.validExpressionCount)
        assertNotNull(summary.lineResults[0].errorMessage)
        assertFalse(summary.lineResults[0].isIncomplete)
    }

    @Test
    fun `applyLineResultToContent preserves original text and updates trailing result`() {
        val original = "ဟိန်းဇာနည် 29D➡️1000+1000"
        val applied = SmartCalculatorEngine.applyLineResultToContent(original, 0, "2,000")
        assertEquals("ဟိန်းဇာနည် 29D➡️1000+1000 = 2,000", applied)

        val reEvaluated = SmartCalculatorEngine.evaluateNote(applied)
        assertEquals("2,000", reEvaluated.formattedGrandTotal)
    }

    @Test
    fun `line diff helper recovers deleted lines from previous version`() {
        val older = "ဟိန်းဇာနည် 29D➡️1000+1000\nမောင်မောင် 30D➡️500+500\nအခြား 100+200"
        val current = "ဟိန်းဇာနည် 29D➡️1000+1000\nအခြား 100+200"
        val deleted = LineDiffHelper.findDeletedLines(older, current)

        assertEquals(listOf("မောင်မောင် 30D➡️500+500"), deleted)
    }
}
