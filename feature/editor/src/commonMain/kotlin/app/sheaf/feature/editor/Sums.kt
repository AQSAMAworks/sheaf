// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** How a sum was written, so its result is written alike. Each is null when the sum didn't show one. */
internal data class NumberStyle(
    /** The zero of the digits used: `0`, `٠` or `۰`. */
    val zero: Char? = null,
    val decimal: Char? = null,
    val grouping: Char? = null,
) {
    fun orElse(other: NumberStyle) = NumberStyle(zero ?: other.zero, decimal ?: other.decimal, grouping ?: other.grouping)
}

/** A value named on a line of its own, such as `rent = 500`, or `tax = 15%`, which `+` and `-` take as a [percent]. */
internal data class NamedValue(val value: BigDecimal, val style: NumberStyle, val percent: Boolean = false)

/**
 * The names given values in [lines], a note's text from its top: a line that is a name, `=` and a number or a sum,
 * such as `rent = 500` or `food = 20*30=600`. A name can use the ones above it, and giving it again replaces it.
 */
internal fun namedValues(lines: List<String>): Map<String, NamedValue> {
    val names = LinkedHashMap<String, NamedValue>()
    for (line in lines) {
        if ('=' !in line) continue
        val parts = line.split('=')
        val name = nameKey(parts.first()) ?: continue
        val value = parts.drop(1).lastOrNull { it.isNotBlank() } ?: continue
        names[name] = Sum(value, names).whole() ?: continue
    }
    return names
}

/**
 * The result of the sum that ends [text], which ends with its `=`, written in the digits it was typed with; null when
 * there is no sum there, or it has no answer (a division by zero, a number too large to be useful). [names] are the
 * values it may use by name.
 *
 * The sum is the longest run before the `=` that reads as one, so words may come before it. Dates, phone numbers,
 * addresses and a number on its own are not sums.
 */
internal fun sumBefore(text: String, names: Map<String, NamedValue> = emptyMap()): String? {
    if (!text.endsWith('=')) return null
    val typed = text.dropLast(1).trimEnd()
    val plain = plain(typed)
    for (start in maxOf(0, typed.length - LongestSum) until typed.length) {
        if (plain[start].isWhitespace() || !mayStart(plain, start)) continue
        val sum = Sum(typed.substring(start), names)
        val result = sum.worked() ?: continue
        val before = plain.substring(0, start).trimEnd()
        val afterNumber = before.lastOrNull()?.isPlainDigit() == true && sum.isDashedDigits
        return if (sum.looksLikeADateOrPhone || afterNumber) null else format(result.value, result.style)
    }
    return null
}

/**
 * Whether a sum can start at [start]: at the start of the line, after a space, or after an opening mark, but not in
 * the middle of a word, a number or a web address, nor after an operator whose left side couldn't be read, where the
 * rest alone would give a wrong answer.
 */
private fun mayStart(text: String, start: Int): Boolean {
    if (start == 0) return true
    val previous = text[start - 1]
    if (!previous.isWhitespace()) {
        if (previous !in SumOpeners || text.getOrNull(start - 2)?.isPlainDigit() == true && previous != '=') return false
        val word = text.substring(0, start).takeLastWhile { !it.isWhitespace() }
        if (AddressMark.containsMatchIn(word)) return false
    }
    val before = text.substring(0, start).trimEnd().lastOrNull() ?: return true
    // A minus is the start of a sum only where nothing before it could be what it takes from.
    val minus = text[start] == '-'
    return before !in "+-*/%^" && !(minus && (before.isLetterOrDigit() || before == ')'))
}

/** [text] with every way of writing a digit, a separator or an operator made one, position by position. */
private fun plain(text: String): String = buildString(text.length) {
    for (c in text) {
        append(
            when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                '٫' -> '.'
                '٬' -> ','
                '٪' -> '%'
                '×' -> '*'
                '÷' -> '/'
                '−' -> '-'
                // Marks that only steer the text's direction, and the non-breaking spaces.
                '\u00A0', '\u202F', '\u200E', '\u200F', '\u061C', in '\u202A'..'\u202E', in '\u2066'..'\u2069' -> ' '
                else -> c
            },
        )
    }
}

