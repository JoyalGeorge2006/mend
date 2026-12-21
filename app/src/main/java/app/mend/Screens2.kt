package app.mend

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun MedicinesScreen(
    store: Store,
    version: Int,
    modifier: Modifier = Modifier,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION") version
    val active = store.meds()
    val stopped = store.meds(includeStopped = true).filter { !it.active }
    Column(modifier = modifier.fillMaxSize()) {
        AppBar("Medicines", if (active.isEmpty()) "Nothing yet" else "${active.size} on your list") {
            IconButton(onClick = onAdd) { Icon(Icons.Rounded.Add, contentDescription = "Add medicine") }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        ) {
            active.forEach { med ->
                MedCard(med) { onOpen(med.id) }
                Spacer(Modifier.height(10.dp))
            }
            if (active.isEmpty()) {
                Text(
                    "Add a medicine to start reminders.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            if (stopped.isNotEmpty()) {
                Text(
                    "STOPPED",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp)
                )
                stopped.forEach { med ->
                    MedCard(med, muted = true) { onOpen(med.id) }
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun MedCard(med: Med, muted: Boolean = false, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (muted) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(med.name, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
                Text(
                    med.perDayText + " · " + med.timesText,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (muted) {
                    Text("Stopped", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                } else {
                    Box(modifier = Modifier.padding(top = 8.dp)) { FoodChip(med.food) }
                }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MedicineDetailScreen(
    store: Store,
    medId: Long,
    version: Int,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onChanged: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION") version
    val context = LocalContext.current
    val med = store.med(medId)
    var confirmStop by remember { mutableStateOf(false) }
    if (med == null) {
        Column(modifier = modifier.fillMaxSize().padding(20.dp)) {
            Text("This medicine is no longer here.", fontSize = 15.sp)
            TextButton(onClick = onBack) { Text("Back") }
        }
        return
    }
    val history = store.dosesBetween(LocalDate.now().minusDays(30), LocalDate.now())
        .filter { it.medId == medId }
        .map { it to store.effective(it) }
        .take(12)

    Column(modifier = modifier.fillMaxSize()) {
        AppBar(med.name, if (med.active) med.perDayText + " · " + Logic.foodText(med.food) else "Stopped") {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    med.times.sortedBy { it.minutes }.forEach { t ->
                        Row(modifier = Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(Logic.formatTime(t.minutes), fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(Logic.foodText(med.food), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Text(
                "RECENT DOSES",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp)
            )
            if (history.isEmpty()) {
                Text("No doses recorded yet.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            history.forEach { (dose, status) ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (status) {
                            DoseStatus.TAKEN -> "Taken"
                            DoseStatus.MISSED -> "Missed"
                            DoseStatus.SKIPPED -> "Skipped"
                            DoseStatus.PENDING -> "Due"
                        },
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (status == DoseStatus.MISSED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        Logic.dayLabel(dose.date, LocalDate.now()) + " · " + Logic.formatTime(dose.minutes),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        dose.at?.let { Logic.formatClock(it) } ?: "",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit") }
                if (med.active) {
                    TextButton(onClick = { confirmStop = true }, modifier = Modifier.weight(1f)) {
                        Text("Stop", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    TextButton(onClick = { store.resumeMed(med.id); onChanged() }, modifier = Modifier.weight(1f)) {
                        Text("Start again")
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Stop " + med.name + "?", fontSize = 22.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text("This cancels both its reminders and takes it off Today. Your dose history stays.") },
            confirmButton = {
                Button(
                    onClick = {
                        store.stopMed(med.id)
                        confirmStop = false
                        onChanged()
                        onBack()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Stop reminders") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep it") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicineEditorScreen(
    store: Store,
    medId: Long?,
    modifier: Modifier = Modifier,
    onDone: () -> Unit,
    onCancel: () -> Unit
) {
    val existing = medId?.let { store.med(it) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var food by remember { mutableStateOf(existing?.food ?: Food.AFTER) }
    val times = remember { mutableStateListOf<Int>().apply { addAll(existing?.times?.map { it.minutes } ?: listOf(480)) } }
    var picking by remember { mutableStateOf(false) }
    var editingMinute by remember { mutableStateOf<Int?>(null) }
    var pickerHour by remember { mutableIntStateOf(8) }
    var pickerMinute by remember { mutableIntStateOf(0) }
    val canSave = name.trim().isNotEmpty() && times.isNotEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        AppBar(if (existing == null) "Add medicine" else "Edit medicine", null) {
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, contentDescription = "Cancel") }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Medicine name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                "FOOD",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Food.BEFORE, Food.AFTER, Food.NONE).forEach { option ->
                    FilterChip(
                        selected = food == option,
                        onClick = { food = option },
                        label = { Text(Logic.foodText(option)) }
                    )
                }
            }

            Text(
                "TIMES",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp)
            )
            times.sorted().forEach { minute ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            Logic.formatTime(minute),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    pickerHour = minute / 60
                                    pickerMinute = minute % 60
                                    editingMinute = minute
                                    picking = true
                                }
                        )
                        if (times.size > 1) {
                            IconButton(onClick = { times.remove(minute) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove time")
                            }
                        }
                    }
                }
            }
            TextButton(onClick = {
                pickerHour = 8
                pickerMinute = 0
                editingMinute = null
                picking = true
            }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add another time")
            }

            Button(
                onClick = {
                    val minutes = times.distinct().sorted()
                    if (existing == null) store.addMed(name.trim(), food, minutes)
                    else store.updateMed(existing.id, name.trim(), food, minutes)
                    Alarms.resync(store.appContext)
                    onDone()
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
            ) { Text(if (existing == null) "Save medicine" else "Save changes") }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (picking) {
        val state = rememberTimePickerState(initialHour = pickerHour, initialMinute = pickerMinute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Reminder time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val minute = state.hour * 60 + state.minute
                    val editing = editingMinute
                    if (editing != null && times.contains(editing)) {
                        times[times.indexOf(editing)] = minute
                    } else if (!times.contains(minute)) {
                        times.add(minute)
                    }
                    editingMinute = null
                    picking = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun HistoryScreen(store: Store, version: Int, modifier: Modifier = Modifier) {
    @Suppress("UNUSED_EXPRESSION") version
    val today = LocalDate.now()
    val from = today.minusDays(29)
    val all = store.dosesBetween(from, today).map { it to store.effective(it) }
    val meds = store.meds(includeStopped = true).associateBy { it.id }
    val byDate = all.groupBy { it.first.date }.toSortedMap(compareByDescending { it })

    Column(modifier = modifier.fillMaxSize()) {
        AppBar("History", "Last 30 days")
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (byDate.isEmpty()) {
                Text("Nothing recorded yet.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            byDate.forEach { (date, rows) ->
                val taken = rows.count { it.second == DoseStatus.TAKEN }
                val missed = rows.count { it.second == DoseStatus.MISSED }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Logic.dayLabel(date, today),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "$taken of ${rows.size} taken" + if (missed > 0) " · $missed missed" else "",
                        fontSize = 12.5.sp,
                        color = if (missed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                rows.sortedBy { it.first.minutes }.forEach { (dose, status) ->
                    val med = meds[dose.medId]
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    when (status) {
                                        DoseStatus.TAKEN -> MaterialTheme.colorScheme.primary
                                        DoseStatus.MISSED -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    },
                                    CircleShape
                                )
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(med?.name ?: "Medicine", fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                        Text(
                            when (status) {
                                DoseStatus.TAKEN -> "Taken " + (dose.at?.let { Logic.formatClock(it) } ?: Logic.formatTime(dose.minutes))
                                DoseStatus.MISSED -> "Missed"
                                DoseStatus.SKIPPED -> "Skipped"
                                DoseStatus.PENDING -> "Due " + Logic.formatTime(dose.minutes)
                            },
                            fontSize = 12.5.sp,
                            color = when (status) {
                                DoseStatus.MISSED -> MaterialTheme.colorScheme.error
                                DoseStatus.TAKEN -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
fun SettingsScreen(
    store: Store,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onOpenSetup: () -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    var snooze by remember { mutableIntStateOf(store.snoozeMinutes) }
    Column(modifier = modifier.fillMaxSize()) {
        AppBar("Settings", null) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(
                "SNOOZE LENGTH",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30, 60).forEach { option ->
                    FilterChip(
                        selected = snooze == option,
                        onClick = {
                            snooze = option
                            store.snoozeMinutes = option
                            onChanged()
                        },
                        label = { Text("$option min") }
                    )
                }
            }

            Text(
                "PERMISSIONS",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 26.dp, bottom = 8.dp, start = 4.dp)
            )
            PermissionRow(
                title = "Notifications",
                detail = "One alert for each dose, with Taken and Snooze.",
                allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                onOpen = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    context.startActivity(intent)
                }
            )
            Spacer(Modifier.height(10.dp))
            PermissionRow(
                title = "Alarms & reminders",
                detail = "Lets a dose fire at the exact minute, even in deep sleep.",
                allowed = Alarms.canScheduleExact(context),
                onOpen = { context.startActivity(Alarms.exactAlarmSettingsIntent(context)) }
            )

            Text(
                "ABOUT",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 26.dp, bottom = 8.dp, start = 4.dp)
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Mend 1.0", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "No account, no ads, no internet. Every dose stays on this phone.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            TextButton(onClick = onOpenSetup, modifier = Modifier.padding(top = 8.dp)) {
                Text("How reminders work")
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
fun PermissionRow(title: String, detail: String, allowed: Boolean, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (allowed) Icons.Rounded.Check else Icons.Rounded.Notifications,
                contentDescription = null,
                tint = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                Text(detail, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
            if (allowed) {
                Text("Allowed", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
            } else {
                TextButton(onClick = onOpen) { Text("Allow") }
            }
        }
    }
}

@Composable
fun SetupScreen(store: Store, onDone: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") refresh
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh++
    }
    val notifAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(56.dp))
        Text("Mend", fontSize = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp)
        Text(
            "Three medicines are ready from your prescription. Two things to switch on so a dose never slips past.",
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp)
        )

        Spacer(Modifier.height(28.dp))
        PermissionRow(
            title = "Notifications",
            detail = "One alert for each dose, with Taken and Snooze on the lock screen.",
            allowed = notifAllowed,
            onOpen = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !store.notificationsAsked) {
                    store.notificationsAsked = true
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    context.startActivity(intent)
                }
            }
        )
        Spacer(Modifier.height(10.dp))
        PermissionRow(
            title = "Alarms & reminders",
            detail = "Lets a dose fire at the exact minute, even when the phone is asleep.",
            allowed = Alarms.canScheduleExact(context),
            onOpen = { context.startActivity(Alarms.exactAlarmSettingsIntent(context)) }
        )

        Spacer(Modifier.height(28.dp))
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text(if (notifAllowed && Alarms.canScheduleExact(context)) "Start" else "Continue anyway")
        }
        Text(
            "You can change either one later in Settings. Nothing leaves this phone.",
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp, bottom = 40.dp)
        )
    }
}
