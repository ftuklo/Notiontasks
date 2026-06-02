package com.example.notiontasks.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class NotionDatabase(
    val id: String,
    val name: String,
    val apiKey: String
)

@Serializable
data class ICalSource(
    val url: String,
    val name: String,
    val color: Int
)

enum class AppTheme {
    MATERIAL_YOU
}

enum class WidgetStyle {
    OPAQUE, TRANSPARENT
}

class SettingsManager(context: Context) {
    private val masterKey by lazy {
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val securePrefs: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "secure_notion_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val prefs: SharedPreferences = context.getSharedPreferences("notion_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        fun extractId(input: String): String {
            val trimmed = input.trim()
            if (trimmed.length == 32 && trimmed.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                return trimmed
            }
            val regex = Regex("([a-fA-F0-9]{32})")
            val match = regex.find(trimmed)
            if (match != null) return match.groupValues[1]
            
            return if (trimmed.startsWith("http")) {
                trimmed.substringAfterLast("/").substringBefore("?").split("-").last().take(32)
            } else trimmed
        }
    }

    var databases: List<NotionDatabase>
        get() {
            val secureJson = securePrefs.getString("databases_list", null)
            if (secureJson != null) {
                return try { json.decodeFromString(secureJson) } catch (e: Exception) { emptyList() }
            }
            return emptyList()
        }
        set(value) { 
            val sanitized = value.map { it.copy(id = extractId(it.id)) }.distinctBy { it.id }
            securePrefs.edit().putString("databases_list", json.encodeToString(sanitized)).apply() 
        }

    var currentDatabaseId: String?
        get() = securePrefs.getString("current_database_id", null)?.let { extractId(it) }
        set(value) { securePrefs.edit().putString("current_database_id", value?.let { extractId(it) }).apply() }

    var apiKey: String?
        get() = databases.find { it.id == currentDatabaseId }?.apiKey
        set(value) {
            val currentId = currentDatabaseId ?: return
            databases = databases.map {
                if (it.id == currentId) it.copy(apiKey = value ?: "") else it
            }
        }

    var userName: String?
        get() = prefs.getString("user_name", null)
        set(value) { prefs.edit().putString("user_name", value).apply() }

    var onboardingCompleted: Boolean
        get() = prefs.getBoolean("onboarding_completed", false)
        set(value) { prefs.edit().putBoolean("onboarding_completed", value).apply() }

    var hiddenProperties: Set<String>
        get() = prefs.getStringSet("hidden_properties_${currentDatabaseId ?: "default"}", emptySet()) ?: emptySet()
        set(value) { prefs.edit().putStringSet("hidden_properties_${currentDatabaseId ?: "default"}", value).apply() }

    var propertyOrder: List<String>
        get() {
            val jsonStr = prefs.getString("property_order_${currentDatabaseId ?: "default"}", null) ?: return emptyList()
            return try { json.decodeFromString(jsonStr) } catch (e: Exception) { emptyList() }
        }
        set(value) { prefs.edit().putString("property_order_${currentDatabaseId ?: "default"}", json.encodeToString(value)).apply() }

    var isBiometricEnabled: Boolean
        get() = prefs.getBoolean("is_biometric_enabled", false)
        set(value) { prefs.edit().putBoolean("is_biometric_enabled", value).apply() }

    var isHapticEnabled: Boolean
        get() = prefs.getBoolean("is_haptic_enabled", true)
        set(value) { prefs.edit().putBoolean("is_haptic_enabled", value).apply() }

    var appPassword: String?
        get() = securePrefs.getString("app_password", null)
        set(value) { securePrefs.edit().putString("app_password", value).apply() }

    var theme: AppTheme
        get() = AppTheme.MATERIAL_YOU
        set(value) { /* No-op, only one theme exists now */ }

    var morningTime: Int
        get() = prefs.getInt("morning_time", 8)
        set(value) { prefs.edit().putInt("morning_time", value).apply() }

    var noonTime: Int
        get() = prefs.getInt("noon_time", 12)
        set(value) { prefs.edit().putInt("noon_time", value).apply() }

    var eveningTime: Int
        get() = prefs.getInt("evening_time", 18)
        set(value) { prefs.edit().putInt("evening_time", value).apply() }

    var widgetOpacity: Float
        get() = prefs.getFloat("widget_opacity", 0.85f)
        set(value) { prefs.edit().putFloat("widget_opacity", value).apply() }

    var widgetBlur: Float
        get() = prefs.getFloat("widget_blur", 40f)
        set(value) { prefs.edit().putFloat("widget_blur", value).apply() }

    var widgetStyle: WidgetStyle
        get() {
            val styleStr = prefs.getString("widget_style", WidgetStyle.OPAQUE.name)
            return try { WidgetStyle.valueOf(styleStr!!) } catch (e: Exception) { WidgetStyle.OPAQUE }
        }
        set(value) { prefs.edit().putString("widget_style", value.name).apply() }

    var iCalSources: List<ICalSource>
        get() {
            val jsonStr = securePrefs.getString("ical_sources", null) ?: return emptyList()
            return try { json.decodeFromString(jsonStr) } catch (e: Exception) { emptyList() }
        }
        set(value) { securePrefs.edit().putString("ical_sources", json.encodeToString(value)).apply() }

    var deletedICalIds: Set<String>
        get() = prefs.getStringSet("deleted_ical_ids", emptySet()) ?: emptySet()
        set(value) { prefs.edit().putStringSet("deleted_ical_ids", value).apply() }

    var isCalendarEnabled: Boolean
        get() = prefs.getBoolean("is_calendar_enabled", true)
        set(value) { prefs.edit().putBoolean("is_calendar_enabled", value).apply() }

    var enabledGoogleCalendars: Set<String>
        get() = prefs.getStringSet("enabled_google_calendars", null) ?: emptySet()
        set(value) = prefs.edit().putStringSet("enabled_google_calendars", value).apply()

    var lastSyncTime: Long
        get() = prefs.getLong("last_sync_time", 0L)
        set(value) = prefs.edit().putLong("last_sync_time", value).apply()

    fun addDatabase(db: NotionDatabase) {
        val sanitizedId = extractId(db.id)
        val current = databases.toMutableList()
        val index = current.indexOfFirst { it.id == sanitizedId }
        val newDb = db.copy(id = sanitizedId)
        if (index != -1) current[index] = newDb else current.add(newDb)
        databases = current
        currentDatabaseId = sanitizedId
    }
}
