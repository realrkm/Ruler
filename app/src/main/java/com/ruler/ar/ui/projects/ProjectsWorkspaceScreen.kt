package com.ruler.ar.ui.projects

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruler.ar.data.export.ProExportFormat
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerRed
import com.ruler.ar.ui.theme.RulerSlateSurface
import com.ruler.ar.ui.theme.RulerTextPrimary
import com.ruler.ar.ui.theme.RulerTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsWorkspaceScreen(
    onBack: () -> Unit,
    onLoadSceneInStudio: (String) -> Unit,
    viewModel: ProjectsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showNewFolderModal by remember { mutableStateOf(false) }
    var folderNameInput by remember { mutableStateOf("") }
    var folderNotesInput by remember { mutableStateOf("") }

    var renamingScene by remember { mutableStateOf<SavedScene?>(null) }
    var renameInput by remember { mutableStateOf("") }

    Scaffold(
        containerColor = RulerObsidian,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = RulerObsidian,
                    titleContentColor = RulerTextPrimary,
                    navigationIconContentColor = RulerTextPrimary
                ),
                title = {
                    Column {
                        Text("Projects & Saved Plans", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("${uiState.projects.size} folders • ${uiState.scenes.size} scenes", fontSize = 12.sp, color = RulerTextSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            folderNameInput = ""
                            folderNotesInput = ""
                            showNewFolderModal = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RulerOrange),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Folder", fontSize = 12.sp)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            // Project Folder Filter Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = uiState.selectedProjectId == null,
                        onClick = { viewModel.selectProjectFilter(null) },
                        label = { Text("All Projects") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
                items(uiState.projects, key = { it.id }) { proj ->
                    val sel = uiState.selectedProjectId == proj.id
                    FilterChip(
                        selected = sel,
                        onClick = { viewModel.selectProjectFilter(proj.id) },
                        label = { Text("${proj.name} (${proj.sceneCount})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            if (uiState.scenes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No saved scenes in this project yet. Measure lines, 3D volumes, room floor plans, or photos and tap Save.",
                        color = RulerTextSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.scenes, key = { it.id }) { scene ->
                        SavedSceneCard(
                            scene = scene,
                            settings = uiState.settings,
                            onLoadInStudio = { onLoadSceneInStudio(scene.id) },
                            onRename = {
                                renamingScene = scene
                                renameInput = scene.title
                            },
                            onDelete = { viewModel.deleteScene(scene.id) },
                            onExport = { fmt -> viewModel.exportAndShare(scene, fmt) }
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderModal) {
        AlertDialog(
            onDismissRequest = { showNewFolderModal = false },
            containerColor = RulerGlassSurface,
            title = { Text("Create Project Folder", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = folderNameInput,
                        onValueChange = { folderNameInput = it },
                        label = { Text("Folder Name (e.g., Kitchen Remodel)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = folderNotesInput,
                        onValueChange = { folderNotesInput = it },
                        label = { Text("Client / Notes (optional)") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createProject(folderNameInput, folderNotesInput)
                        showNewFolderModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderModal = false }) {
                    Text("Cancel", color = RulerTextSecondary)
                }
            }
        )
    }

    if (renamingScene != null) {
        AlertDialog(
            onDismissRequest = { renamingScene = null },
            containerColor = RulerGlassSurface,
            title = { Text("Rename Scene", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Title") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        renamingScene?.let { viewModel.renameScene(it, renameInput) }
                        renamingScene = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingScene = null }) {
                    Text("Cancel", color = RulerTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SavedSceneCard(
    scene: SavedScene,
    settings: com.ruler.ar.domain.model.UserSettings,
    onLoadInStudio: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onExport: (ProExportFormat) -> Unit
) {
    val thumbPath = scene.snapshotPath ?: scene.sourcePhotoPath
    val bitmap by produceState<ImageBitmap?>(initialValue = null, thumbPath) {
        value = if (thumbPath != null) {
            withContext(Dispatchers.IO) {
                val f = File(thumbPath)
                if (f.exists()) BitmapFactory.decodeFile(thumbPath)?.asImageBitmap() else null
            }
        } else null
    }
    val dateStr = remember(scene.createdAtMillis) {
        SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US).format(Date(scene.createdAtMillis))
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = RulerGlassSurface,
        border = BorderStroke(1.dp, RulerGlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(scene.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("${scene.sourceType.label} • $dateStr", color = RulerCyan, fontSize = 11.sp)
                }
                Row {
                    IconButton(onClick = onRename) {
                        Icon(Icons.Default.Edit, contentDescription = "Rename", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = RulerRed, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = "Snapshot",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }

            // Itemized summary rows
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                scene.items.take(5).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.label, color = RulerTextSecondary, fontSize = 12.sp)
                        Text(
                            ProUnitFormatter.summarizeItem(item, settings),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (scene.items.size > 5) {
                    Text("+ ${scene.items.size - 5} more items", color = RulerOrange, fontSize = 11.sp)
                }
            }

            // Open in Studio + 5 Pro Export Buttons (PDF, PNG, DXF, CSV, JSON)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onLoadInStudio,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.ViewInAr, contentDescription = null, tint = RulerEmerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open", color = Color.White, fontSize = 12.sp)
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ProExportFormat.entries) { fmt ->
                        Surface(
                            onClick = { onExport(fmt) },
                            shape = RoundedCornerShape(10.dp),
                            color = RulerSlateSurface,
                            border = BorderStroke(1.dp, if (fmt == ProExportFormat.DXF) RulerOrange else RulerGlassBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = RulerCyan, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(fmt.extension.uppercase(Locale.US), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
