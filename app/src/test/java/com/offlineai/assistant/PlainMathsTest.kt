package com.offlineai.assistant

import com.offlineai.assistant.chat.PlainMaths
import org.junit.Assert.assertEquals
import org.junit.Test

class PlainMathsTest {
  private fun tidied(latex: String, plain: String) = assertEquals(plain, PlainMaths.tidy(latex))

  private fun untouched(text: String) = assertEquals(text, PlainMaths.tidy(text))

  @Test fun commandsBecomePlainSigns() {
    tidied("\$\\frac{3}{4} \\times 100 = 75\$", "3/4 × 100 = 75")
    tidied("The area is \$\\pi r^2\$.", "The area is π r².")
    tidied("\$\$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\$\$", "x = (-b ± √(b² - 4ac))/2a")
    tidied("\\( 5 \\text{ miles} \\approx 8.05 \\text{ km} \\)", "5 miles ≈ 8.05 km")
    tidied("\\[ 8500 \\times 0.15 \\times 12 = 15{,}300 \\]", "8500 × 0.15 × 12 = 15,300")
    tidied("It is \$30^\\circ\$ outside.", "It is 30° outside.")
    tidied("\$15\\%\$ of 200", "15% of 200")
    tidied("\$\\boxed{42}\$", "42")
    tidied("\$x \\leq 10^{-3}\$", "x ≤ 10⁻³")
  }

  @Test fun commandsWithoutDollarSignsToo() {
    tidied("So 45 \\times 8 = 360.", "So 45 × 8 = 360.")
    tidied("That is \\frac{1}{2} of it.", "That is 1/2 of it.")
    tidied("Total: \\text{AED } 500", "Total: AED 500")
  }

  @Test fun moneyIsNotMaths() {
    untouched("It costs \$5 today and \$10 tomorrow.")
    untouched("From \$1,200 to \$1,500 a month.")
    untouched("A \$20 bill = a \$20 note.")
    untouched("Pay \$5, get \$10.")
  }

  @Test fun codeAndPathsAreLeftAlone() {
    untouched("Type `\\frac{1}{2}` for a half.")
    untouched("```latex\n\\frac{1}{2} \\times 3\n```")
    untouched("Open C:\\Users\\Sam\\Documents.")
    untouched("Plain words, 3 x 4 = 12.")
  }

  @Test fun lineBreaksAndListsKeepTheirSpaces() {
    tidied("2 \\times 3 = 6  \nThen:\n    - 4 \\div 2 = 2", "2 × 3 = 6  \nThen:\n    - 4 ÷ 2 = 2")
  }

  @Test fun questionsAboutLatexKeepIt() {
    assertEquals(true, PlainMaths.wantsLatex("Write the quadratic formula in LaTeX"))
    assertEquals(false, PlainMaths.wantsLatex("What does this text say?"))
  }

  @Test fun halfWrittenMathsWaits() {
    untouched("The answer is \$\\frac{3")
    tidied("Half: \$\\frac{1}{2}\$, then \$\\frac{3", "Half: 1/2, then \$\\frac{3")
  }
}
