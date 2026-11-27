package com.example.japatracker.ui.main

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.japatracker.data.CsvBackupManager
import com.example.japatracker.data.SessionRecord
import com.example.japatracker.data.TimerStatus
import com.example.japatracker.domain.JapaCalculator
import com.example.japatracker.service.AlarmSoundPlayer
import com.example.japatracker.service.AndroidTimerPlatformHooks
import com.example.japatracker.service.TimerCoordinator
import com.example.japatracker.widget.JapaWidgetProvider
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class DurationPreset(val label: String, val seconds: Int)

private val PRESETS = listOf(
    DurationPreset("1m", 60),
    DurationPreset("2m", 120),
    DurationPreset("2m 30s", 150),
    DurationPreset("3m", 180),
    DurationPreset("5m", 300),
    DurationPreset("7m", 420),
    DurationPreset("10m", 600)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(coordinator: TimerCoordinator) {
    val context = LocalContext.current
    val snapshot by coordinator.snapshot.collectAsState()
    val state = snapshot.timerState
    var remainingMs by remember(state.status, state.selectedDurationSec, state.remainingMs, state.targetEndWallMs) {
        mutableLongStateOf(coordinator.getRemainingMs())
    }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val sessions = coordinator.getAllSessions()
                val csv = CsvBackupManager.exportCsv(sessions)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
                statusMessage = "Exported ${sessions.size} sessions to CSV."
            }.onFailure {
                statusMessage = "Could not export CSV: ${it.localizedMessage ?: "unknown error"}"
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: ""
                val parsed = CsvBackupManager.parseCsv(text)
                val added = coordinator.importSessions(parsed)
                statusMessage = "Restored $added new sessions (${parsed.size - added} already present)."
            }.onFailure {
                statusMessage = "Could not import CSV: ${it.localizedMessage ?: "invalid file"}"
            }
        }
    }

    LaunchedEffect(state.status, state.targetEndWallMs) {
        if (state.status == TimerStatus.RUNNING) {
            while (true) {
                val currentRemaining = coordinator.getRemainingMs()
                remainingMs = currentRemaining
                if (currentRemaining <= 0L) {
                    coordinator.completeIfDue()
                    break
                }
                delay(200L)
            }
        } else {
            remainingMs = coordinator.getRemainingMs()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Japa Tracker",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "100% Offline • Private Local Storage",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (snapshot.lastCompletedReps != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Session complete! +${snapshot.lastCompletedReps} repetitions added.",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                AlarmSoundPlayer.stop(context)
                                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                                nm.cancel(AndroidTimerPlatformHooks.NOTIFICATION_COMPLETED_ID)
                                coordinator.clearCompletionBanner()
                            }) {
                                Text("Stop / OK")
                            }
                        }
                    }
                }
            }

            item {
                LifetimeProgressCard(
                    totalRepetitions = snapshot.totalRepetitions,
                    todayRepetitions = snapshot.todayRepetitions,
                    todaySessions = snapshot.todaySessionCount
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when (state.status) {
                                TimerStatus.IDLE -> "READY"
                                TimerStatus.RUNNING -> "CHANTING IN PROGRESS"
                                TimerStatus.PAUSED -> "PAUSED"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = JapaCalculator.formatMillis(remainingMs),
                            fontSize = 58.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "Estimated: +${state.estimatedRepetitions} repetitions (40/min)",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    AlarmSoundPlayer.stop(context)
                                    coordinator.toggleStartPauseResume()
                                },
                                modifier = Modifier
                                    .weight(1.6f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    text = when (state.status) {
                                        TimerStatus.IDLE -> "Start"
                                        TimerStatus.RUNNING -> "Pause"
                                        TimerStatus.PAUSED -> "Resume"
                                    },
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    AlarmSoundPlayer.stop(context)
                                    coordinator.reset()
                                },
                                enabled = state.status != TimerStatus.IDLE,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Reset", fontSize = 16.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Text(
                            text = if (state.status == TimerStatus.IDLE) {
                                "Select Duration"
                            } else {
                                "Reset timer to change duration"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PRESETS.forEach { preset ->
                                val selected = state.selectedDurationSec == preset.seconds
                                FilterChip(
                                    selected = selected,
                                    enabled = state.status == TimerStatus.IDLE,
                                    onClick = { coordinator.setDuration(preset.seconds) },
                                    label = { Text(preset.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(-30 to "-30s", -10 to "-10s", 10 to "+10s", 30 to "+30s").forEach { (delta, label) ->
                                OutlinedButton(
                                    onClick = {
                                        coordinator.setDuration(state.selectedDurationSec + delta)
                                    },
                                    enabled = state.status == TimerStatus.IDLE,
                                    contentPadding = ButtonDefaults.TextButtonContentPadding,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(label, fontSize = 12.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Radial alarm + vibration on completion",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Switch(
                                checked = state.soundEnabled,
                                onCheckedChange = { coordinator.setSoundEnabled(it) }
                            )
                        }
                    }
                }
            }

            item {
                HomeScreenWidgetCard(
                    onPinClick = {
                        val manager = AppWidgetManager.getInstance(context)
                        val provider = ComponentName(context, JapaWidgetProvider::class.java)
                        if (manager.isRequestPinAppWidgetSupported) {
                            val requested = manager.requestPinAppWidget(provider, null, null)
                            statusMessage = if (requested) {
                                "Confirm the prompt to place Japa Tracker on your home screen."
                            } else {
                                "Long-press your home screen → Widgets → Japa Tracker."
                            }
                        } else {
                            statusMessage = "Long-press your home screen → Widgets → Japa Tracker."
                        }
                    }
                )
            }

            item {
                OfflineBackupCard(
                    onExportClick = {
                        exportCsvLauncher.launch("japa_backup_${LocalDate.now()}.csv")
                    },
                    onImportClick = {
                        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*"))
                    }
                )
            }

            if (statusMessage != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = statusMessage ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { statusMessage = null }) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Recent Sessions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (snapshot.recentSessions.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = "No completed sessions yet. Start your first session to begin counting toward 600,000.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(snapshot.recentSessions, key = { it.sessionId }) { session ->
                    SessionHistoryRow(session)
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HomeScreenWidgetCard(onPinClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Home-Screen Widget",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Control timer & view X / 600,000 directly on your home screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onPinClick,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Add Widget")
            }
        }
    }
}

@Composable
private fun OfflineBackupCard(
    onExportClick: () -> Unit,
    onImportClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Offline Backup (CSV Spreadsheet)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Save a local .csv file (opens in Excel / Sheets) or restore sessions without internet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Export CSV")
                }
                OutlinedButton(
                    onClick = onImportClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Import CSV")
                }
            }
        }
    }
}

