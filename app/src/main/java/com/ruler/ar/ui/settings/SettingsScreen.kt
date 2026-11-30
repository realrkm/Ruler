package com.ruler.ar.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ruler.ar.data.preferences.UserPreferencesRepository
import com.ruler.ar.domain.model.BeamColorPreset
import com.ruler.ar.domain.model.InchFractionPrecision
import com.ruler.ar.domain.model.LengthUnit
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.VolumeUnit
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerTextPrimary
import com.ruler.ar.ui.theme.RulerTextSecondary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: UserPreferencesRepository
) : ViewModel() {
    val settings: StateFlow<UserSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettings()
    )

    fun setLengthUnit(u: LengthUnit) = viewModelScope.launch { prefs.setLengthUnit(u) }
    fun setInchPrecision(p: InchFractionPrecision) = viewModelScope.launch { prefs.setInchPrecision(p) }
    fun setVolumeUnit(v: VolumeUnit) = viewModelScope.launch { prefs.setVolumeUnit(v) }
    fun setBeamColor(c: BeamColorPreset) = viewModelScope.launch { prefs.setBeamColor(c) }
    fun setZoomLoupe(enabled: Boolean) = viewModelScope.launch { prefs.setZoomLoupeEnabled(enabled) }
    fun setRulerTicks(enabled: Boolean) = viewModelScope.launch { prefs.setShowRulerTicks(enabled) }
    fun setHaptics(enabled: Boolean) = viewModelScope.launch { prefs.setHapticsEnabled(enabled) }
    fun setAutoPinSteady(enabled: Boolean) = viewModelScope.launch { prefs.setAutoPinSteadyHold(enabled) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = RulerObsidian,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = RulerObsidian,
                    titleContentColor = RulerTextPrimary,
                    navigationIconContentColor = RulerTextPrimary
                ),
                title = { Text("Units & Studio Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Linear & Area Units
            item {
                SettingsGroupCard("Linear & Area Unit") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LengthUnit.entries.forEach { unit ->
                            val sel = settings.lengthUnit == unit
                            FilterChip(
                                selected = sel,
                                onClick = { viewModel.setLengthUnit(unit) },
                                label = { Text(unit.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }

            // 2. Imperial Fractional Precision
            item {
                SettingsGroupCard("Imperial Inch Precision") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InchFractionPrecision.entries.forEach { prec ->
                            FilterChip(
                                selected = settings.inchPrecision == prec,
                                onClick = { viewModel.setInchPrecision(prec) },
                                label = { Text(prec.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }

            // 3. 3D Volume Units
            item {
                SettingsGroupCard("3D Volume Unit") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VolumeUnit.entries.forEach { vu ->
                            FilterChip(
                                selected = settings.volumeUnit == vu,
                                onClick = { viewModel.setVolumeUnit(vu) },
                                label = { Text(vu.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }

            // 4. Measurement Beam Color
            item {
                SettingsGroupCard("3D Tape & Beam Color") {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        BeamColorPreset.entries.forEach { preset ->
                            val isSel = settings.beamColor == preset
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.hex.toInt()))
                                    .border(
                                        width = if (isSel) 3.dp else 1.dp,
                                        color = if (isSel) Color.White else RulerGlassBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { viewModel.setBeamColor(preset) }
                            )
                        }
                    }
                }
            }

            // 5. Precision HUD & Tactile Toggles
            item {
                SettingsGroupCard("Zero-Tap Auto-Scan & HUD") {
                    ToggleRow(
                        title = "Auto-Pin on Steady Hold",
                        subtitle = "Automatically pin detected 3D objects to the scene when holding steady for 1.5s",
                        checked = settings.autoPinSteadyHold,
                        onCheckedChange = viewModel::setAutoPinSteady
                    )
                    ToggleRow(
                        title = "Tape Graduation Tick Marks",
                        subtitle = "Render physical mm/cm/inch tick marks along AR beams",
                        checked = settings.showRulerTicks,
                        onCheckedChange = viewModel::setRulerTicks
                    )
                    ToggleRow(
                        title = "Corner Precision Zoom Loupe",
                        subtitle = "Show magnified aiming reticle while placing or dragging pins",
                        checked = settings.zoomLoupeEnabled,
                        onCheckedChange = viewModel::setZoomLoupe
                    )
                    ToggleRow(
                        title = "Magnetic Snap Haptics",
                        subtitle = "Tactile vibration when locking onto vertices, 90° corners, or level",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = viewModel::setHaptics
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = RulerGlassSurface,
        border = BorderStroke(1.dp, RulerGlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = RulerTextSecondary, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
