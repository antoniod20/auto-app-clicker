package com.windclicker

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit

enum class ClickMode { TOAST, CLICK, AUTO_CLICK }

class Prefs(context: Context) {
    private val appContext = context.applicationContext
    private val sp = appContext.getSharedPreferences("windclicker", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean(KEY_ENABLED, true)
        set(value) = sp.edit { putBoolean(KEY_ENABLED, value) }

    var reminderEnabled: Boolean
        get() = sp.getBoolean(KEY_REMINDER, false)
        set(value) = sp.edit { putBoolean(KEY_REMINDER, value) }

    // SharedPreferences keeps listeners weakly, so the reference must be held here.
    private var enabledListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun setOnEnabledChanged(onChange: (Boolean) -> Unit) {
        enabledListener?.let(sp::unregisterOnSharedPreferenceChangeListener)
        enabledListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_ENABLED) onChange(enabled)
        }.also(sp::registerOnSharedPreferenceChangeListener)
    }

    var fileUri: String?
        get() = sp.getString(KEY_FILE_URI, null)
        set(value) = sp.edit { putString(KEY_FILE_URI, value) }

    var fileName: String?
        get() = sp.getString(KEY_FILE_NAME, null)
        set(value) = sp.edit { putString(KEY_FILE_NAME, value) }

    // Versions before multi-app selection stored a single package/label: read them as a one-item list.
    var targetPackages: Set<String>
        get() = sp.getStringSet(KEY_TARGET_PACKAGES, null)?.toSet()
            ?: setOfNotNull(sp.getString(KEY_LEGACY_TARGET_PACKAGE, null))
        set(value) = sp.edit { putStringSet(KEY_TARGET_PACKAGES, value) }

    var targetLabels: List<String>
        get() = sp.getString(KEY_TARGET_LABELS, null)?.split('\n')?.filter { it.isNotEmpty() }
            ?: listOfNotNull(sp.getString(KEY_LEGACY_TARGET_LABEL, null))
        set(value) = sp.edit { putString(KEY_TARGET_LABELS, value.joinToString("\n")) }

    var mode: ClickMode
        get() = sp.getString(KEY_MODE, null)?.let { runCatching { ClickMode.valueOf(it) }.getOrNull() }
            // Versions before the continuous mode stored a plain boolean.
            ?: if (sp.getBoolean(KEY_LEGACY_CLICK_MODE, false)) ClickMode.CLICK else ClickMode.TOAST
        set(value) = sp.edit { putString(KEY_MODE, value.name) }

    var autoClickIntervalMs: Long
        get() = sp.getLong(KEY_AUTO_CLICK_INTERVAL, 1000L)
        set(value) = sp.edit { putLong(KEY_AUTO_CLICK_INTERVAL, value) }

    /** Strength of the vibration, from 10 to 100. */
    var vibrationPercent: Int
        get() = sp.getInt(KEY_VIBRATION, 100)
        set(value) = sp.edit { putInt(KEY_VIBRATION, value) }

    var overlayX: Int?
        get() = sp.getInt(KEY_OVERLAY_X, -1).takeIf { it >= 0 }
        set(value) = sp.edit { putInt(KEY_OVERLAY_X, value ?: -1) }

    var overlayY: Int?
        get() = sp.getInt(KEY_OVERLAY_Y, -1).takeIf { it >= 0 }
        set(value) = sp.edit { putInt(KEY_OVERLAY_Y, value ?: -1) }

    /** Files picked before the editor existed only got a read grant. */
    fun canWriteFile(): Boolean {
        val uri = fileUri ?: return false
        return appContext.contentResolver.persistedUriPermissions.any { it.uri.toString() == uri && it.isWritePermission }
    }

    /** Re-read on every use so edits to the txt file are picked up without re-selecting it. */
    fun loadWords(): List<String> =
        readText().orEmpty().lines().map { it.replace(INVISIBLE_CHARS, "").trim() }.filter { it.isNotEmpty() }.distinct()

    fun readText(): String? {
        val uri = fileUri ?: return null
        return try {
            appContext.contentResolver.openInputStream(Uri.parse(uri))?.bufferedReader()?.use { it.readText() }
        } catch (e: Exception) {
            null
        }
    }

    fun writeText(text: String): Boolean {
        val uri = Uri.parse(fileUri ?: return false)
        return try {
            // "wt" truncates; some document providers only support plain "w".
            val stream = runCatching { appContext.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                ?: appContext.contentResolver.openOutputStream(uri, "w")
            stream?.bufferedWriter()?.use { it.write(text) } != null
        } catch (e: Exception) {
            false
        }
    }

    private companion object {
        // BOM and zero-width characters some editors add: invisible, but they break the match.
        val INVISIBLE_CHARS = Regex("[\uFEFF\u200B-\u200D\u2060]")
        const val KEY_ENABLED = "enabled"
        const val KEY_REMINDER = "reminder_enabled"
        const val KEY_FILE_URI = "file_uri"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_TARGET_PACKAGES = "target_packages"
        const val KEY_TARGET_LABELS = "target_labels"
        const val KEY_LEGACY_TARGET_PACKAGE = "target_package"
        const val KEY_LEGACY_TARGET_LABEL = "target_label"
        const val KEY_MODE = "mode"
        const val KEY_LEGACY_CLICK_MODE = "click_mode"
        const val KEY_AUTO_CLICK_INTERVAL = "auto_click_interval_ms"
        const val KEY_VIBRATION = "vibration_percent"
        const val KEY_OVERLAY_X = "overlay_x"
        const val KEY_OVERLAY_Y = "overlay_y"
    }
}
