package com.offlineai.assistant.web

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps small secrets, such as a search service's key, on the phone. Each value is
 * encrypted with a key held by Android's keystore, which never leaves the phone's secure
 * hardware, so the saved file alone cannot be read. The app's files are not backed up.
 */
class SecretStore(context: Context) {
  private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

  fun get(name: String): String? {
    val saved = prefs.getString(name, null) ?: return null
    return runCatching { decrypt(saved) }.getOrNull()
  }

  /** Saves [value], or forgets the secret when it is null or blank. */
  fun put(name: String, value: String?) {
    if (value.isNullOrBlank()) {
      prefs.edit().remove(name).apply()
    } else {
      prefs.edit().putString(name, encrypt(value)).apply()
    }
  }

  private fun key(): SecretKey {
    val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
    generator.init(
      KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    )
    return generator.generateKey()
  }

  private fun encrypt(text: String): String {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key())
    val iv = cipher.iv
    val sealed = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    return Base64.encodeToString(byteArrayOf(iv.size.toByte()) + iv + sealed, Base64.NO_WRAP)
  }

  private fun decrypt(saved: String): String {
    val bytes = Base64.decode(saved, Base64.NO_WRAP)
    val ivLength = bytes[0].toInt()
    val iv = bytes.copyOfRange(1, 1 + ivLength)
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
    return String(cipher.doFinal(bytes, 1 + ivLength, bytes.size - 1 - ivLength), Charsets.UTF_8)
  }

  private companion object {
    const val KEYSTORE = "AndroidKeyStore"
    const val ALIAS = "offline_ai_secrets"
    const val TRANSFORMATION = "AES/GCM/NoPadding"
  }
}
