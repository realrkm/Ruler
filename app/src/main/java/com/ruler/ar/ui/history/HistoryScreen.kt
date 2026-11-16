package com.ruler.ar.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruler.ar.data.export.ExportFormat
import com.ruler.ar.domain.format.UnitFormatter
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.MeasurementSession
import com.ruler.ar.domain.model.UnitSystem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    var unitSystem by remember { mutableStateOf(UnitSystem.METRIC) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Saved Measurements") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = {
                            unitSystem = if (unitSystem == UnitSystem.METRIC) {
                                UnitSystem.IMPERIAL
                            } else {
                                UnitSystem.METRIC
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(unitSystem.shortLabel)
                    }
                }
            )
        }
    ) { padding ->
        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No saved measurements yet.",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sessions, key = { it.id }) { session ->
                    SessionCard(
                        session = session,
                        unitSystem = unitSystem,
                        onExport = { format -> viewModel.exportAndShare(session, format, unitSystem) },
                        onDelete = { viewModel.deleteSession(session.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: MeasurementSession,
    unitSystem: UnitSystem,
    onExport: (ExportFormat) -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(session.createdAtMillis) {
        SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US).format(Date(session.createdAtMillis))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${session.mode.label} • $dateStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val summary = when (session.mode) {
                MeasurementMode.TAPE -> "Total: ${UnitFormatter.formatLength(session.totalLengthMeters, unitSystem)}"
                MeasurementMode.AREA -> "Area: ${UnitFormatter.formatArea(session.areaSqMeters, unitSystem)} • Perimeter: ${
                    UnitFormatter.formatLength(session.totalLengthMeters, unitSystem)
                }"
                MeasurementMode.HEIGHT -> "Height: ${UnitFormatter.formatLength(session.heightMeters, unitSystem)}"
                MeasurementMode.RECTANGLE -> "${UnitFormatter.formatLength(session.rectWidthMeters, unitSystem)} × ${
                    UnitFormatter.formatLength(session.rectHeightMeters, unitSystem)
                }"
                MeasurementMode.LEVEL -> "AR Level Log"
            }

            Text(
                text = summary,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onExport(ExportFormat.PNG) }) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Text(" PNG")
                }
                OutlinedButton(onClick = { onExport(ExportFormat.PDF) }) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Text(" PDF")
                }
                OutlinedButton(onClick = { onExport(ExportFormat.JSON) }) {
                    Text("JSON")
                }
            }
        }
    }
}
