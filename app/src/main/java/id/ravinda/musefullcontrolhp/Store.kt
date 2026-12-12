package id.ravinda.musefullcontrolhp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Penyimpanan lokal: API key model (terenkripsi Android Keystore, tanpa
 * fallback plaintext), pengaturan penyedia model, allowlist aplikasi,
 * saklar shell, dan log audit.
 */
object Store {
    private const val PREFS = "mfch"
    const val DEFAULT_BASE_URL = "https://openrouter.ai/api/v1"
    const val DEFAULT_MODEL = "openai/gpt-4o-mini"
    private const val KEY_ALIAS = "mfch-apikey-wrap"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- API key (Keystore) ----------
    private fun wrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    /** Simpan API key terenkripsi Keystore. Melempar exception bila Keystore gagal. */
    fun setApiKey(ctx: Context, key: String) {
        if (key.isBlank()) {
            prefs(ctx).edit().remove("apiKeySealed").apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey())
        val sealed = cipher.iv + cipher.doFinal(key.toByteArray(Charsets.UTF_8))
        prefs(ctx).edit()
            .putString("apiKeySealed", Base64.encodeToString(sealed, Base64.NO_WRAP))
            .apply()
    }

    fun apiKey(ctx: Context): String? {
        val sealedB64 = prefs(ctx).getString("apiKeySealed", null) ?: return null
        return try {
            val sealed = Base64.decode(sealedB64, Base64.NO_WRAP)
            val iv = sealed.copyOfRange(0, 12)
            val ct = sealed.copyOfRange(12, sealed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrapKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    fun hasApiKey(ctx: Context): Boolean = prefs(ctx).contains("apiKeySealed")

    // ---------- pengaturan model ----------
    fun baseUrl(ctx: Context): String =
        (prefs(ctx).getString("baseUrl", DEFAULT_BASE_URL) ?: "")
            .trim().trimEnd('/')

    fun setBaseUrl(ctx: Context, url: String) =
        prefs(ctx).edit().putString("baseUrl", url.trim().trimEnd('/')).apply()

    fun model(ctx: Context): String = prefs(ctx).getString("model", DEFAULT_MODEL)?.trim()?.ifEmpty { DEFAULT_MODEL } ?: DEFAULT_MODEL
    fun setModel(ctx: Context, m: String) =
        prefs(ctx).edit().putString("model", m.trim()).apply()

    fun visionEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("vision", false)
    fun setVisionEnabled(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("vision", v).apply()

    /** Harga USD per 1 juta token (opsional, untuk perkiraan biaya). */
    fun priceIn(ctx: Context): Double =
        prefs(ctx).getString("priceIn", "")?.toDoubleOrNull() ?: 0.0

    fun priceOut(ctx: Context): Double =
        prefs(ctx).getString("priceOut", "")?.toDoubleOrNull() ?: 0.0

    fun setPrices(ctx: Context, inUsd: String, outUsd: String) =
        prefs(ctx).edit().putString("priceIn", inUsd.trim())
            .putString("priceOut", outUsd.trim()).apply()

    // ---------- shell ----------
    fun shellEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("shellEnabled", false)
    fun setShellEnabled(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("shellEnabled", v).apply()

    // ---------- allowlist ----------
    fun allowlist(ctx: Context): MutableSet<String> =
        HashSet(prefs(ctx).getStringSet("allowlist", emptySet()) ?: emptySet())

    fun setAllowlist(ctx: Context, set: Set<String>) =
        prefs(ctx).edit().putStringSet("allowlist", HashSet(set)).apply()

    // ---------- log audit ----------
    private fun auditFile(ctx: Context) = File(ctx.filesDir, "audit.log")

    @Synchronized
    fun audit(ctx: Context, event: String) {
        try {
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val f = auditFile(ctx)
            if (f.length() > 512 * 1024) {
                val lines = f.readLines().takeLast(500)
                f.writeText(lines.joinToString("\n") + "\n")
            }
            f.appendText("$ts  $event\n")
        } catch (_: Exception) {
        }
    }

    fun auditTail(ctx: Context, maxLines: Int = 200): String = try {
        auditFile(ctx).readLines().takeLast(maxLines).joinToString("\n")
    } catch (_: Exception) {
        "(log kosong)"
    }
}
