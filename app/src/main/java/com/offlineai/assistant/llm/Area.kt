package com.offlineai.assistant.llm

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Room sizes, for flats, paint and flooring: "area of a room 4 m by 5 m" (20 m²), "volume of a box
 * 2 m by 1.5 m by 1 m" (3 m³, 3,000 litres) and "how many 60 x 60 cm tiles for a 4 m by 5 m room"
 * (56 tiles, 62 with 10% extra for cuts). Sizes are in metres unless cm, mm or feet are given.
 */
internal object Area {
  private const val NUM = "(\\d+(?:\\.\\d+)?)"
  private const val UNIT = "\\s*(mm|cm|m|metres?|meters?|ft|feet|foot)?"
  private const val BY = "\\s*(?:by|x|×|\\*)\\s*"
  private val TWO = Regex("$NUM$UNIT$BY$NUM$UNIT(?![\\d.]|\\s*(?:by|x|×|\\*)\\s*\\d)")
  private val THREE = Regex("$NUM$UNIT$BY$NUM$UNIT$BY$NUM$UNIT")
  private val ASKS_AREA = Regex("\\b(?:area|square met(?:re|er)s|sq ?m|m2|m²|square feet|sq ?ft|floor space)\\b")
  private val ASKS_VOLUME = Regex("\\b(?:volume|cubic|m3|m³|litres|liters|how much water)\\b")
  private val ASKS_TILES = Regex("\\btiles?\\b")
  private val MC = MathContext(20, RoundingMode.HALF_EVEN)
  private val FOOT = BigDecimal("0.3048")

  fun evaluate(text: String): String? {
    val t = text.trim().lowercase().replace(Regex("\\s+"), " ")
    if (t.length > 160) return null
    if (ASKS_TILES.containsMatchIn(t)) {
      val sizes = TWO.findAll(t).toList()
      if (sizes.size != 2) return null
      // The smaller of the two is the tile.
      val a = metres(sizes[0]) ?: return null
      val b = metres(sizes[1]) ?: return null
      val (room, tile) = if (a.first.multiply(a.second) >= b.first.multiply(b.second)) a to b else b to a
      val roomArea = room.first.multiply(room.second, MC)
      val tileArea = tile.first.multiply(tile.second, MC)
      if (tileArea.signum() <= 0) return null
      val exact = roomArea.divide(tileArea, MC)
      val count = exact.setScale(0, RoundingMode.CEILING).toInt()
      val spare = exact.multiply(BigDecimal("1.1"), MC).setScale(0, RoundingMode.CEILING).toInt()
      return "$count tiles (${show(roomArea)} m² ÷ ${show(tileArea, 4)} m² each), or about $spare with 10% extra for cuts"
    }
    if (ASKS_VOLUME.containsMatchIn(t)) {
      val m = THREE.find(t) ?: return null
      val d1 = metre(m.groupValues[1], m.groupValues[2]) ?: return null
      val d2 = metre(m.groupValues[3], m.groupValues[4]) ?: return null
      val d3 = metre(m.groupValues[5], m.groupValues[6]) ?: return null
      val v = d1.multiply(d2, MC).multiply(d3, MC)
      return "${show(v, 3)} m³ (${show(d1)} × ${show(d2)} × ${show(d3)} m), which holds ${litres(v)} litres"
    }
    if (ASKS_AREA.containsMatchIn(t)) {
      if (THREE.containsMatchIn(t)) return null
      val m = TWO.find(t) ?: return null
      val feet = listOf(m.groupValues[2], m.groupValues[4]).all { it.startsWith("f") }
      if (feet) {
        val sqft = BigDecimal(m.groupValues[1]).multiply(BigDecimal(m.groupValues[3]))
        val m2 = sqft.multiply(FOOT).multiply(FOOT)
        return "${show(sqft)} sq ft (${show(m2)} m²)"
      }
      val (w, l) = metres(m) ?: return null
      val a = w.multiply(l, MC)
      val sqft = a.divide(FOOT.multiply(FOOT), MC)
      return "${show(a)} m² (${show(w)} m × ${show(l)} m), about ${sqft.setScale(0, RoundingMode.HALF_UP)} sq ft"
    }
    return null
  }

  private fun metres(m: MatchResult): Pair<BigDecimal, BigDecimal>? {
    // "60 x 60 cm" gives the unit once, for both sizes.
    val u2 = m.groupValues[4]
    val u1 = m.groupValues[2].ifEmpty { u2 }
    return (metre(m.groupValues[1], u1) ?: return null) to (metre(m.groupValues[3], u2.ifEmpty { u1 }) ?: return null)
  }

  private fun metre(n: String, unit: String): BigDecimal? {
    val v = n.toBigDecimalOrNull() ?: return null
    return when {
      unit == "mm" -> v.divide(BigDecimal(1000))
      unit == "cm" -> v.divide(BigDecimal(100))
      unit.startsWith("f") -> v.multiply(FOOT)
      else -> v
    }
  }

  private fun litres(v: BigDecimal): String =
    String.format(java.util.Locale.ENGLISH, "%,d", v.multiply(BigDecimal(1000)).setScale(0, RoundingMode.HALF_UP).toBigInteger())

  private fun show(v: BigDecimal, places: Int = 2): String =
    v.setScale(places, RoundingMode.HALF_UP).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()
}
