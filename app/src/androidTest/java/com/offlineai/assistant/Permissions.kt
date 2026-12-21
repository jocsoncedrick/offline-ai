package com.offlineai.assistant

import android.Manifest
import android.os.Build
import androidx.test.rule.GrantPermissionRule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule

/** Allows notifications; Android 12 has no such permission, so there it does nothing. */
fun allowNotifications(): TestRule =
  if (Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
  else RuleChain.emptyRuleChain()
