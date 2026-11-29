package com.example.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

data class LineCalculationResult(
    val lineIndex: Int,
    val rawLine: String,
    val extractedExpression: String,
    val result: BigDecimal?,
    val formattedResult: String?,
    val isIncomplete: Boolean = false,
    val errorMessage: String? = null
)

data class NoteCalculationSummary(
    val lineResults: List<LineCalculationResult>,
    val grandTotal: BigDecimal?,
    val formattedGrandTotal: String?,
    val validExpressionCount: Int
)

/**
 * Pure Kotlin safe arithmetic parser for Smart Myanmar Notes.
 * Supports +, -, *, ×, /, ÷, parentheses, decimals, Myanmar numerals (၀-၉),
 * and strips day/date labels such as `29D➡️`, `30D➡️`, `1D➡️`, `29/11/2026`.
 * Never uses eval() or dynamic code execution.
 */
object SmartCalculatorEngine {

    private val mathContext = MathContext(16, RoundingMode.HALF_UP)

    // Matches date/day labels like 29D➡️, 30D->, 1D→, 29D:, 15d
    private val dayLabelRegex = Regex(
        pattern = """(?<!\d)\d+\s*[Dd](?:\uFE0F|\u27A1\uFE0F?|->|→|⇒|:)?\s*"""
    )

    // Matches 3-part calendar dates like 29/11/2026, 2026-11-29, 29.11.2026 so they aren't evaluated as division/subtraction
    private val calendarDateRegex = Regex(
        pattern = """(?<!\d)\d{1,4}[/-]\d{1,2}[/-]\d{2,4}(?:\s*(?:\u27A1\uFE0F?|->|→|:))?\s*"""
    )

    // Matches trailing already-applied "= 2000" or "= 2,000" suffix on a line
    private val trailingEqualsRegex = Regex("""=\s*[-+]?[\d,]+(?:\.\d+)?\s*$""")

    fun evaluateNote(content: String): NoteCalculationSummary {
        if (content.isBlank()) {
            return NoteCalculationSummary(emptyList(), null, null, 0)
        }
        val lines = content.lines()
        val results = mutableListOf<LineCalculationResult>()
        var runningTotal = BigDecimal.ZERO
        var validCount = 0

        lines.forEachIndexed { index, rawLine ->
            val lineResult = evaluateLine(index, rawLine)
            if (lineResult != null) {
                results.add(lineResult)
                if (lineResult.result != null) {
                    runningTotal = runningTotal.add(lineResult.result)
                    validCount++
                }
            }
        }

        val grandTotal = if (validCount > 0) runningTotal else null
        return NoteCalculationSummary(
            lineResults = results,
            grandTotal = grandTotal,
            formattedGrandTotal = grandTotal?.let { formatNumber(it) },
            validExpressionCount = validCount
        )
    }

