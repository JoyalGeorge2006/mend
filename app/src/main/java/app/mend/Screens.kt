package app.mend

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun AppBar(title: String, subtitle: String?, actions: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        actions()
    }
}

@Composable
fun FoodChip(food: Food) {
    val before = food == Food.BEFORE
    val bg = if (before) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (before) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(Logic.foodText(food), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

@Composable
fun TickButton(done: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(44.dp)
            .background(if (done) scheme.primary else Color.Transparent, CircleShape)
            .border(1.6.dp, if (done) scheme.primary else scheme.outlineVariant, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (done) {
            Icon(Icons.Rounded.Check, contentDescription = "Taken", tint = scheme.onPrimary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun WaveDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(50))
    )
}

@Composable
fun MendBottomBar(current: Route, onSelect: (Route) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        NavigationBarItem(
            selected = current is Route.Today,
            onClick = { onSelect(Route.Today) },
            icon = { Icon(Icons.Rounded.Today, contentDescription = null) },
            label = { Text("Today") }
        )
        NavigationBarItem(
            selected = current is Route.Medicines,
            onClick = { onSelect(Route.Medicines) },
            icon = { Icon(Icons.Rounded.Medication, contentDescription = null) },
            label = { Text("Medicines") }
        )
        NavigationBarItem(
            selected = current is Route.History,
            onClick = { onSelect(Route.History) },
            icon = { Icon(Icons.Rounded.History, contentDescription = null) },
            label = { Text("History") }
        )
    }
}

/** Shown when exact alarms or notifications are off, so a dose never fails silently. */
@Composable
fun PermissionBanner(store: Store) {
    val context = LocalContext.current
    val exactOk = Alarms.canScheduleExact(context)
    val notifOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    if (exactOk && notifOk) return
    val text = when {
        !exactOk && !notifOk -> "Alarms and notifications are off, so reminders cannot reach you."
        !exactOk -> "Alarms and reminders is off, so reminders may run late."
        else -> "Notifications are off, so reminders stay silent."
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(
                text,
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                if (!exactOk) context.startActivity(Alarms.exactAlarmSettingsIntent(context))
                else {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    context.startActivity(intent)
                }
            }) { Text("Fix") }
        }
    }
}

