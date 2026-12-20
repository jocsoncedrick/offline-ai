package com.offlineai.assistant.ui

import com.offlineai.assistant.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

private const val ALLOWED = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

/** True if this phone has a fingerprint, face or screen lock that the app can use. */
fun canUseLock(context: Context): Boolean =
  BiometricManager.from(context).canAuthenticate(ALLOWED) == BiometricManager.BIOMETRIC_SUCCESS

/** Asks the phone to check the person's identity. Calls exactly one of the callbacks. */
fun authenticate(
  activity: FragmentActivity,
  title: String,
  onSuccess: () -> Unit,
  onFailure: () -> Unit,
) {
  val prompt =
    BiometricPrompt(
      activity,
      ContextCompat.getMainExecutor(activity),
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
          onSuccess()

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onFailure()
      },
    )
  val info =
    BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setAllowedAuthenticators(ALLOWED)
      .build()
  prompt.authenticate(info)
}

/** Shown instead of the chat while the app is locked. */
@Composable
fun LockScreen(activity: FragmentActivity, onUnlocked: () -> Unit) {
  val ask = { authenticate(activity, activity.getString(R.string.unlock_title), onUnlocked, onFailure = {}) }
  LaunchedEffect(Unit) { ask() }
  Scaffold { inner ->
    Column(
      modifier = Modifier.padding(inner).fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(stringResource(R.string.locked), style = MaterialTheme.typography.headlineSmall)
      Text(
        stringResource(R.string.locked_detail),
        textAlign = TextAlign.Center,
      )
      Button(onClick = { ask() }) { Text(stringResource(R.string.unlock)) }
    }
  }
}
