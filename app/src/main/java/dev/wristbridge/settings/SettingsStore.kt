package dev.wristbridge.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")
private val MUTED = stringSetPreferencesKey("muted_apps")
private val VIBRATE = booleanPreferencesKey("vibrate")
private val SEEN = stringSetPreferencesKey("seen_apps")
private val HEALTH_INTERVAL = androidx.datastore.preferences.core.intPreferencesKey("health_interval_min")
private val ACCENT = androidx.datastore.preferences.core.stringPreferencesKey("accent")

// NUL never appears in iOS bundle ids or display names.
private const val SEP = '\u0000'

fun encodeSeenApps(apps: Map<String, String>): Set<String> = apps.map { (id, name) -> "$id$SEP$name" }.toSet()

fun decodeSeenApps(raw: Set<String>): Map<String, String> =
    raw.filter { SEP in it }.associate { it.substringBefore(SEP) to it.substringAfter(SEP) }

class SettingsStore(private val context: Context) {
    val mutedApps: Flow<Set<String>> = context.dataStore.data.map { it[MUTED].orEmpty() }
    val vibrate: Flow<Boolean> = context.dataStore.data.map { it[VIBRATE] ?: true }
    val seenApps: Flow<Map<String, String>> = context.dataStore.data.map { decodeSeenApps(it[SEEN].orEmpty()) }
    val healthIntervalMin: Flow<Int> = context.dataStore.data.map { it[HEALTH_INTERVAL] ?: 15 }
    val accent: Flow<String> = context.dataStore.data.map { it[ACCENT] ?: "lavender" }

    suspend fun apply(update: SettingsUpdate) = context.dataStore.edit { prefs ->
        update.vibrate?.let { prefs[VIBRATE] = it }
        update.muted?.let { prefs[MUTED] = it }
        update.healthIntervalMin?.let { prefs[HEALTH_INTERVAL] = it }
        update.accent?.let { prefs[ACCENT] = it }
    }

    suspend fun setMuted(appId: String, muted: Boolean) = context.dataStore.edit {
        val current = it[MUTED].orEmpty()
        it[MUTED] = if (muted) current + appId else current - appId
    }

    suspend fun setVibrate(on: Boolean) = context.dataStore.edit { it[VIBRATE] = on }

    suspend fun addSeenApp(appId: String, name: String) = context.dataStore.edit {
        val seen = decodeSeenApps(it[SEEN].orEmpty())
        if (seen[appId] != name) it[SEEN] = encodeSeenApps(seen + (appId to name))
    }
}
