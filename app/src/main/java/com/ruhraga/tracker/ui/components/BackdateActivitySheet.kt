package com.ruhraga.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruhraga.tracker.ui.state.BackdateActivityDraft
import com.ruhraga.tracker.ui.state.CardioMode
import com.ruhraga.tracker.ui.state.DailyMetricsCalculator
import com.ruhraga.tracker.ui.state.ExerciseCategory
import com.ruhraga.tracker.ui.theme.RuhRagaTextStyles
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackdateActivitySheet(
    draft: BackdateActivityDraft,
    onDismiss: () -> Unit,
    onSave: (BackdateActivityDraft) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormatted = draft.date.format(
        DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale("id", "ID"))
    )

    var prayers by remember(draft.date) { mutableStateOf(draft.prayers) }
    var sunnahItems by remember(draft.date) { mutableStateOf(draft.sunnahItems) }
    var tilawahCompleted by remember(draft.date) { mutableStateOf(draft.tilawahCompleted) }
    var workoutPlan by remember(draft.date) { mutableStateOf(draft.workoutPlan) }
    var selectedExercise by remember(draft.date) { mutableStateOf(draft.selectedExercise) }
    var currentExerciseReps by remember(draft.date) { mutableIntStateOf(draft.currentExerciseReps) }
    var cardioMode by remember(draft.date) { mutableStateOf(draft.cardioMode) }
    var cardioDurationMin by remember(draft.date) { mutableIntStateOf(draft.cardioDurationMin) }
    var cardioDistanceKm by remember(draft.date) { mutableFloatStateOf(draft.cardioDistanceKm) }

    val previewRuh = DailyMetricsCalculator.computeRuhPercent(
        completedPrayersCount = prayers.count { it.isCompleted },
        totalPrayersCount = prayers.size,
        tilawahCompleted = tilawahCompleted,
        completedSunnahCount = sunnahItems.count { it.isCompleted }
    )
    val previewRaga = DailyMetricsCalculator.computeRagaPercent(
        workoutPlan = workoutPlan,
        currentExerciseReps = currentExerciseReps,
        targetExerciseReps = selectedExercise.targetReps,
        cardioDurationMin = cardioDurationMin
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "CATAT / EDIT AKTIVITAS",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = dateFormatted,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PreviewScoreBadge("Ruh", "$previewRuh%", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                PreviewScoreBadge("Raga", "$previewRaga%", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                PreviewScoreBadge(
                    "Harmony",
                    "${(previewRuh + previewRaga) / 2}%",
                    MaterialTheme.colorScheme.onSurface,
                    Modifier.weight(1f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Spa,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Ibadah (Ruh)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    prayers.forEach { prayer ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        prayers = prayers.map {
                                            if (it.id == prayer.id) {
                                                val nextDone = !it.isCompleted
                                                it.copy(
                                                    isCompleted = nextDone,
                                                    isJamaah = if (nextDone) it.isJamaah else false
                                                )
                                            } else it
                                        }
                                    }
                            ) {
                                Checkbox(
                                    checked = prayer.isCompleted,
                                    onCheckedChange = { checked ->
                                        prayers = prayers.map {
                                            if (it.id == prayer.id) {
                                                it.copy(
                                                    isCompleted = checked,
                                                    isJamaah = if (checked) it.isJamaah else false
                                                )
                                            } else it
                                        }
                                    }
                                )
                                Text(
                                    text = com.ruhraga.tracker.prayer.PrayerAlarmPolicy.displayPrayerName(prayer.name, draft.date),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            FilterChip(
                                selected = prayer.isJamaah,
                                enabled = prayer.isCompleted,
                                onClick = {
                                    prayers = prayers.map {
                                        if (it.id == prayer.id) it.copy(isJamaah = !it.isJamaah) else it
                                    }
                                },
                                label = { Text("Jamaah", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Text(
                        text = "Sunnah",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sunnahItems.forEach { sunnah ->
                            FilterChip(
                                selected = sunnah.isCompleted,
                                onClick = {
                                    sunnahItems = sunnahItems.map {
                                        if (it.id == sunnah.id) it.copy(isCompleted = !it.isCompleted) else it
                                    }
                                },
                                label = { Text(sunnah.title, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tilawah Harian",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = tilawahCompleted,
                            onCheckedChange = { tilawahCompleted = it }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.FitnessCenter,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Olahraga (Raga)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (workoutPlan.isNotEmpty()) {
                        workoutPlan.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        workoutPlan = workoutPlan.map {
                                            if (it.id == item.id) it.copy(isCompletedToday = !it.isCompletedToday) else it
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.isCompletedToday,
                                    onCheckedChange = { checked ->
                                        workoutPlan = workoutPlan.map {
                                            if (it.id == item.id) it.copy(isCompletedToday = checked) else it
                                        }
                                    }
                                )
                                Text(
                                    text = "${item.name} (${item.sets}x${item.repsPerSet})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExerciseCategory.entries.forEach { exercise ->
                                FilterChip(
                                    selected = selectedExercise == exercise,
                                    onClick = { selectedExercise = exercise },
                                    label = { Text(exercise.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        StepperControlRow(
                            label = "Reps (${selectedExercise.label})",
                            valueText = "$currentExerciseReps",
                            onMinus = { currentExerciseReps = (currentExerciseReps - 5).coerceAtLeast(0) },
                            onPlus = { currentExerciseReps += 5 }
                        )
                    }

                    Text(
                        text = "Cardio",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CardioMode.entries.forEach { mode ->
                            FilterChip(
                                selected = cardioMode == mode,
                                onClick = { cardioMode = mode },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    StepperControlRow(
                        label = "Durasi Cardio (mnt)",
                        valueText = "${cardioDurationMin}m",
                        onMinus = { cardioDurationMin = (cardioDurationMin - 5).coerceAtLeast(0) },
                        onPlus = { cardioDurationMin += 5 }
                    )

                    StepperControlRow(
                        label = "Jarak (km)",
                        valueText = String.format(Locale.US, "%.1f km", cardioDistanceKm),
                        onMinus = { cardioDistanceKm = (cardioDistanceKm - 0.5f).coerceAtLeast(0f) },
                        onPlus = { cardioDistanceKm += 0.5f }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        onSave(
                            BackdateActivityDraft(
                                date = draft.date,
                                prayers = prayers,
                                sunnahItems = sunnahItems,
                                tilawahCompleted = tilawahCompleted,
                                workoutPlan = workoutPlan,
                                selectedExercise = selectedExercise,
                                currentExerciseReps = currentExerciseReps.coerceAtLeast(0),
                                cardioMode = cardioMode,
                                cardioDurationMin = cardioDurationMin.coerceAtLeast(0),
                                cardioDistanceKm = cardioDistanceKm.coerceAtLeast(0f)
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simpan")
                }
            }
        }
    }
}

@Composable
private fun PreviewScoreBadge(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 8.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = RuhRagaTextStyles.TabularBodyMd.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

@Composable
private fun StepperControlRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onMinus),
                contentAlignment = Alignment.Center
            ) {
                Text("-", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = valueText,
                style = RuhRagaTextStyles.TabularBodyMd.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onPlus),
                contentAlignment = Alignment.Center
            ) {
                Text("+", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
