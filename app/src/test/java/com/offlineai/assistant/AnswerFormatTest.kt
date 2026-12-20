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
      listOf(AnswerBlock.Text(listOf("Try:")), AnswerBlock.Code("val x = 1\nprint(x)")),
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
}
