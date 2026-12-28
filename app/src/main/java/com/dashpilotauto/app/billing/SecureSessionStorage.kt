package com.dashpilotauto.app.billing

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Token stays in app-private preferences as AES-GCM ciphertext; key is device-local. */
object SecureSessionStorage {
    private const val ALIAS = "dp_session_aes_v1"
    private const val KEY = "sessionTokenEncrypted"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun aad(email: String) = email.trim().lowercase().toByteArray(Charsets.UTF_8)

    @Synchronized fun read(prefs: SharedPreferences, email: String): String {
        val stored = prefs.getString(KEY, null)
        if (stored != null) return runCatching {
            val parts = stored.split(".", limit = 2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
            cipher.updateAAD(aad(email))
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrDefault("")
        val legacy = prefs.getString("sessionToken", "").orEmpty()
        if (legacy.isNotBlank()) {
            // Keep session usable in memory if the device key is unavailable; never write plaintext again.
            runCatching { write(prefs, prefs.edit(), email, legacy) }
        }
        return legacy
    }

    @Synchronized fun write(prefs: SharedPreferences, editor: SharedPreferences.Editor, email: String, token: String) {
        if (token.isNotBlank() && prefs.getString(KEY, null) != null &&
            email.equals(prefs.getString("email", ""), true) && read(prefs, email) == token) {
            editor.remove("sessionToken").apply()
            return
        }
        val encoded = if (token.isBlank()) null else runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.updateAAD(aad(email))
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + "." +
                Base64.encodeToString(cipher.doFinal(token.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        }.getOrNull()
        editor.remove("sessionToken")
        if (encoded == null) editor.remove(KEY) else editor.putString(KEY, encoded)
        check(editor.commit()) { "No se pudo persistir la sesión" }
    }
}