@Composable
fun TodayScreen(
    store: Store,
    version: Int,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit,
    onOpenMedicine: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    onAdd: () -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val now = LocalDateTime.now()
    val today = now.toLocalDate()
    @Suppress("UNUSED_EXPRESSION") version

    val meds = store.meds().associateBy { it.id }
    val rows = store.dosesOn(today)
        .filter { meds.containsKey(it.medId) }
        .map { it to store.effective(it, now) }
        .sortedWith(compareBy({ it.first.minutes }, { meds[it.first.medId]?.name ?: "" }))

    val pending = rows.filter { it.second == DoseStatus.PENDING }
    val taken = rows.count { it.second == DoseStatus.TAKEN }
    val total = rows.size
    val nextMinutes = pending.firstOrNull()?.first?.minutes
    val dueNow = pending.filter { it.first.minutes == nextMinutes }
    val yesterday = today.minusDays(1)
    val yRows = store.dosesBetween(yesterday, yesterday).map { it to store.effective(it, now) }

    Column(modifier = modifier.fillMaxSize()) {
        AppBar("Today", Logic.longDate(today)) {
            IconButton(onClick = onAdd) { Icon(Icons.Rounded.Add, contentDescription = "Add medicine") }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            PermissionBanner(store)

            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    if (dueNow.isEmpty()) {
                        Text(
                            "All done for today",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            if (total == 0) "No doses scheduled today." else "$taken of $total doses taken. Next dose tomorrow morning.",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Due now",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                Logic.formatTime(nextMinutes ?: 0),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Text(
                            if (dueNow.size == 1) "One dose" else doseWord(dueNow.size) + " doses",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.5).sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        dueNow.forEach { (dose, _) ->
                            val med = meds[dose.medId] ?: return@forEach
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .border(1.6.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.5f), CircleShape)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    med.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                FoodChip(med.food)
                            }
                        }
                        Button(
                            onClick = {
                                val at = LocalDateTime.now()
                                dueNow.forEach { (dose, _) ->
                                    store.setStatus(dose.id, DoseStatus.TAKEN, at)
                                    Notifier.clear(context, dose.id)
                                    Alarms.cancel(context, dose.id)
                                }
                                onChanged()
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Mark all taken")
                        }
                        TextButton(
                            onClick = {
                                val until = LocalDateTime.now().plusMinutes(store.snoozeMinutes.toLong())
                                dueNow.forEach { (dose, _) ->
                                    store.setSnooze(dose.id, until)
                                    Notifier.clear(context, dose.id)
                                    store.dose(dose.id)?.let { Alarms.schedule(context, it) }
                                }
                                onChanged()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Snooze " + store.snoozeMinutes + " min")
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            WaveDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    Logic.progressText(taken, total),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (pending.isEmpty()) "Nothing left" else "Next " + Logic.formatTime(nextMinutes ?: 0),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else taken.toFloat() / total },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            val sections = rows.groupBy { sectionFor(it.first.minutes) }
            listOf("Morning", "Afternoon", "Evening", "Night").forEach { section ->
                val items = sections[section] ?: return@forEach
                Text(
                    section.uppercase(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEach { (dose, status) ->
                        val med = meds[dose.medId] ?: return@forEach
                        DoseRow(
                            name = med.name,
                            food = med.food,
                            minutes = dose.minutes,
                            status = status,
                            at = dose.at,
                            snoozeMinutes = store.snoozeMinutes,
                            onOpen = { onOpenMedicine(med.id) },
                            onSkip = {
                                store.setStatus(dose.id, DoseStatus.SKIPPED, LocalDateTime.now())
                                Notifier.clear(context, dose.id)
                                Alarms.cancel(context, dose.id)
                                onChanged()
                            },
                            onSnooze = {
                                store.setSnooze(dose.id, LocalDateTime.now().plusMinutes(store.snoozeMinutes.toLong()))
                                Notifier.clear(context, dose.id)
                                store.dose(dose.id)?.let { Alarms.schedule(context, it) }
                                onChanged()
                            },
                            onTick = {
                                if (status == DoseStatus.TAKEN) {
                                    store.setStatus(dose.id, DoseStatus.PENDING, null)
                                } else {
                                    store.setStatus(dose.id, DoseStatus.TAKEN, LocalDateTime.now())
                                    Notifier.clear(context, dose.id)
                                    Alarms.cancel(context, dose.id)
                                }
                                onChanged()
                            }
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp).clickable(onClick = onOpenHistory),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Yesterday", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        val yTaken = yRows.count { it.second == DoseStatus.TAKEN }
                        val yMissed = yRows.count { it.second == DoseStatus.MISSED }
                        Text(
                            if (yRows.isEmpty()) "No doses recorded"
                            else "$yTaken of ${yRows.size} taken" + if (yMissed > 0) " · $yMissed missed" else "",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

fun doseWord(n: Int): String = when (n) {
    1 -> "One"
    2 -> "Two"
    3 -> "Three"
    4 -> "Four"
    5 -> "Five"
    else -> n.toString()
}

fun sectionFor(minutes: Int): String {
    val hour = minutes / 60
    return when {
        hour < 12 -> "Morning"
        hour < 17 -> "Afternoon"
        hour < 21 -> "Evening"
        else -> "Night"
    }
}

@Composable
fun DoseRow(
    name: String,
    food: Food,
    minutes: Int,
    status: DoseStatus,
    at: LocalDateTime?,
    snoozeMinutes: Int,
    onOpen: () -> Unit,
    onSkip: () -> Unit,
    onSnooze: () -> Unit,
    onTick: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh)
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
                Row(modifier = Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    FoodChip(food)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (status) {
                            DoseStatus.TAKEN -> Logic.formatTime(minutes) + " · taken " + (at?.let { Logic.formatClock(it) } ?: "")
                            DoseStatus.MISSED -> Logic.formatTime(minutes) + " · missed"
                            DoseStatus.SKIPPED -> Logic.formatTime(minutes) + " · skipped"
                            DoseStatus.PENDING -> Logic.formatTime(minutes)
                        },
                        fontSize = 12.5.sp,
                        color = if (status == DoseStatus.MISSED) scheme.error else scheme.onSurfaceVariant
                    )
                }
            }
            TickButton(done = status == DoseStatus.TAKEN, onClick = onTick)
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More for " + name)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Mark taken") }, onClick = { menu = false; onTick() })
                    DropdownMenuItem(text = { Text("Mark skipped") }, onClick = { menu = false; onSkip() })
                    DropdownMenuItem(text = { Text("Snooze " + snoozeMinutes + " min") }, onClick = { menu = false; onSnooze() })
                }
            }
        }
    }
}
