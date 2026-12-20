package com.cartographer.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ToolbarDockEdge {
    RIGHT,
    LEFT,
    TOP,
    BOTTOM,
    FLOATING
}

data class UserPreferences(
    val toolbarDockEdge: ToolbarDockEdge = ToolbarDockEdge.RIGHT,
    val toolbarFloatX: Float = 0.85f,
    val toolbarFloatY: Float = 0.5f,
    val hoverSensitivity: Float = 1.0f,
    val audioEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val hasCompletedSPenCheck: Boolean = false,
    val bossTimerEnabled: Boolean = false
)

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cartographer_prefs"
)

class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val TOOLBAR_DOCK = stringPreferencesKey("toolbar_dock_edge")
        val TOOLBAR_FLOAT_X = floatPreferencesKey("toolbar_float_x")
        val TOOLBAR_FLOAT_Y = floatPreferencesKey("toolbar_float_y")
        val HOVER_SENSITIVITY = floatPreferencesKey("hover_sensitivity")
        val AUDIO_ENABLED = booleanPreferencesKey("audio_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SPEN_CHECK_DONE = booleanPreferencesKey("spen_check_done")
        val BOSS_TIMER_ENABLED = booleanPreferencesKey("boss_timer_enabled")
    }

    val preferences: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        val dockEdge = prefs[Keys.TOOLBAR_DOCK]?.let {
            runCatching { ToolbarDockEdge.valueOf(it) }.getOrNull()
        } ?: ToolbarDockEdge.RIGHT

        UserPreferences(
            toolbarDockEdge = dockEdge,
            toolbarFloatX = prefs[Keys.TOOLBAR_FLOAT_X] ?: 0.85f,
            toolbarFloatY = prefs[Keys.TOOLBAR_FLOAT_Y] ?: 0.5f,
            hoverSensitivity = prefs[Keys.HOVER_SENSITIVITY] ?: 1.0f,
            audioEnabled = prefs[Keys.AUDIO_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            hasCompletedSPenCheck = prefs[Keys.SPEN_CHECK_DONE] ?: false,
            bossTimerEnabled = prefs[Keys.BOSS_TIMER_ENABLED] ?: false
        )
    }

    suspend fun setToolbarDock(edge: ToolbarDockEdge, floatX: Float? = null, floatY: Float? = null) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.TOOLBAR_DOCK] = edge.name
            if (floatX != null) prefs[Keys.TOOLBAR_FLOAT_X] = floatX.coerceIn(0.05f, 0.95f)
            if (floatY != null) prefs[Keys.TOOLBAR_FLOAT_Y] = floatY.coerceIn(0.05f, 0.95f)
        }
    }

    suspend fun setHoverSensitivity(sensitivity: Float) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.HOVER_SENSITIVITY] = sensitivity.coerceIn(0.4f, 2.0f)
        }
    }

    suspend fun setAudioEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.AUDIO_ENABLED] = enabled
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun setSPenCheckCompleted(completed: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.SPEN_CHECK_DONE] = completed
        }
    }

    suspend fun setBossTimerEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.BOSS_TIMER_ENABLED] = enabled
        }
    }
}