/** How a name is looked up: its words, one space apart, in lower case; null when [text] can't be a name. */
private fun nameKey(text: String): String? =
    plain(text).trim().replace(Spaces, " ").lowercase().takeIf { it.length <= LongestName && NamePattern.matches(it) }

/** One run of text read as a sum: numbers and [names], `+ - * /`, brackets and per cents. */
private class Sum(private val typed: String, private val names: Map<String, NamedValue>) {
    private val text = plain(typed)
    private var at = 0
    private var operators = 0
    private var style = NumberStyle()
    private var namedStyle = NumberStyle()

    private class Term(val value: BigDecimal, /** A per cent on its own, which `+` and `-` take of what is before it. */ val percent: Boolean)

    /** The value when all of the text is a sum with at least one operator. */
    fun worked(): NamedValue? = read()?.takeIf { operators > 0 }

    /** The value when all of the text is a number or a sum, and not a date or a phone number. */
    fun whole(): NamedValue? = read()?.takeUnless { looksLikeADateOrPhone }

    val isDashedDigits: Boolean get() = text.all { it.isPlainDigit() || it == '-' }

    val looksLikeADateOrPhone: Boolean
        get() {
            val compact = text.trim()
            if (PhonePattern.matches(compact) || LeadingZero.containsMatchIn(compact)) return true
            val (first, mark, middle, last) = (DatePattern.matchEntire(compact) ?: return false).destructured
            val (years, rest) = listOf(first, middle, last).partition { it.length == 4 }
            // A year of two figures only makes a date with slashes: 30-10-10 is as likely a subtraction.
            val year = years.size == 1 || years.isEmpty() && mark == "/" && last.length == 2
            val dayAndMonth = if (years.isEmpty()) listOf(first, middle) else rest
            return year && dayAndMonth.all { it.toInt() in 1..31 } && dayAndMonth.any { it.toInt() <= 12 }
        }

    private fun read(): NamedValue? {
        val total = sum() ?: return null
        skipSpaces()
        return if (at == text.length) NamedValue(total.value, style.orElse(namedStyle), total.percent) else null
    }

    private fun sum(): Term? {
        val first = product() ?: return null
        var total = first.value
        var alone = true
        while (true) {
            val operator = operator("+-") ?: return Term(total, first.percent && alone)
            val next = product() ?: return null
            val amount = if (next.percent) total * next.value else next.value
            total = if (operator == '+') total + amount else total - amount
            alone = false
        }
    }

    private fun product(): Term? {
        val first = factor() ?: return null
        var total = first.value
        var alone = true
        while (true) {
            val operator = operator("*/") ?: return Term(total, first.percent && alone)
            val next = factor()?.value ?: return null
            total = when {
                operator == '*' -> total * next
                next.signum() == 0 -> return null
                else -> total.divide(next, Precision)
            }
            alone = false
        }
    }

    private fun factor(): Term? {
        skipSpaces()
        val negative = peek() == '-'
        if (negative) {
            at++
            if (peek()?.isWhitespace() == true) return null
        }
        val primary = primary() ?: return null
        var value = primary.value
        var percent = primary.percent
        skipSpaces()
        while (peek() == '%') {
            at++
            value = value.movePointLeft(2)
            percent = true
            skipSpaces()
        }
        return Term(if (negative) value.negate() else value, percent)
    }

    private fun primary(): Term? {
        val c = peek() ?: return null
        return when {
            c == '(' -> {
                at++
                val inside = sum()?.value ?: return null
                skipSpaces()
                if (peek() != ')') return null
                at++
                Term(inside, percent = false)
            }
            c.isLetter() -> name()
            else -> number()?.let { Term(it, percent = false) }
        }
    }

    private fun name(): Term? {
        val found = names.keys
            .filter { text.startsWith(it, at, ignoreCase = true) && text.getOrNull(at + it.length)?.let(::inName) != true }
            .maxByOrNull { it.length } ?: return null
        at += found.length
        val named = names.getValue(found)
        namedStyle = namedStyle.orElse(named.style)
        return Term(named.value, named.percent)
    }

