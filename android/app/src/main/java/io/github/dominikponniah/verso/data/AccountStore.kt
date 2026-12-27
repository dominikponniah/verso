package io.github.dominikponniah.verso.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import uniffi.verso_bridge.Credential
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The signed-in account. No `data class`: its `toString` must never show the credential. */
class Account(val server: String, val credential: Credential)

/** The account at rest, encrypted with an AES-GCM key that stays in the Android Keystore. */
class AccountStore(context: Context) {
    private val preferences = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    fun load(): Account? {
        val stored = preferences.getString(ENTRY, null) ?: return null
        return runCatching {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_LENGTH))
            val json = JSONObject(String(cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH), Charsets.UTF_8))
            val secret = json.getString("secret")
            val credential = if (json.getBoolean("apiKey")) Credential.ApiKey(secret) else Credential.Session(secret)
            Account(json.getString("server"), credential)
        }.getOrNull() // A key lost with the device's lock data, or an entry not ours: sign in again.
    }

    fun save(account: Account) {
        val (apiKey, secret) = when (val credential = account.credential) {
            is Credential.ApiKey -> true to credential.key
            is Credential.Session -> false to credential.token
        }
        val json = JSONObject().put("server", account.server).put("apiKey", apiKey).put("secret", secret)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        preferences.edit().putString(ENTRY, Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "account"
        const val ENTRY = "account"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}
