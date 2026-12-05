package com.galaxyvision.os.data

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlin.reflect.KProperty

/** Compose-observable property persisted in SharedPreferences. */
class PrefState<T>(
    private val sp: SharedPreferences, private val key: String, private val def: T
) {
    @Suppress("UNCHECKED_CAST")
    private var state = mutableStateOf(
        when (def) {
            is Boolean -> sp.getBoolean(key, def) as T
            is Int -> sp.getInt(key, def) as T
            is Float -> sp.getFloat(key, def) as T
            is String -> (sp.getString(key, def) ?: def) as T
            else -> def
        }
    )
    operator fun getValue(r: Any?, p: KProperty<*>): T = state.value
    operator fun setValue(r: Any?, p: KProperty<*>, v: T) {
        state.value = v
        sp.edit().apply {
            when (v) {
                is Boolean -> putBoolean(key, v)
                is Int -> putInt(key, v)
                is Float -> putFloat(key, v)
                is String -> putString(key, v)
            }
        }.apply()
    }
}

class Prefs(private val ctx: Context) {
    private val sp = ctx.getSharedPreferences("gv_settings", Context.MODE_PRIVATE)

    private fun <T> p(key: String, def: T) = PrefState(sp, key, def)

    // Hand tracking. Off by default: the camera never starts until the user opts in.
    var handTracking by p("hand_tracking", false)
    var sensitivity by p("sensitivity", 0.5f)          // 0..1
    var frontCamera by p("front_camera", true)
    var trackingFps by p("tracking_fps", 24)           // 15 / 24 / 30
    var cameraRes by p("camera_res", 1)                // 0=320x240 1=480x360 2=640x480

    // Performance
    var lowMemory by p("low_memory", defaultLowMemory())
    var floatingLaunch by p("floating_launch", false)

    // Appearance / sound
    var glassOpacity by p("glass_opacity", 0.55f)
    var arOpacity by p("ar_opacity", 0.75f)
    var accent by p("accent", 0)                       // index into accent palette
    var uiSounds by p("ui_sounds", true)
    var showCursor by p("show_cursor", true)

    // VR / cinema
    var ipd by p("ipd", 0.5f)                          // 0..1 -> eye separation
    var screenDistance by p("screen_distance", 0.5f)   // 0..1
    var cinemaScreenSize by p("cinema_size", 0.7f)

    // AI (non-secret parts). API key lives in encrypted storage below.
    var aiProvider by p("ai_provider", "none")         // none | openai | anthropic
    var aiBaseUrl by p("ai_base_url", "https://api.openai.com/v1")
    var aiModel by p("ai_model", "gpt-4o-mini")
    var aiCloudConsent by p("ai_consent", false)       // explicit consent to send text to provider

    var favorites: Set<String>
        get() = sp.getStringSet("favorites", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("favorites", v).apply() }
    var recents: List<String>
        get() = (sp.getString("recents", "") ?: "").split(",").filter { it.isNotBlank() }
        set(v) { sp.edit().putString("recents", v.joinToString(",")).apply() }

    private val securePrefs: SharedPreferences? by lazy {
        runCatching {
            val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                ctx, "gv_secure", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrNull()
    }
    fun apiKey(): String = securePrefs?.getString("api_key", "") ?: ""
    fun setApiKey(k: String) { securePrefs?.edit()?.putString("api_key", k)?.apply() }
    val secureStorageAvailable: Boolean get() = securePrefs != null

    fun resetAll() {
        sp.edit().clear().apply()
        securePrefs?.edit()?.clear()?.apply()
    }

    private fun defaultLowMemory(): Boolean {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return am.isLowRamDevice || mi.totalMem < 5L * 1024 * 1024 * 1024
    }
}
