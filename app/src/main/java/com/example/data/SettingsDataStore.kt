package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gameSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "desa_kelam_settings")

enum class GraphicsQuality(val label: String, val renderScale: Float) {
    LOW("Low", 0.65f),
    MEDIUM("Medium", 0.80f),
    HIGH("High", 0.95f),
    ULTRA("Ultra", 1.0f)
}

data class GameSettings(
    val quality: GraphicsQuality = GraphicsQuality.HIGH,
    val lookSensitivity: Float = 1.0f,
    val masterVolume: Float = 0.85f,
    val musicVolume: Float = 0.65f,
    val sfxVolume: Float = 0.90f,
    val displayName: String = "Penjelajah"
)

class SettingsRepository(private val context: Context) {
    private val keyQuality = stringPreferencesKey("graphics_quality")
    private val keySens = floatPreferencesKey("look_sensitivity")
    private val keyMaster = floatPreferencesKey("master_volume")
    private val keyMusic = floatPreferencesKey("music_volume")
    private val keySfx = floatPreferencesKey("sfx_volume")
    private val keyName = stringPreferencesKey("display_name")

    val settingsFlow: Flow<GameSettings> = context.applicationContext.gameSettingsStore.data.map { prefs ->
        val rawQ = prefs[keyQuality] ?: GraphicsQuality.HIGH.name
        val quality = GraphicsQuality.entries.firstOrNull { it.name == rawQ } ?: GraphicsQuality.HIGH
        GameSettings(
            quality = quality,
            lookSensitivity = (prefs[keySens] ?: 1.0f).coerceIn(0.4f, 2.2f),
            masterVolume = (prefs[keyMaster] ?: 0.85f).coerceIn(0f, 1f),
            musicVolume = (prefs[keyMusic] ?: 0.65f).coerceIn(0f, 1f),
            sfxVolume = (prefs[keySfx] ?: 0.90f).coerceIn(0f, 1f),
            displayName = (prefs[keyName] ?: "Penjelajah").take(24).ifBlank { "Penjelajah" }
        )
    }

    suspend fun saveSettings(settings: GameSettings) {
        context.applicationContext.gameSettingsStore.edit { prefs ->
            prefs[keyQuality] = settings.quality.name
            prefs[keySens] = settings.lookSensitivity.coerceIn(0.4f, 2.2f)
            prefs[keyMaster] = settings.masterVolume.coerceIn(0f, 1f)
            prefs[keyMusic] = settings.musicVolume.coerceIn(0f, 1f)
            prefs[keySfx] = settings.sfxVolume.coerceIn(0f, 1f)
            prefs[keyName] = settings.displayName.take(24).ifBlank { "Penjelajah" }
        }
    }
}
