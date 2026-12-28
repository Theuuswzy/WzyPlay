package com.wzyplay.store.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM secret storage backed by a non-exportable Android Keystore key. */
internal class SecureSecretStore(context: Context) {
    private val securePrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val legacyPrefs = context.applicationContext.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)

    fun get(key: String, legacyKey: String): String {
        val encrypted = securePrefs.getString(key, null)
        if (!encrypted.isNullOrBlank()) return runCatching { decrypt(encrypted) }.getOrDefault("")
        val legacy = legacyPrefs.getString(legacyKey, null).orEmpty()
        if (legacy.isBlank()) return ""
        if (put(key, legacy)) legacyPrefs.edit().remove(legacyKey).apply()
        return legacy
    }

    fun put(key: String, value: String): Boolean {
        if (value.isBlank()) {
            securePrefs.edit().remove(key).apply()
            return true
        }
        return runCatching { securePrefs.edit().putString(key, encrypt(value)).commit() }.getOrDefault(false)
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > IV_BYTES) { "Invalid encrypted secret payload." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(TAG_BITS, payload.copyOfRange(0, IV_BYTES)),
        )
        return String(cipher.doFinal(payload.copyOfRange(IV_BYTES, payload.size)), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val PREFS_NAME = "wzyplay_secure_secrets"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "com.wzyplay.store.secret_key.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
