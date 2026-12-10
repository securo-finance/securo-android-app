package com.usesecuro.core.ui.calculator

import com.usesecuro.core.common.money.MAX_AMOUNT_WHOLE_DIGITS
import com.usesecuro.core.model.Money
import androidx.compose.runtime.Immutable
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * What the calculator shows, e.g. `"200+10%×3"`, with the rules of a phone calculator. Exact decimals
 * throughout; `×` and `÷` go before `+` and `−`. A percent after `+` or `−` is a share of what comes
 * before it (`200+10%` is 220); elsewhere it divides by 100 (`50×10%` is 5).
 */
@Immutable
data class CalculatorInput(val text: String = "") {

    fun digit(digit: Char): CalculatorInput {
        require(digit in '0'..'9')
        val number = currentNumber()
        return when {
            text.endsWith(PERCENT) -> this
            number.count { it.isDigit() } >= MAX_DIGITS -> this
            number == "0" -> copy(text = text.dropLast(1) + digit)
            else -> copy(text = text + digit)
        }
    }

    fun dot(): CalculatorInput = when {
        text.endsWith(PERCENT) || DOT in currentNumber() -> this
        currentNumber().isEmpty() -> copy(text = text + "0" + DOT)
        else -> copy(text = text + DOT)
    }

    /** One of `+ − × ÷`. Replaces an operator just typed; only `−` can start the input. */
    fun operator(operator: Char): CalculatorInput {
        require(operator in OPERATORS)
        val base = text.removeSuffix(DOT.toString())
        return when {
            base.isEmpty() -> if (operator == MINUS) copy(text = MINUS.toString()) else this
            base == MINUS.toString() -> this
            base.last() in OPERATORS -> copy(text = base.dropLast(1) + operator)
            else -> copy(text = base + operator)
        }
    }

    fun percent(): CalculatorInput {
        val base = text.removeSuffix(DOT.toString())
        return if (base.isEmpty() || base.last() in OPERATORS || base.endsWith(PERCENT)) this else copy(text = base + PERCENT)
    }

    fun backspace(): CalculatorInput = copy(text = text.dropLast(1))

    fun clear(): CalculatorInput = CalculatorInput()

    /** Whether there is an operation to show a result for (not just a number). */
    val hasOperation: Boolean get() = text.drop(1).any { it in OPERATORS } || PERCENT in text

    /**
     * The value so far (a trailing operator is ignored), or `null` when empty or dividing by zero.
     * Rounded to cents, like Securo stores amounts.
     */
    val result: BigDecimal? get() = (evaluate() as? Evaluation.Value)?.value?.setScale(Money.SCALE, RoundingMode.HALF_EVEN)

    val dividesByZero: Boolean get() = evaluate() == Evaluation.DivisionByZero

    /**
     * The result has more digits before the point than an amount can hold
     * ([MAX_AMOUNT_WHOLE_DIGITS]): the form would refuse it, so it isn't handed over.
     */
    val tooLarge: Boolean
        get() = result?.let { it.abs().setScale(0, RoundingMode.DOWN).toPlainString().length > MAX_AMOUNT_WHOLE_DIGITS } == true

    /** What OK hands to the field: nothing while the result is an error. */
    val usableResult: BigDecimal? get() = result.takeUnless { dividesByZero || tooLarge }

    private fun currentNumber(): String = text.takeLastWhile { it.isDigit() || it == DOT }

    private class Term(val operator: Char, val value: BigDecimal, val percent: Boolean)

    private fun tokens(): List<Term> {
        var body = text.trimEnd { it in OPERATORS || it == DOT }
        var sign = BigDecimal.ONE
        if (body.startsWith(MINUS)) {
            sign = BigDecimal.ONE.negate()
            body = body.drop(1)
        }
        if (body.isEmpty()) return emptyList()
        val terms = ArrayList<Term>()
        var operator = PLUS
        var number = StringBuilder()
        fun flush(percent: Boolean) {
            if (number.isEmpty()) return
            val value = number.toString().trimEnd(DOT).toBigDecimal().let { if (terms.isEmpty()) it * sign else it }
            terms += Term(operator, value, percent)
            number = StringBuilder()
        }
        for (char in body) {
            when (char) {
                PERCENT -> flush(percent = true)
                in OPERATORS -> {
                    flush(percent = false)
                    operator = char
                }
                else -> number.append(char)
            }
        }
        flush(percent = false)
        return terms
    }

    private sealed interface Evaluation {
        data object Empty : Evaluation
        data object DivisionByZero : Evaluation
        class Value(val value: BigDecimal) : Evaluation
    }

    private fun evaluate(): Evaluation {
        val terms = tokens()
        if (terms.isEmpty()) return Evaluation.Empty
        var sum = BigDecimal.ZERO
        var term = terms.first().let { if (it.percent) it.value.divide(HUNDRED, MATH) else it.value }
        for (next in terms.drop(1)) {
            when (next.operator) {
                TIMES, DIVIDE -> {
                    val value = if (next.percent) next.value.divide(HUNDRED, MATH) else next.value
                    term = if (next.operator == TIMES) {
                        term.multiply(value, MATH)
                    } else {
                        if (value.signum() == 0) return Evaluation.DivisionByZero
                        term.divide(value, MATH)
                    }
                }
                else -> {
                    sum += term
                    val value = if (next.percent) sum.multiply(next.value, MATH).divide(HUNDRED, MATH) else next.value
                    term = if (next.operator == PLUS) value else value.negate()
                }
            }
        }
        return Evaluation.Value(sum + term)
    }

    companion object {
        const val PLUS = '+'
        const val MINUS = '−'
        const val TIMES = '×'
        const val DIVIDE = '÷'
        const val PERCENT = '%'
        const val DOT = '.'
        private const val OPERATORS = "+−×÷"
        /** An amount's whole digits and its 2 decimals. */
        private const val MAX_DIGITS = MAX_AMOUNT_WHOLE_DIGITS + Money.SCALE
        private val HUNDRED = BigDecimal(100)
        private val MATH = MathContext.DECIMAL64

        /** Starts from a field's amount, e.g. `230.00` becomes `"230"`. */
        fun from(amount: BigDecimal?): CalculatorInput =
            CalculatorInput(amount?.stripTrailingZeros()?.toPlainString()?.replace("-", MINUS.toString()).orEmpty())
    }
}

/** The result as a form field expects it: `230`, `230.5`, `-12.25`. */
fun BigDecimal.toFieldText(): String = setScale(Money.SCALE, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
