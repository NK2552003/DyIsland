package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.IslandConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

private val Context.islandDataStore: DataStore<Preferences> by preferencesDataStore(name = "island_settings")

@Singleton
class IslandSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val configKey = stringPreferencesKey("island_config_v1")

    val configFlow: Flow<IslandConfig> = context.islandDataStore.data
        .catch { e ->
            Timber.e(e, "Failed reading Island DataStore")
            emit(androidx.datastore.preferences.core.emptyPreferences())
        }
        .map { prefs ->
            val raw = prefs[configKey]
            if (raw.isNullOrBlank()) {
                IslandConfig()
            } else {
                runCatching { json.decodeFromString<IslandConfig>(raw) }
                    .getOrElse {
                        Timber.w(it, "Corrupt IslandConfig JSON, falling back to defaults")
                        IslandConfig()
                    }
            }
        }

    suspend fun updateConfig(transform: (IslandConfig) -> IslandConfig) {
        context.islandDataStore.edit { prefs ->
            val current = prefs[configKey]?.let {
                runCatching { json.decodeFromString<IslandConfig>(it) }.getOrNull()
            } ?: IslandConfig()
            val updated = transform(current)
            prefs[configKey] = json.encodeToString(updated)
        }
    }

    suspend fun resetDefaults() {
        updateConfig { IslandConfig(onboardingCompleted = it.onboardingCompleted) }
    }

    suspend fun exportBackupJson(): String {
        val current = configFlow.first()
        return json.encodeToString(current)
    }

    suspend fun importBackupJson(rawJson: String): Result<IslandConfig> = runCatching {
        val decoded = json.decodeFromString<IslandConfig>(rawJson.trim())
        context.islandDataStore.edit { prefs ->
            prefs[configKey] = json.encodeToString(decoded)
        }
        decoded
    }
}