    private fun number(): BigDecimal? {
        val match = NumberPattern.matchAt(text, at) ?: return null
        val end = match.range.last + 1
        // "1,23", "1.2.3" and "5a" are not numbers.
        if (text.getOrNull(end)?.let { it.isLetterOrDigit() || it == '.' || it == ',' } == true) return null
        for (i in at until end) {
            when (text[i]) {
                '.' -> style = style.orElse(NumberStyle(decimal = typed[i]))
                ',' -> style = style.orElse(NumberStyle(grouping = typed[i]))
                else -> style = style.orElse(NumberStyle(zero = typed[i] - (text[i] - '0')))
            }
        }
        at = end
        return BigDecimal(match.value.replace(",", ""))
    }

    private fun operator(any: String): Char? {
        skipSpaces()
        val c = peek()?.takeIf { it in any } ?: return null
        at++
        operators++
        return c
    }

    private fun peek(): Char? = text.getOrNull(at)

    private fun skipSpaces() {
        while (peek()?.isWhitespace() == true) at++
    }
}

/**
 * [value] as a person would write it, in [style]: whole when it ends within [MostDecimals] places, otherwise rounded to
 * six (or to six figures when it is under one). Null when it is too large or too small to say anything.
 */
private fun format(value: BigDecimal, style: NumberStyle): String? {
    if (value.abs() >= TooLarge) return null
    val tidy = value.trimmed()
    val shown = when {
        tidy.scale() <= MostDecimals -> tidy
        tidy.abs() >= BigDecimal.ONE -> tidy.setScale(6, RoundingMode.HALF_UP).trimmed()
        else -> tidy.round(MathContext(6, RoundingMode.HALF_UP)).trimmed()
    }
    if (shown.scale() > SmallestScale) return null
    val zero = style.zero ?: '0'
    val decimal = style.decimal ?: if (zero == '0') '.' else '٫'
    val (whole, fraction) = shown.abs().toPlainString().split('.').let { it[0] to it.getOrNull(1) }
    val grouped = if (style.grouping == null) whole else whole.reversed().chunked(3).joinToString(style.grouping.toString()).reversed()
    return buildString {
        if (shown.signum() < 0) append('-')
        for (c in grouped) append(if (c.isPlainDigit()) zero + (c - '0') else c)
        if (fraction != null) {
            append(decimal)
            for (c in fraction) append(zero + (c - '0'))
        }
    }
}

/** Without trailing zeros. Zero itself is handled apart: older Androids leave its scale as it was. */
private fun BigDecimal.trimmed(): BigDecimal = if (signum() == 0) BigDecimal.ZERO else stripTrailingZeros()

/** The digits [plain] leaves; the patterns below spell them out too, as `\d` means more than these on Android. */
private fun Char.isPlainDigit() = this in '0'..'9'

private fun inName(c: Char) = c.isLetterOrDigit() || c == '_' || c.category in Marks

private val Marks = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)
private val Precision = MathContext(40, RoundingMode.HALF_UP)
private val TooLarge = BigDecimal("1e15")
private const val MostDecimals = 10
private const val SmallestScale = 15
private const val LongestSum = 200
private const val LongestName = 40

/** What a sum may follow without a space. */
private const val SumOpeners = ":;,=([{\"'«“‘،؛؟"

private val Spaces = Regex("\\s+")
private val NamePattern = Regex("""\p{L}[\p{L}\p{M}\p{N}_'’ ]*""")
private val NumberPattern = Regex("""(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\.[0-9]+)?|\.[0-9]+""")
private val AddressMark = Regex("""://|www\.|[@?&#/\\]|\p{L}\.\p{L}""", RegexOption.IGNORE_CASE)
private val DatePattern = Regex("""([0-9]{1,2}|[0-9]{4})([-/])([0-9]{1,2})\2([0-9]{1,2}|[0-9]{4})""")
private val PhonePattern = Regex("""(?:[0-9]{1,4}-)*[0-9]{3}-[0-9]{4}""")
private val LeadingZero = Regex("""(?<![0-9.,])0[0-9]""")
