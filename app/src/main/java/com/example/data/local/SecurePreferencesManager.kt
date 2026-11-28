package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.nimatiqDataStore: DataStore<Preferences> by preferencesDataStore(name = "nimatiq_secure_prefs")

enum class ExecutionMode {
    LOCAL_ANDROID_SHELL,
    REMOTE_LINUX_RUNNER,
    TERMUX
}

data class EnvironmentSettings(
    val darkMode: Boolean = true,
    val executionMode: ExecutionMode = ExecutionMode.LOCAL_ANDROID_SHELL,
    val runnerBaseUrl: String = "",
    val termuxSharedTreeUri: String = "",
    val termuxSharedRootPath: String = "",
    val hasRunnerToken: Boolean = false,
    val hasGithubToken: Boolean = false,
    val sandboxPathJail: Boolean = true,
    val confirmDestructiveOps: Boolean = true,
    val commandTimeoutSeconds: Int = 600,
    val javaHome: String = "",
    val androidHome: String = "",
    val androidSdkRoot: String = "",
    val androidNdkHome: String = "",
    val customPathAppend: String = "",
    val advancedInterface: Boolean = false,
    val navigationMode: String = "LEGACY_BOTTOM",
    val hiddenNavigationRoutes: String = "",
    val favoriteNavigationRoutes: String = ""
)

/**
 * Encrypts sensitive credentials (GitHub PAT, Runner Bearer Token and Keystore Passwords)
 * using Android Keystore hardware-backed AES-256-GCM before storing in DataStore.
 * Never persists raw plaintext secrets or logs credentials.
 */