@Composable
private fun LifetimeProgressCard(
    totalRepetitions: Long,
    todayRepetitions: Long,
    todaySessions: Int
) {
    val target = JapaCalculator.LIFETIME_TARGET
    val fraction = (totalRepetitions.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    val percent = (totalRepetitions.toDouble() / target.toDouble()) * 100.0
    val remaining = (target - totalRepetitions).coerceAtLeast(0L)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Text(
                text = "Lifetime Progress",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${JapaCalculator.formatNumber(totalRepetitions)} / ${JapaCalculator.formatNumber(target)}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format("%.2f%% complete", percent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${JapaCalculator.formatNumber(remaining)} remaining",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Today: ${JapaCalculator.formatNumber(todayRepetitions)} reps",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$todaySessions ${if (todaySessions == 1) "session" else "sessions"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryRow(session: SessionRecord) {
    val formatter = remember {
        DateTimeFormatter.ofPattern("MMM d, hh:mm a").withZone(ZoneId.systemDefault())
    }
    val timeText = remember(session.completedAtEpochMs) {
        formatter.format(Instant.ofEpochMilli(session.completedAtEpochMs))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Duration: ${JapaCalculator.formatSeconds(session.durationSeconds)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = Color(0xFF2E2414),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = "+${session.repetitions} reps",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}
