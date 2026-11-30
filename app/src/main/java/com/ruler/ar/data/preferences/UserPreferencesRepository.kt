package com.ruler.ar.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ruler.ar.domain.model.BeamColorPreset
import com.ruler.ar.domain.model.InchFractionPrecision
import com.ruler.ar.domain.model.LengthUnit
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.VolumeUnit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.rulerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ruler_user_preferences"
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val LENGTH_UNIT = stringPreferencesKey("length_unit")
        val INCH_PRECISION = stringPreferencesKey("inch_precision")
        val VOLUME_UNIT = stringPreferencesKey("volume_unit")
        val BEAM_COLOR = stringPreferencesKey("beam_color")
        val SCREEN_DPI_SCALE = floatPreferencesKey("screen_dpi_scale")
        val CAMERA_EYE_HEIGHT_M = floatPreferencesKey("camera_eye_height_m")
        val ZOOM_LOUPE_ENABLED = booleanPreferencesKey("zoom_loupe_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SHOW_RULER_TICKS = booleanPreferencesKey("show_ruler_ticks")
        val AUTO_PIN_STEADY = booleanPreferencesKey("auto_pin_steady")
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
    }

    val settingsFlow: Flow<UserSettings> = context.rulerDataStore.data.map { prefs ->
        UserSettings(
            lengthUnit = prefs[Keys.LENGTH_UNIT]
                ?.let { runCatching { LengthUnit.valueOf(it) }.getOrNull() }
                ?: LengthUnit.M,
            inchPrecision = prefs[Keys.INCH_PRECISION]
                ?.let { runCatching { InchFractionPrecision.valueOf(it) }.getOrNull() }
                ?: InchFractionPrecision.SIXTEENTH,
            volumeUnit = prefs[Keys.VOLUME_UNIT]
                ?.let { runCatching { VolumeUnit.valueOf(it) }.getOrNull() }
                ?: VolumeUnit.CUBIC_METER,
            beamColor = prefs[Keys.BEAM_COLOR]
                ?.let { runCatching { BeamColorPreset.valueOf(it) }.getOrNull() }
                ?: BeamColorPreset.YELLOW,
            screenDpiScaleFactor = prefs[Keys.SCREEN_DPI_SCALE] ?: 1.0f,
            cameraEyeHeightMeters = prefs[Keys.CAMERA_EYE_HEIGHT_M] ?: 1.50f,
            zoomLoupeEnabled = prefs[Keys.ZOOM_LOUPE_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            showRulerTicks = prefs[Keys.SHOW_RULER_TICKS] ?: true,
            autoPinSteadyHold = prefs[Keys.AUTO_PIN_STEADY] ?: false
        )
    }

    val activeProjectIdFlow: Flow<String?> = context.rulerDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_PROJECT_ID]
    }

    suspend fun setLengthUnit(unit: LengthUnit) {
        context.rulerDataStore.edit { it[Keys.LENGTH_UNIT] = unit.name }
    }

    suspend fun cycleQuickLengthUnit() {
        context.rulerDataStore.edit { prefs ->
            val current = prefs[Keys.LENGTH_UNIT]
                ?.let { runCatching { LengthUnit.valueOf(it) }.getOrNull() }
                ?: LengthUnit.CM
            val quickCycle = listOf(
                LengthUnit.CM,
                LengthUnit.M,
                LengthUnit.MM,
                LengthUnit.FEET_INCHES,
                LengthUnit.INCH
            )
            val idx = quickCycle.indexOf(current)
            val next = if (idx >= 0) quickCycle[(idx + 1) % quickCycle.size] else LengthUnit.CM
            prefs[Keys.LENGTH_UNIT] = next.name
        }
    }

    suspend fun setInchPrecision(precision: InchFractionPrecision) {
        context.rulerDataStore.edit { it[Keys.INCH_PRECISION] = precision.name }
    }

    suspend fun setVolumeUnit(unit: VolumeUnit) {
        context.rulerDataStore.edit { it[Keys.VOLUME_UNIT] = unit.name }
    }

    suspend fun setBeamColor(color: BeamColorPreset) {
        context.rulerDataStore.edit { it[Keys.BEAM_COLOR] = color.name }
    }

    suspend fun setScreenDpiScaleFactor(scaleFactor: Float) {
        context.rulerDataStore.edit {
            it[Keys.SCREEN_DPI_SCALE] = scaleFactor.coerceIn(0.65f, 1.50f)
        }
    }

    suspend fun setCameraEyeHeightMeters(heightMeters: Float) {
        context.rulerDataStore.edit {
            it[Keys.CAMERA_EYE_HEIGHT_M] = heightMeters.coerceIn(0.30f, 2.50f)
        }
    }

    suspend fun setZoomLoupeEnabled(enabled: Boolean) {
        context.rulerDataStore.edit { it[Keys.ZOOM_LOUPE_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.rulerDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setShowRulerTicks(enabled: Boolean) {
        context.rulerDataStore.edit { it[Keys.SHOW_RULER_TICKS] = enabled }
    }

    suspend fun setAutoPinSteadyHold(enabled: Boolean) {
        context.rulerDataStore.edit { it[Keys.AUTO_PIN_STEADY] = enabled }
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.rulerDataStore.edit { it[Keys.ACTIVE_PROJECT_ID] = projectId }
    }
}