class SecurePreferencesManager(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val EXECUTION_MODE = stringPreferencesKey("execution_mode")
        val RUNNER_URL = stringPreferencesKey("runner_url")
        val TERMUX_SHARED_TREE_URI = stringPreferencesKey("termux_shared_tree_uri")
        val TERMUX_SHARED_ROOT_PATH = stringPreferencesKey("termux_shared_root_path")
        val ENCRYPTED_RUNNER_TOKEN = stringPreferencesKey("enc_runner_token")
        val ENCRYPTED_GITHUB_TOKEN = stringPreferencesKey("enc_github_token")
        val SANDBOX_PATH_JAIL = booleanPreferencesKey("sandbox_path_jail")
        val CONFIRM_DESTRUCTIVE = booleanPreferencesKey("confirm_destructive_ops")
        val COMMAND_TIMEOUT_SEC = intPreferencesKey("command_timeout_sec")
        val ENV_JAVA_HOME = stringPreferencesKey("env_java_home")
        val ENV_ANDROID_HOME = stringPreferencesKey("env_android_home")
        val ENV_ANDROID_SDK_ROOT = stringPreferencesKey("env_android_sdk_root")
        val ENV_ANDROID_NDK_HOME = stringPreferencesKey("env_android_ndk_home")
        val ENV_CUSTOM_PATH = stringPreferencesKey("env_custom_path")
        val ADVANCED_INTERFACE = booleanPreferencesKey("advanced_interface")
        val NAVIGATION_MODE = stringPreferencesKey("navigation_mode")
        val HIDDEN_NAVIGATION_ROUTES = stringPreferencesKey("hidden_navigation_routes")
        val FAVORITE_NAVIGATION_ROUTES = stringPreferencesKey("favorite_navigation_routes")
    }

    val settingsFlow: Flow<EnvironmentSettings> = context.nimatiqDataStore.data.map { prefs ->
        val modeName = prefs[Keys.EXECUTION_MODE] ?: ExecutionMode.LOCAL_ANDROID_SHELL.name
        val mode = runCatching { ExecutionMode.valueOf(modeName) }
            .getOrDefault(ExecutionMode.LOCAL_ANDROID_SHELL)
        EnvironmentSettings(
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            executionMode = mode,
            runnerBaseUrl = prefs[Keys.RUNNER_URL] ?: "",
            termuxSharedTreeUri = prefs[Keys.TERMUX_SHARED_TREE_URI] ?: "",
            termuxSharedRootPath = prefs[Keys.TERMUX_SHARED_ROOT_PATH] ?: "",
            hasRunnerToken = !prefs[Keys.ENCRYPTED_RUNNER_TOKEN].isNullOrBlank(),
            hasGithubToken = !prefs[Keys.ENCRYPTED_GITHUB_TOKEN].isNullOrBlank(),
            sandboxPathJail = prefs[Keys.SANDBOX_PATH_JAIL] ?: true,
            confirmDestructiveOps = prefs[Keys.CONFIRM_DESTRUCTIVE] ?: true,
            commandTimeoutSeconds = prefs[Keys.COMMAND_TIMEOUT_SEC] ?: 600,
            javaHome = prefs[Keys.ENV_JAVA_HOME] ?: "",
            androidHome = prefs[Keys.ENV_ANDROID_HOME] ?: "",
            androidSdkRoot = prefs[Keys.ENV_ANDROID_SDK_ROOT] ?: "",
            androidNdkHome = prefs[Keys.ENV_ANDROID_NDK_HOME] ?: "",
            customPathAppend = prefs[Keys.ENV_CUSTOM_PATH] ?: "",
            advancedInterface = prefs[Keys.ADVANCED_INTERFACE] ?: false,
            navigationMode = prefs[Keys.NAVIGATION_MODE].takeIf { it in setOf("SIDEBAR", "LEGACY_BOTTOM", "UPDATED_BOTTOM") } ?: "LEGACY_BOTTOM",
            hiddenNavigationRoutes = prefs[Keys.HIDDEN_NAVIGATION_ROUTES] ?: "",
            favoriteNavigationRoutes = prefs[Keys.FAVORITE_NAVIGATION_ROUTES] ?: ""
        )
    }

    suspend fun updateSettings(transform: (EnvironmentSettings) -> EnvironmentSettings) {
        val current = settingsFlow.first()
        val updated = transform(current)
        context.nimatiqDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = updated.darkMode
            prefs[Keys.EXECUTION_MODE] = updated.executionMode.name
            prefs[Keys.RUNNER_URL] = updated.runnerBaseUrl.trim()
            prefs[Keys.TERMUX_SHARED_TREE_URI] = updated.termuxSharedTreeUri.trim()
            prefs[Keys.TERMUX_SHARED_ROOT_PATH] = updated.termuxSharedRootPath.trim()
            prefs[Keys.SANDBOX_PATH_JAIL] = updated.sandboxPathJail
            prefs[Keys.CONFIRM_DESTRUCTIVE] = updated.confirmDestructiveOps
            prefs[Keys.COMMAND_TIMEOUT_SEC] = updated.commandTimeoutSeconds.coerceIn(30, 3600)
            prefs[Keys.ENV_JAVA_HOME] = updated.javaHome.trim()
            prefs[Keys.ENV_ANDROID_HOME] = updated.androidHome.trim()
            prefs[Keys.ENV_ANDROID_SDK_ROOT] = updated.androidSdkRoot.trim()
            prefs[Keys.ENV_ANDROID_NDK_HOME] = updated.androidNdkHome.trim()
            prefs[Keys.ENV_CUSTOM_PATH] = updated.customPathAppend.trim()
            prefs[Keys.ADVANCED_INTERFACE] = updated.advancedInterface
            prefs[Keys.NAVIGATION_MODE] = updated.navigationMode.takeIf { it in setOf("SIDEBAR", "LEGACY_BOTTOM", "UPDATED_BOTTOM") } ?: "LEGACY_BOTTOM"
            prefs[Keys.HIDDEN_NAVIGATION_ROUTES] = updated.hiddenNavigationRoutes
            prefs[Keys.FAVORITE_NAVIGATION_ROUTES] = updated.favoriteNavigationRoutes
        }
    }

    suspend fun saveGithubToken(token: String) {
        val encrypted = if (token.isBlank()) "" else encryptSecret(token.trim())
        context.nimatiqDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_GITHUB_TOKEN] = encrypted
        }
    }

    suspend fun getGithubToken(): String {
        val prefs = context.nimatiqDataStore.data.first()
        val enc = prefs[Keys.ENCRYPTED_GITHUB_TOKEN].orEmpty()
        return if (enc.isBlank()) "" else decryptSecret(enc)
    }

    suspend fun saveRunnerToken(token: String) {
        val encrypted = if (token.isBlank()) "" else encryptSecret(token.trim())
        context.nimatiqDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_RUNNER_TOKEN] = encrypted
        }
    }

    suspend fun getRunnerToken(): String {
        val prefs = context.nimatiqDataStore.data.first()
        val enc = prefs[Keys.ENCRYPTED_RUNNER_TOKEN].orEmpty()
        return if (enc.isBlank()) "" else decryptSecret(enc)
    }

    suspend fun saveKeystoreCredentials(profileId: String, storePass: String, keyPass: String) {
        val storeKey = stringPreferencesKey("enc_ks_store_$profileId")
        val keyPassKey = stringPreferencesKey("enc_ks_key_$profileId")
        context.nimatiqDataStore.edit { prefs ->
            prefs[storeKey] = if (storePass.isEmpty()) "" else encryptSecret(storePass)
            prefs[keyPassKey] = if (keyPass.isEmpty()) "" else encryptSecret(keyPass)
        }
    }

    suspend fun getKeystoreCredentials(profileId: String): Pair<String, String> {
        val prefs = context.nimatiqDataStore.data.first()
        val storeEnc = prefs[stringPreferencesKey("enc_ks_store_$profileId")].orEmpty()
        val keyEnc = prefs[stringPreferencesKey("enc_ks_key_$profileId")].orEmpty()
        val storePass = if (storeEnc.isBlank()) "" else decryptSecret(storeEnc)
        val keyPass = if (keyEnc.isBlank()) "" else decryptSecret(keyEnc)
        return storePass to keyPass
    }

    suspend fun deleteKeystoreCredentials(profileId: String) {
        context.nimatiqDataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey("enc_ks_store_$profileId"))
            prefs.remove(stringPreferencesKey("enc_ks_key_$profileId"))
        }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encryptSecret(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptSecret(encoded: String): String {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nimatiq_secrets_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
