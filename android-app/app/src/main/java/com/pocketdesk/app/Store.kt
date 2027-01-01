package com.pocketdesk.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class TrustedPc(val host: String, val fingerprint: String, val deviceId: String, val token: String)

/** Remembers one PC. The token is encrypted with an Android Keystore key. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("pc", Context.MODE_PRIVATE)

    fun load(): TrustedPc? = runCatching {
        val data = Base64.decode(prefs.getString("token", null)!!, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        TrustedPc(
            prefs.getString("host", null)!!,
            prefs.getString("fingerprint", null)!!,
            prefs.getString("deviceId", null)!!,
            String(cipher.doFinal(data, 12, data.size - 12)),
        )
    }.getOrNull()

    fun save(pc: TrustedPc) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(pc.token.toByteArray())
        prefs.edit()
            .putString("host", pc.host)
            .putString("fingerprint", pc.fingerprint)
            .putString("deviceId", pc.deviceId)
            .putString("token", Base64.encodeToString(data, Base64.NO_WRAP))
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    // Addresses only, kept apart so that forgetting a PC does not erase them.
    private val history = context.getSharedPreferences("hosts", Context.MODE_PRIVATE)

    fun hosts(): List<String> = history.getString("list", "")!!.split('\n').filter { it.isNotEmpty() }

    fun remember(host: String) {
        val list = (listOf(host) + hosts().filter { it != host }).take(5)
        history.edit().putString("list", list.joinToString("\n")).apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("pocketdesk", null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder("pocketdesk", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
