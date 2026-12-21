package app.mend

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.LocalDateTime

sealed interface Route {
    data object Today : Route
    data object Medicines : Route
    data object History : Route
    data object Settings : Route
    data object Setup : Route
    data class Detail(val medId: Long) : Route
    data class Editor(val medId: Long?) : Route
}

val RouteSaver: Saver<Route, String> = Saver(
    save = { route ->
        when (route) {
            is Route.Today -> "today"
            is Route.Medicines -> "medicines"
            is Route.History -> "history"
            is Route.Settings -> "settings"
            is Route.Setup -> "setup"
            is Route.Detail -> "detail:" + route.medId
            is Route.Editor -> "editor:" + (route.medId ?: -1L)
        }
    },
    restore = { value ->
        when {
            value == "today" -> Route.Today
            value == "medicines" -> Route.Medicines
            value == "history" -> Route.History
            value == "settings" -> Route.Settings
            value == "setup" -> Route.Setup
            value.startsWith("detail:") -> Route.Detail(value.removePrefix("detail:").toLong())
            value.startsWith("editor:") -> Route.Editor(value.removePrefix("editor:").toLong().takeIf { it > 0 })
            else -> Route.Today
        }
    }
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannel(this)
        enableEdgeToEdge()
        setContent {
            MendTheme { MendApp() }
        }
    }

    override fun onResume() {
        super.onResume()
        Alarms.resync(this)
    }
}

@Composable
fun MendApp() {
    val context = LocalContext.current
    val store = remember { Store.of(context) }
    var version by remember { mutableIntStateOf(0) }
    var route by rememberSaveable(stateSaver = RouteSaver) { mutableStateOf<Route>(Route.Today) }

    val refresh: () -> Unit = {
        Alarms.resync(context)
        version++
    }

    LaunchedEffect(Unit) {
        Alarms.resync(context)
        version++
    }

    @Suppress("UNUSED_EXPRESSION") version

    if (!store.setupDone || route is Route.Setup) {
        SetupScreen(
            store = store,
            onDone = {
                store.setupDone = true
                route = Route.Today
                refresh()
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (route is Route.Today || route is Route.Medicines || route is Route.History) {
                MendBottomBar(
                    current = route,
                    onSelect = { route = it }
                )
            }
        }
    ) { padding ->
        val content = Modifier.padding(padding)
        when (val r = route) {
            is Route.Today -> TodayScreen(
                store = store,
                version = version,
                modifier = content,
                onOpenSettings = { route = Route.Settings },
                onOpenMedicine = { route = Route.Detail(it) },
                onOpenHistory = { route = Route.History },
                onAdd = { route = Route.Editor(null) },
                onChanged = refresh
            )
            is Route.Medicines -> MedicinesScreen(
                store = store,
                version = version,
                modifier = content,
                onOpen = { route = Route.Detail(it) },
                onAdd = { route = Route.Editor(null) }
            )
            is Route.History -> HistoryScreen(
                store = store,
                version = version,
                modifier = content
            )
            is Route.Settings -> SettingsScreen(
                store = store,
                modifier = content,
                onBack = { route = Route.Today },
                onOpenSetup = { route = Route.Setup },
                onChanged = refresh
            )
            is Route.Detail -> MedicineDetailScreen(
                store = store,
                medId = r.medId,
                version = version,
                modifier = content,
                onBack = { route = Route.Medicines },
                onEdit = { route = Route.Editor(r.medId) },
                onChanged = refresh
            )
            is Route.Editor -> MedicineEditorScreen(
                store = store,
                medId = r.medId,
                modifier = content,
                onDone = {
                    route = if (r.medId == null) Route.Medicines else Route.Detail(r.medId)
                    refresh()
                },
                onCancel = { route = if (r.medId == null) Route.Medicines else Route.Detail(r.medId) }
            )
            is Route.Setup -> SetupScreen(
                store = store,
                onDone = {
                    store.setupDone = true
                    route = Route.Today
                    refresh()
                }
            )
        }
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
