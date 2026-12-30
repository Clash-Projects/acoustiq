package com.clashprojects.acoustiq.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persists saved network share configs and Android Keystore AES-GCM encrypted passwords
 * in a dedicated SharedPreferences file excluded from Android Backup and device transfer.
 */
class NetworkShareStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _shares = MutableStateFlow(readShares())
    val shares: StateFlow<List<NetworkShareConfig>> = _shares.asStateFlow()

    @Synchronized
    fun saveShare(
        existingId: String?,
        name: String,
        type: NetworkShareType,
        endpoint: String,
        basePath: String,
        username: String,
        password: String?,
        keepExistingPassword: Boolean,
        shareName: String = "",
    ): NetworkShareConfig {
        val id = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val encryptedSecret = when {
            !password.isNullOrEmpty() -> encrypt(password)
            keepExistingPassword -> prefs.getString(secretKey(id), null)
            else -> null
        }
        val config = NetworkShareConfig(
            id = id,
            name = name.trim().ifBlank { endpoint.trim() },
            type = type,
            endpoint = endpoint.trim().trimEnd('/'),
            basePath = NetworkSharePaths.normalizeDisplayPath(basePath),
            username = username.trim(),
            shareName = shareName.trim(),
            hasPassword = !encryptedSecret.isNullOrBlank(),
        )

        val updated = readShares().toMutableList().apply {
            val idx = indexOfFirst { it.id == id }
            if (idx >= 0) set(idx, config) else add(config)
        }
        val editor = prefs.edit().putString(KEY_SHARES, encodeShares(updated))
        if (encryptedSecret != null) {
            editor.putString(secretKey(id), encryptedSecret)
        } else {
            editor.remove(secretKey(id))
        }
        editor.apply()
        _shares.value = updated
        return config
    }

    @Synchronized
    fun removeShare(id: String) {
        val updated = readShares().filterNot { it.id == id }
        prefs.edit()
            .putString(KEY_SHARES, encodeShares(updated))
            .remove(secretKey(id))
            .apply()
        _shares.value = updated
    }

    fun getPassword(id: String): String {
        val stored = prefs.getString(secretKey(id), null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    private fun readShares(): List<NetworkShareConfig> {
        val raw = prefs.getString(KEY_SHARES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val type = runCatching {
                        NetworkShareType.valueOf(obj.optString("type", NetworkShareType.WEBDAV.name))
                    }.getOrDefault(NetworkShareType.WEBDAV)
                    add(
                        NetworkShareConfig(
                            id = id,
                            name = obj.optString("name"),
                            type = type,
                            endpoint = obj.optString("endpoint"),
                            basePath = obj.optString("basePath"),
                            username = obj.optString("username"),
                            shareName = obj.optString("shareName"),
                            hasPassword = !prefs.getString(secretKey(id), null).isNullOrBlank(),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeShares(list: List<NetworkShareConfig>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("type", item.type.name)
                    put("endpoint", item.endpoint)
                    put("basePath", item.basePath)
                    put("username", item.username)
                    put("shareName", item.shareName)
                },
            )
        }
        return arr.toString()
    }

    private fun secretKey(id: String): String = "secret_$id"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decrypt(payload: String): String {
        val split = payload.indexOf(':')
        require(split > 0) { "Invalid encrypted secret" }
        val iv = Base64.decode(payload.substring(0, split), Base64.NO_WRAP)
        val ct = Base64.decode(payload.substring(split + 1), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    companion object {
        const val PREFS_NAME = "acoustiq_network_shares_prefs"
        private const val KEY_SHARES = "shares_json"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "acoustiq_network_share_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