    fun evaluateLine(lineIndex: Int, rawLine: String): LineCalculationResult? {
        if (rawLine.isBlank()) return null

        // Strip trailing "= <number>" so re-evaluating an already-applied line yields the LHS expression cleanly
        val lineWithoutAppliedResult = rawLine.replace(trailingEqualsRegex, "").trimEnd()

        // Normalize Myanmar digits to ASCII digits for calculation while preserving text
        val normalizedDigits = normalizeMyanmarDigits(lineWithoutAppliedResult)

        // Normalize math operators
        val normalizedOps = normalizedDigits
            .replace('×', '*')
            .replace('✕', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace('（', '(')
            .replace('）', ')')

        // Strip 3-part calendar dates first, then day labels (29D➡️, 30D➡️, 1D➡️)
        val withoutDates = normalizedOps
            .replace(calendarDateRegex, " ")
            .replace(dayLabelRegex, "")

        val extracted = extractMathExpression(withoutDates) ?: return null

        // Check if incomplete while typing (e.g., ends with operator or unclosed parenthesis)
        if (isIncompleteExpression(extracted)) {
            return LineCalculationResult(
                lineIndex = lineIndex,
                rawLine = rawLine,
                extractedExpression = extracted,
                result = null,
                formattedResult = null,
                isIncomplete = true
            )
        }

        return try {
            val value = RecursiveDescentParser(extracted).parse()
            LineCalculationResult(
                lineIndex = lineIndex,
                rawLine = rawLine,
                extractedExpression = extracted,
                result = value,
                formattedResult = formatNumber(value),
                isIncomplete = false
            )
        } catch (e: ArithmeticException) {
            LineCalculationResult(
                lineIndex = lineIndex,
                rawLine = rawLine,
                extractedExpression = extracted,
                result = null,
                formattedResult = null,
                isIncomplete = false,
                errorMessage = e.message ?: "Math error"
            )
        } catch (_: IllegalArgumentException) {
            LineCalculationResult(
                lineIndex = lineIndex,
                rawLine = rawLine,
                extractedExpression = extracted,
                result = null,
                formattedResult = null,
                isIncomplete = true
            )
        }
    }

    /**
     * Extracts the arithmetic expression from a line containing Burmese/English words and numbers.
     * Rules:
     * - Digits glued to letters (e.g. "User2", "A1") are treated as words, NOT operands.
     * - Two adjacent numbers separated only by spaces without an operator break the span
     *   (so "Name 2 1000+1000" yields "1000+1000", ignoring "2").
     * - Must contain at least one arithmetic operator (+, -, *, /) to avoid treating plain numbers
     *   in prose as calculations, UNLESS the line had a stripped day label (handled cleanly by caller if needed)
     *   — wait: if someone writes "29D➡️1000+1000", it has "+". What if "29D➡️1000"? We only evaluate expressions with operators or multiple terms.
     */
    private fun extractMathExpression(cleaned: String): String? {
        // Tokenize into math segments separated by non-math words
        val tokens = tokenizeCleanedLine(cleaned)
        if (tokens.isEmpty()) return null

        // Find the rightmost (or primary) valid math span containing at least one operator
        var bestSpan: List<ExprToken>? = null
        var currentSpan = mutableListOf<ExprToken>()

        fun commitSpanIfValid() {
            val hasOperator = currentSpan.any { it is ExprToken.Op }
            val hasNumber = currentSpan.any { it is ExprToken.Num }
            if (hasOperator && hasNumber) {
                bestSpan = currentSpan.toList()
            }
            currentSpan = mutableListOf()
        }

        for (token in tokens) {
            when (token) {
                is ExprToken.Word -> commitSpanIfValid()
                is ExprToken.Num -> {
                    val prev = currentSpan.lastOrNull()
                    if (prev is ExprToken.Num || prev is ExprToken.CloseParen) {
                        // Two numbers without operator in between -> previous span ends, start fresh at this number
                        commitSpanIfValid()
                    }
                    currentSpan.add(token)
                }
                is ExprToken.Op -> currentSpan.add(token)
                is ExprToken.OpenParen -> {
                    val prev = currentSpan.lastOrNull()
                    if (prev is ExprToken.Num || prev is ExprToken.CloseParen) {
                        commitSpanIfValid()
                    }
                    currentSpan.add(token)
                }
                is ExprToken.CloseParen -> currentSpan.add(token)
            }
        }
        commitSpanIfValid()

        val chosen = bestSpan ?: return null
        // Trim leading non-unary operators (e.g., if a stray '+' appeared before anything)
        val trimmed = chosen.dropWhile { it is ExprToken.Op && it.ch != '-' }
        if (trimmed.none { it is ExprToken.Op } || trimmed.none { it is ExprToken.Num }) return null
        return trimmed.joinToString("") { it.raw }
    }

    private sealed interface ExprToken {
        val raw: String
        data class Num(override val raw: String) : ExprToken
        data class Op(val ch: Char) : ExprToken { override val raw: String = ch.toString() }
        data object OpenParen : ExprToken { override val raw: String = "(" }
        data object CloseParen : ExprToken { override val raw: String = ")" }
        data object Word : ExprToken { override val raw: String = "" }
    }

    private fun tokenizeCleanedLine(input: String): List<ExprToken> {
        val result = mutableListOf<ExprToken>()
        var i = 0
        val n = input.length

        while (i < n) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c == '+' || c == '-' || c == '*' || c == '/' -> {
                    result.add(ExprToken.Op(c))
                    i++
                }
                c == '(' -> {
                    result.add(ExprToken.OpenParen)
                    i++
                }
                c == ')' -> {
                    result.add(ExprToken.CloseParen)
                    i++
                }
                c.isDigit() || (c == '.' && i + 1 < n && input[i + 1].isDigit()) -> {
                    // Check if preceded immediately by a letter (e.g., Item2)
                    val precededByLetter = i > 0 && input[i - 1].isLetter()
                    val start = i
                    var dotCount = 0
                    while (i < n && (input[i].isDigit() || input[i] == ',' || (input[i] == '.' && dotCount == 0))) {
                        if (input[i] == '.') dotCount++
                        i++
                    }
                    val followedByLetter = i < n && input[i].isLetter()
                    if (precededByLetter || followedByLetter) {
                        // Part of an identifier like A1 or 1st
                        while (i < n && !input[i].isWhitespace() && input[i] !in "+-*/()") {
                            i++
                        }
                        result.add(ExprToken.Word)
                    } else {
                        val numStr = input.substring(start, i).replace(",", "")
                        if (numStr.isNotBlank() && numStr != ".") {
                            result.add(ExprToken.Num(numStr))
                        }
                    }
                }
                else -> {
                    while (i < n && !input[i].isWhitespace() && input[i] !in "+-*/()" && !input[i].isDigit()) {
                        i++
                    }
                    result.add(ExprToken.Word)
                }
            }
        }
        return result
    }

    private fun isIncompleteExpression(expr: String): Boolean {
        if (expr.isBlank()) return true
        val trimmed = expr.trim()
        val last = trimmed.last()
        if (last in "+-*/(") return true

        var balance = 0
        for (ch in trimmed) {
            if (ch == '(') balance++
            else if (ch == ')') balance--
            if (balance < 0) return true
        }
        if (balance != 0) return true

        // Consecutive binary operators like "5++" or "5*/2"
        for (i in 0 until trimmed.length - 1) {
            val a = trimmed[i]
            val b = trimmed[i + 1]
            if (a in "+*/" && b in "+*/") return true
            if (a == '-' && b in "+*/") return true
        }
        return false
    }

    fun normalizeMyanmarDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u1040'..'\u1049' -> sb.append(('0'.code + (ch.code - 0x1040)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatNumber(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = if (stripped.scale() <= 0) {
            DecimalFormat("#,##0", symbols)
        } else {
            DecimalFormat("#,##0.########", symbols)
        }
        return df.format(stripped)
    }

    fun applyLineResultToContent(content: String, lineIndex: Int, formattedResult: String): String {
        val lines = content.lines().toMutableList()
        if (lineIndex !in lines.indices) return content
        val cleanLine = lines[lineIndex].replace(trailingEqualsRegex, "").trimEnd()
        lines[lineIndex] = "$cleanLine = $formattedResult"
        return lines.joinToString("\n")
    }

    private class RecursiveDescentParser(private val expr: String) {
        private var pos = 0

        fun parse(): BigDecimal {
            val value = parseExpression()
            skipWhitespace()
            if (pos < expr.length) {
                throw IllegalArgumentException("Unexpected character: ${expr[pos]}")
            }
            return value
        }

        private fun parseExpression(): BigDecimal {
            var left = parseTerm()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '+' -> {
                        pos++
                        left = left.add(parseTerm(), mathContext)
                    }
                    '-' -> {
                        pos++
                        left = left.subtract(parseTerm(), mathContext)
                    }
                    else -> return left
                }
            }
        }

        private fun parseTerm(): BigDecimal {
            var left = parseFactor()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '*' -> {
                        pos++
                        left = left.multiply(parseFactor(), mathContext)
                    }
                    '/' -> {
                        pos++
                        val right = parseFactor()
                        if (right.compareTo(BigDecimal.ZERO) == 0) {
                            throw ArithmeticException("Cannot divide by zero")
                        }
                        left = left.divide(right, 8, RoundingMode.HALF_UP)
                    }
                    else -> return left
                }
            }
        }

        private fun parseFactor(): BigDecimal {
            skipWhitespace()
            return when (peek()) {
                '+' -> {
                    pos++
                    parseFactor()
                }
                '-' -> {
                    pos++
                    parseFactor().negate()
                }
                '(' -> {
                    pos++
                    val inside = parseExpression()
                    skipWhitespace()
                    if (peek() != ')') throw IllegalArgumentException("Missing ')'")
                    pos++
                    inside
                }
                else -> parseNumber()
            }
        }

        private fun parseNumber(): BigDecimal {
            skipWhitespace()
            val start = pos
            var hasDot = false
            while (pos < expr.length && (expr[pos].isDigit() || (expr[pos] == '.' && !hasDot))) {
                if (expr[pos] == '.') hasDot = true
                pos++
            }
            if (start == pos) throw IllegalArgumentException("Expected number at $pos")
            return BigDecimal(expr.substring(start, pos))
        }

        private fun peek(): Char? = if (pos < expr.length) expr[pos] else null

        private fun skipWhitespace() {
            while (pos < expr.length && expr[pos].isWhitespace()) pos++
        }
    }
}

object LineDiffHelper {
    /**
     * Returns lines present in [olderContent] that are no longer present in [currentContent],
     * enabling single-line / entry-level recovery from version history.
     */
    fun findDeletedLines(olderContent: String, currentContent: String): List<String> {
        val currentSet = currentContent.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return olderContent.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in currentSet }
            .distinct()
    }
}
