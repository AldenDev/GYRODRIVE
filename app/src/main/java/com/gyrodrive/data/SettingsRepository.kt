package com.gyrodrive.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gyrodrive.model.AppSettings
import com.gyrodrive.model.ControlAction
import com.gyrodrive.model.GamepadInput
import com.gyrodrive.model.SteeringAxis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gyrodrive_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val sensitivity = floatPreferencesKey("sensitivity")
        val deadzone = floatPreferencesKey("deadzone")
        val smoothing = floatPreferencesKey("smoothing")
        val response = floatPreferencesKey("response")
        val maxAngle = floatPreferencesKey("max_angle")
        val invert = booleanPreferencesKey("invert")
        val vibration = booleanPreferencesKey("vibration")
        val axis = stringPreferencesKey("steering_axis")
        val autoReconnect = booleanPreferencesKey("auto_reconnect")
        val lastHost = stringPreferencesKey("last_host")
        fun binding(action: ControlAction) = stringPreferencesKey("bind_${action.name}")
    }

    val settings: Flow<AppSettings> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }

    suspend fun setLastHost(address: String) {
        context.dataStore.edit { it[Keys.lastHost] = address }
    }

    /** Restore every setting to its default; keeps only the remembered PC for auto-reconnect. */
    suspend fun resetToDefaults() {
        update { AppSettings(lastHostAddress = it.lastHostAddress) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            sensitivity = this[Keys.sensitivity] ?: d.sensitivity,
            deadzone = this[Keys.deadzone] ?: d.deadzone,
            smoothing = this[Keys.smoothing] ?: d.smoothing,
            response = this[Keys.response] ?: d.response,
            maxAngleDeg = this[Keys.maxAngle] ?: d.maxAngleDeg,
            invertSteering = this[Keys.invert] ?: d.invertSteering,
            vibration = this[Keys.vibration] ?: d.vibration,
            steeringAxis = this[Keys.axis]?.let { n -> SteeringAxis.entries.firstOrNull { it.name == n } }
                ?: d.steeringAxis,
            autoReconnect = this[Keys.autoReconnect] ?: d.autoReconnect,
            lastHostAddress = this[Keys.lastHost],
            bindings = ControlAction.entries.associateWith { action ->
                this[Keys.binding(action)]?.let { n -> GamepadInput.entries.firstOrNull { it.name == n } }
                    ?: d.bindingFor(action)
            },
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: AppSettings) {
        this[Keys.sensitivity] = s.sensitivity
        this[Keys.deadzone] = s.deadzone
        this[Keys.smoothing] = s.smoothing
        this[Keys.response] = s.response
        this[Keys.maxAngle] = s.maxAngleDeg
        this[Keys.invert] = s.invertSteering
        this[Keys.vibration] = s.vibration
        this[Keys.axis] = s.steeringAxis.name
        this[Keys.autoReconnect] = s.autoReconnect
        s.lastHostAddress?.let { this[Keys.lastHost] = it } ?: remove(Keys.lastHost)
        ControlAction.entries.forEach { this[Keys.binding(it)] = s.bindingFor(it).name }
    }
}
