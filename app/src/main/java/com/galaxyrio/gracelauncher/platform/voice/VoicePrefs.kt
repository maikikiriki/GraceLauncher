package com.galaxyrio.gracelauncher.platform.voice

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Voice settings. The API key lives in EncryptedSharedPreferences (Keystore
 * master key); the whole file is excluded from Android backup and from the
 * launcher backup, and the key is never logged or shown after saving.
 */
object VoicePrefs {
    const val FileName = "vista_voice_secure"
    private const val KeyEnabled = "enabled"
    private const val KeyBaseUrl = "base_url"
    private const val KeyModel = "model"
    private const val KeyApiKey = "api_key"
    private const val KeyFreeformPercent = "freeform_percent"
    private const val KeyLastWallpaper = "last_wallpaper_hex"
    private const val KeyButtonColor = "button_color_hex"
    private const val KeyButtonCorner = "button_corner"
    private const val KeyButtonOffsetX = "button_offset_x_dp"
    private const val KeyButtonOffsetY = "button_offset_y_dp"
    private const val KeyButtonSize = "button_size_dp"
    private const val KeyButtonLocked = "button_locked"
    private const val KeyButtonDocked = "button_docked"

    // Building a MasterKey touches the Keystore and creating
    // EncryptedSharedPreferences re-reads/decrypts its index. Both used to
    // happen on every read (isEnabled on each resume, buttonStyle on every
    // recomposition), so the instance is built once per process. The
    // preferences object itself is thread-safe; the lock only guards the
    // one-time construction. A failed construction is not cached, so a
    // later call can retry once the Keystore is available again.
    @Volatile private var cachedPrefs: SharedPreferences? = null
    private val prefsLock = Any()

    private fun prefs(context: Context): SharedPreferences {
        cachedPrefs?.let { return it }
        return synchronized(prefsLock) {
            cachedPrefs ?: run {
                val app = context.applicationContext
                val masterKey = MasterKey.Builder(app)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                EncryptedSharedPreferences.create(
                    app, FileName, masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                ).also { cachedPrefs = it }
            }
        }
    }

    fun isEnabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KeyEnabled, false) }.getOrDefault(false)

    fun setEnabled(context: Context, enabled: Boolean) =
        runCatching { prefs(context).edit().putBoolean(KeyEnabled, enabled).apply() }

    data class AiConfig(val baseUrl: String, val model: String, val apiKey: String) {
        val isUsable: Boolean get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
    }

    fun aiConfig(context: Context): AiConfig = runCatching {
        val p = prefs(context)
        AiConfig(
            p.getString(KeyBaseUrl, "https://api.openai.com/v1").orEmpty(),
            p.getString(KeyModel, "").orEmpty(),
            p.getString(KeyApiKey, "").orEmpty(),
        )
    }.getOrDefault(AiConfig("https://api.openai.com/v1", "", ""))

    fun hasApiKey(context: Context): Boolean = aiConfig(context).apiKey.isNotBlank()

    /** Empty [apiKey] keeps the stored one, so the field never shows it. */
    fun saveAiConfig(context: Context, baseUrl: String, model: String, apiKey: String) {
        runCatching {
            val editor = prefs(context).edit()
                .putString(KeyBaseUrl, baseUrl.trim().trimEnd('/'))
                .putString(KeyModel, model.trim())
            if (apiKey.isNotBlank()) editor.putString(KeyApiKey, apiKey.trim())
            editor.apply()
        }
    }

    fun clearApiKey(context: Context) =
        runCatching { prefs(context).edit().remove(KeyApiKey).apply() }

    fun freeformPercent(context: Context): Int =
        runCatching { prefs(context).getInt(KeyFreeformPercent, 70) }.getOrDefault(70)
            .coerceIn(40, 95)

    fun setFreeformPercent(context: Context, percent: Int) =
        runCatching { prefs(context).edit().putInt(KeyFreeformPercent, percent.coerceIn(40, 95)).apply() }

    fun lastWallpaperHex(context: Context): String =
        runCatching { prefs(context).getString(KeyLastWallpaper, "#20242A") }.getOrNull() ?: "#20242A"

    /** Voice button look/place. Defaults are the original bottom-right. */
    data class ButtonStyle(
        val colorHex: String = "",
        val corner: String = "bottom_end",
        val offsetXDp: Int = 0,
        val offsetYDp: Int = 0,
        val sizeDp: Int = 56,
        val locked: Boolean = false,
        val docked: Boolean = false,
    )

    fun buttonStyle(context: Context): ButtonStyle = runCatching {
        val p = prefs(context)
        ButtonStyle(
            colorHex = p.getString(KeyButtonColor, "").orEmpty(),
            corner = p.getString(KeyButtonCorner, "bottom_end") ?: "bottom_end",
            offsetXDp = p.getInt(KeyButtonOffsetX, 0).coerceIn(-420, 420),
            offsetYDp = p.getInt(KeyButtonOffsetY, 0).coerceIn(-760, 420),
            sizeDp = p.getInt(KeyButtonSize, 56).coerceIn(40, 96),
            locked = p.getBoolean(KeyButtonLocked, false),
            docked = p.getBoolean(KeyButtonDocked, false),
        )
    }.getOrDefault(ButtonStyle())

    fun saveButtonStyle(context: Context, style: ButtonStyle) {
        runCatching {
            prefs(context).edit()
                .putString(KeyButtonColor, style.colorHex)
                .putString(KeyButtonCorner, style.corner)
                .putInt(KeyButtonOffsetX, style.offsetXDp.coerceIn(-420, 420))
                .putInt(KeyButtonOffsetY, style.offsetYDp.coerceIn(-760, 420))
                .putInt(KeyButtonSize, style.sizeDp.coerceIn(40, 96))
                .putBoolean(KeyButtonLocked, style.locked)
                .putBoolean(KeyButtonDocked, style.docked)
                .apply()
        }
    }

    fun setLastWallpaperHex(context: Context, hex: String) =
        runCatching { prefs(context).edit().putString(KeyLastWallpaper, hex).apply() }
}
