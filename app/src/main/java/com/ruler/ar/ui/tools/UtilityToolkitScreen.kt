package com.ruler.ar.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.ArCoreApk
import com.ruler.ar.domain.model.UtilityTool
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerTextPrimary
import com.ruler.ar.ui.theme.RulerTextSecondary
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UtilityToolkitScreen(
    initialTool: UtilityTool,
    onReturnToArStudio: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: ToolkitHubViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var arSupported by remember { mutableStateOf(false) }

    LaunchedEffect(initialTool) {
        viewModel.selectUtilityTool(initialTool)
    }

    LaunchedEffect(Unit) {
        var avail = ArCoreApk.getInstance().checkAvailability(context)
        if (avail.isTransient) {
            delay(250)
            avail = ArCoreApk.getInstance().checkAvailability(context)
        }
        arSupported = avail.isSupported
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    Scaffold(
        containerColor = RulerObsidian,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = RulerObsidian,
                        titleContentColor = RulerTextPrimary
                    ),
                    title = {
                        Text(
                            text = uiState.activeTool.label,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        if (arSupported) {
                            Surface(
                                onClick = onReturnToArStudio,
                                shape = RoundedCornerShape(18.dp),
                                color = RulerCyan.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, RulerCyan),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.ViewInAr, contentDescription = null, tint = RulerCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("3D AR", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Surface(
                            onClick = viewModel::cycleQuickUnit,
                            shape = RoundedCornerShape(18.dp),
                            color = RulerGlassSurface,
                            border = BorderStroke(1.dp, RulerOrange.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = uiState.settings.lengthUnit.symbol,
                                color = RulerOrange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        IconButton(onClick = onOpenProjects) {
                            Icon(Icons.Default.FolderOpen, contentDescription = "Projects", tint = Color.White)
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
                        }
                    }
                )

                // 5-Tool Utility Switcher Strip
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(UtilityTool.entries) { tool ->
                        val selected = tool == uiState.activeTool
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectUtilityTool(tool) },
                            label = {
                                Text(
                                    tool.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = RulerGlassSurface,
                                labelColor = RulerTextSecondary,
                                selectedContainerColor = RulerOrange.copy(alpha = 0.28f),
                                selectedLabelColor = Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = RulerGlassBorder,
                                selectedBorderColor = RulerOrange
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            when (uiState.activeTool) {
                UtilityTool.AUTO_CAMERA_OBJECT -> CameraAutoObjectContent(
                    autoScanner = viewModel.autoScanner,
                    settings = uiState.settings,
                    levelReading = uiState.levelReading,
                    onSaveScene = { title, type, items ->
                        viewModel.saveUtilityScene(title, type, items)
                    }
                )
                UtilityTool.ON_SCREEN_RULER -> OnScreenRulerContent(
                    settings = uiState.settings,
                    onSaveCalibration = viewModel::saveDpiCalibration
                )
                UtilityTool.PHOTO_RULER -> PhotoRulerContent(
                    settings = uiState.settings,
                    onSaveScene = { title, type, items, photoPath, refScale ->
                        viewModel.saveUtilityScene(title, type, items, photoPath, refScale)
                    }
                )
                UtilityTool.BUBBLE_LEVEL -> BubbleLevelContent(
                    levelReading = uiState.levelReading,
                    isHoldLocked = uiState.isLevelHoldLocked,
                    onToggleHold = viewModel::toggleLevelHold,
                    onTareZero = viewModel::tareSpiritLevel,
                    onResetTare = viewModel::resetSpiritLevelTare
                )
                UtilityTool.PROTRACTOR -> ProtractorContent()
                UtilityTool.IMU_TRIG -> ImuTrigRangefinderContent(
                    settings = uiState.settings,
                    levelReading = uiState.levelReading,
                    onEyeHeightChanged = viewModel::setCameraEyeHeight,
                    onSaveScene = { title, type, items ->
                        viewModel.saveUtilityScene(title, type, items)
                    }
                )
            }
        }
    }
}
