package app.nova.tv.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Everything the app keeps on disk goes through here.
 *
 * Values are encrypted with AES-256-GCM using a key that lives in the Android
 * Keystore (hardware-backed on most TVs) and can never be exported. Even with
 * root access to the app's files, the stored server, username, password and
 * favorites are unreadable without that key.
 */
class SecureStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("nova_secure", Context.MODE_PRIVATE)

    // ---------- Credentials ----------

    fun saveCredentials(c: Credentials) {
        prefs.edit()
            .putString(K_SERVER, encrypt(c.server))
            .putString(K_USER, encrypt(c.username))
            .putString(K_PASS, encrypt(c.password))
            .putBoolean(K_CLEARTEXT, c.allowCleartext)
            .apply()
    }

    fun loadCredentials(): Credentials? {
        val server = decrypt(prefs.getString(K_SERVER, null)) ?: return null
        val user = decrypt(prefs.getString(K_USER, null)) ?: return null
        val pass = decrypt(prefs.getString(K_PASS, null)) ?: return null
        return Credentials(server, user, pass, prefs.getBoolean(K_CLEARTEXT, false))
    }

    // ---------- Favorites (stream ids) ----------

    fun loadFavorites(): List<Int> {
        val raw = decrypt(prefs.getString(K_FAVS, null)) ?: return emptyList()
        return raw.split(',').mapNotNull { it.toIntOrNull() }
    }

    fun saveFavorites(ids: List<Int>) {
        prefs.edit().putString(K_FAVS, encrypt(ids.joinToString(","))).apply()
    }

    // ---------- Generic encrypted values (profiles and per-profile data) ----------

    fun getSecret(key: String): String? = decrypt(prefs.getString("x_$key", null))

    fun putSecret(key: String, value: String) {
        prefs.edit().putString("x_$key", encrypt(value)).apply()
    }

    fun removeSecret(key: String) {
        prefs.edit().remove("x_$key").apply()
    }

    /** Remembered profile ("Remember on this TV"), or null to ask every time. */
    var rememberedProfile: Int?
        get() = prefs.getInt(K_REMEMBER, -1).takeIf { it >= 0 }
        set(v) { prefs.edit().apply { if (v == null) remove(K_REMEMBER) else putInt(K_REMEMBER, v) }.apply() }

    // ---------- Recently watched (stream ids, newest first) ----------

    fun loadRecents(): List<Int> {
        val raw = decrypt(prefs.getString(K_RECENTS, null)) ?: return emptyList()
        return raw.split(',').mapNotNull { it.toIntOrNull() }
    }

    fun saveRecents(ids: List<Int>) {
        prefs.edit().putString(K_RECENTS, encrypt(ids.joinToString(","))).apply()
    }

    // ---------- PIN lock ----------

    val hasPin: Boolean get() = prefs.contains(K_PIN_HASH)

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(K_PIN_SALT, b64(salt))
            .putString(K_PIN_HASH, b64(hashPin(pin, salt)))
            .putInt(K_PIN_FAILS, 0)
            .putLong(K_PIN_LOCK_UNTIL, 0)
            .apply()
    }

    fun clearPin() {
        prefs.edit().remove(K_PIN_HASH).remove(K_PIN_SALT)
            .remove(K_PIN_FAILS).remove(K_PIN_LOCK_UNTIL).apply()
    }

    /** Milliseconds the user must still wait before trying again (0 = may try). */
    fun pinLockRemainingMs(): Long =
        (prefs.getLong(K_PIN_LOCK_UNTIL, 0) - System.currentTimeMillis()).coerceAtLeast(0)

    /**
     * Checks a PIN in constant time. After 5 wrong attempts the PIN is locked
     * for 30 s, and the wait doubles with every further miss (max 30 min).
     */
    fun checkPin(pin: String): Boolean {
        if (pinLockRemainingMs() > 0) return false
        val salt = unb64(prefs.getString(K_PIN_SALT, null)) ?: return false
        val stored = unb64(prefs.getString(K_PIN_HASH, null)) ?: return false
        val ok = MessageDigest.isEqual(stored, hashPin(pin, salt))
        if (ok) {
            prefs.edit().putInt(K_PIN_FAILS, 0).putLong(K_PIN_LOCK_UNTIL, 0).apply()
        } else {
            val fails = prefs.getInt(K_PIN_FAILS, 0) + 1
            val edit = prefs.edit().putInt(K_PIN_FAILS, fails)
            if (fails >= 5) {
                val wait = (30_000L shl (fails - 5).coerceAtMost(6)).coerceAtMost(30 * 60_000L)
                edit.putLong(K_PIN_LOCK_UNTIL, System.currentTimeMillis() + wait)
            }
            edit.apply()
        }
        return ok
    }

    /** Signs out: wipes every stored value and destroys the encryption key. */
    fun wipeAll() {
        prefs.edit().clear().commit()
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.deleteEntry(KEY_ALIAS)
        }
    }

    // ---------- Crypto helpers ----------

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return b64(iv + ct)
    }

    private fun decrypt(stored: String?): String? {
        val bytes = unb64(stored) ?: return null
        if (bytes.size < 13) return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
            String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String?): ByteArray? =
        s?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nova_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val K_SERVER = "s"
        private const val K_USER = "u"
        private const val K_PASS = "p"
        private const val K_CLEARTEXT = "c"
        private const val K_FAVS = "f"
        private const val K_RECENTS = "r"
        private const val K_REMEMBER = "rp"
        private const val K_PIN_HASH = "ph"
        private const val K_PIN_SALT = "ps"
        private const val K_PIN_FAILS = "pf"
        private const val K_PIN_LOCK_UNTIL = "pl"
    }
}
