package com.offlineai.assistant

import com.offlineai.assistant.ui.AnswerBlock
import com.offlineai.assistant.ui.AnswerFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerFormatTest {
  @Test fun splitsHeadingsParagraphsAndLists() {
    val blocks = AnswerFormat.parse("## Plan\nFirst line\n* one\n* two\n\nLast")
    assertEquals(
      listOf(
        AnswerBlock.Heading(2, "Plan"),
        AnswerBlock.Text(listOf("First line", "* one", "* two")),
        AnswerBlock.Text(listOf("Last")),
      ),
      blocks,
    )
  }

  @Test fun readsCodeBlocksEvenWhileStillBeingWritten() {
    assertEquals(
      listOf(AnswerBlock.Text(listOf("Try:")), AnswerBlock.Code("val x = 1\nprint(x)", "Kotlin")),
      AnswerFormat.parse("Try:\n```kotlin\nval x = 1\nprint(x)\n```"),
    )
    assertEquals(
      listOf(AnswerBlock.Code("half")),
      AnswerFormat.parse("```\nhalf"),
    )
  }

  @Test fun readsTables() {
    val blocks = AnswerFormat.parse("| Phone | RAM |\n|---|:---:|\n| S24 | 12 GB |\n| A55 | 8 GB |\nDone")
    assertEquals(
      listOf(
        AnswerBlock.Table(
          listOf("Phone", "RAM"),
          listOf(listOf("S24", "12 GB"), listOf("A55", "8 GB")),
        ),
        AnswerBlock.Text(listOf("Done")),
      ),
      blocks,
    )
  }

  @Test fun hashtagsAndDashesStayText() {
    assertEquals(listOf(AnswerBlock.Text(listOf("#offline is great"))), AnswerFormat.parse("#offline is great"))
    assertEquals(
      listOf(AnswerBlock.Text(listOf("Above")), AnswerBlock.Rule, AnswerBlock.Text(listOf("Below"))),
      AnswerFormat.parse("Above\n\n---\n\nBelow"),
    )
  }

  @Test fun reviewCases() {
    // A heading ending in # keeps it.
    assertEquals(listOf(AnswerBlock.Heading(2, "Learning C#")), AnswerFormat.parse("## Learning C#"))
    assertEquals(listOf(AnswerBlock.Heading(1, "Title")), AnswerFormat.parse("# Title ##"))
    // A line with a | above a --- divider is not a table.
    assertEquals(
      listOf(AnswerBlock.Text(listOf("Use either A | B")), AnswerBlock.Rule, AnswerBlock.Text(listOf("Next"))),
      AnswerFormat.parse("Use either A | B\n---\nNext"),
    )
    // Text after a table is not pulled into it.
    assertEquals(
      listOf(
        AnswerBlock.Table(listOf("a", "b"), listOf(listOf("1", "2"))),
        AnswerBlock.Text(listOf("Note: use x || y")),
      ),
      AnswerFormat.parse("| a | b |\n|---|---|\n| 1 | 2 |\nNote: use x || y"),
    )
    // An italic mark that is never closed stays a plain star.
    assertEquals("*a*b and more", AnswerFormat.inline("*a*b and more").text)
    assertEquals("Note: text", AnswerFormat.inline("*Note:* text").text)
  }

  @Test fun bulletsBecomeRound() {
    assertEquals("• item", AnswerFormat.bulletLine("* item"))
    assertEquals("  • nested", AnswerFormat.bulletLine("  - nested"))
    assertEquals("1. first", AnswerFormat.bulletLine("1. first"))
  }

  @Test fun plainTextDropsMarksButKeepsMaths() {
    assertEquals("Total: 12 and 3 * 4 = 12", AnswerFormat.plain("**Total:** 12 and 3 * 4 = 12"))
    assertEquals("Use snake_case_names in code", AnswerFormat.plain("Use `snake_case_names` in *code*"))
    assertEquals("Phone | RAM\nS24 | 12 GB", AnswerFormat.plain("| Phone | RAM |\n|---|---|\n| S24 | 12 GB |"))
    assertEquals("Plan\n\n• a", AnswerFormat.plain("# Plan\n- a"))
  }

  @Test fun codeBlocksKeepTheirLanguage() {
    assertEquals(
      listOf(AnswerBlock.Code("print(1)", "Python")),
      AnswerFormat.parse("```py\nprint(1)\n```"),
    )
    assertEquals("Kotlin", AnswerFormat.codeLanguage("kotlin"))
    assertEquals("Elixir", AnswerFormat.codeLanguage("elixir"))
    assertEquals("", AnswerFormat.codeLanguage(""))
    assertEquals("", AnswerFormat.codeLanguage("<tag>"))
  }

  @Test fun readAloudNamesCodeAndReadsTablesRowByRow() {
    assertEquals(
      "Steps\n\nOpen the app\nTap Save\n\n(A piece of Python code, not read aloud.)\n\n" +
        "Phone: S24, RAM: 12 GB.\nPhone: S23, RAM: 8 GB.",
      AnswerFormat.spoken(
        "## Steps\n- Open the **app**\n- Tap Save\n\n```py\nprint(1)\n```\n\n---\n\n" +
          "| Phone | RAM |\n|---|---|\n| S24 | 12 GB |\n| S23 | 8 GB |"
      ),
    )
    assertEquals("(A piece of code, not read aloud.)", AnswerFormat.spoken("```\nx = 1\n```"))
  }
}
