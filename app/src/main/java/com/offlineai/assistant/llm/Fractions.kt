package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/**
 * Sums of fractions keep an exact answer: "1/3 + 1/4" is 7/12 (0.5833), not 0.583333333333333.
 * Only fractions joined by + − × ÷ are handled; anything else goes to the usual calculator.
 */
internal object Fractions {
  private const val FRAC = "-?\\d{1,6}/\\d{1,6}"
  private val SUM = Regex("^\\s*(?:what is |what's )?($FRAC)((?:\\s*[-+*×x÷]\\s*$FRAC)+)\\s*\\??\\s*$")
  private val TERM = Regex("\\s*([-+*×x÷])\\s*($FRAC)")

  private data class Q(val n: BigInteger, val d: BigInteger) {
    fun norm(): Q {
      if (d.signum() == 0) throw Calculator.CalcException("Cannot divide by zero")
      val g = n.gcd(d).let { if (it.signum() == 0) BigInteger.ONE else it }
      val s = if (d.signum() < 0) BigInteger.ONE.negate() else BigInteger.ONE
      return Q(n.divide(g).multiply(s), d.divide(g).multiply(s))
    }
    operator fun plus(o: Q) = Q(n * o.d + o.n * d, d * o.d).norm()
    operator fun minus(o: Q) = Q(n * o.d - o.n * d, d * o.d).norm()
    operator fun times(o: Q) = Q(n * o.n, d * o.d).norm()
    operator fun div(o: Q) = Q(n * o.d, d * o.n).norm()
  }

  fun evaluate(text: String): String? {
    val m = SUM.matchEntire(text.lowercase()) ?: return null
    val first = q(m.groupValues[1])
    // × and ÷ before + and −.
    val terms = mutableListOf(first)
    val ops = mutableListOf<Char>()
    for (t in TERM.findAll(m.groupValues[2])) {
      val op = t.groupValues[1][0]
      val v = q(t.groupValues[2])
      when (op) {
        '*', '×', 'x' -> terms[terms.lastIndex] = terms.last() * v
        '÷' -> terms[terms.lastIndex] = terms.last() / v
        else -> { ops += op; terms += v }
      }
    }
    var r = terms[0]
    ops.forEachIndexed { i, op -> r = if (op == '+') r + terms[i + 1] else r - terms[i + 1] }
    val decimal = BigDecimal(r.n).divide(BigDecimal(r.d), 4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    if (r.d == BigInteger.ONE) return r.n.toString()
    val whole = r.n.abs().divide(r.d)
    val mixed =
      if (whole.signum() > 0) " = ${if (r.n.signum() < 0) "-" else ""}$whole ${r.n.abs().mod(r.d)}/${r.d}" else ""
    return "${r.n}/${r.d}$mixed ($decimal)"
  }

  private fun q(s: String): Q {
    val (a, b) = s.split("/")
    return Q(BigInteger(a), BigInteger(b)).norm()
  }
}
