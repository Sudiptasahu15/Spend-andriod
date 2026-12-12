package `in`.spend.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.spend.app.data.Expense
import `in`.spend.app.data.SpendState
import `in`.spend.app.data.Store
import `in`.spend.app.data.inMonth
import `in`.spend.app.data.inr
import `in`.spend.app.data.total
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Home), MONTH("Month", Icons.Filled.DateRange),
    TIPS("Tips", Icons.Filled.Star), SETTINGS("Settings", Icons.Filled.Settings)
}

@Composable
fun SpendApp(store: Store) {
    val state by store.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun deleteWithUndo(e: Expense) {
        store.delete(e.id)
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val r = snack.showSnackbar("Deleted ${inr(e.amount)} · ${e.category}", actionLabel = "Undo", withDismissAction = true)
            if (r == SnackbarResult.ActionPerformed) store.upsert(e)
        }
    }
    fun edit(e: Expense) { editing = e; tab = Tab.TODAY }

    Scaffold(
        topBar = { Header(state) { tab = Tab.SETTINGS } },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) }, label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Yellow, selectedIconColor = Ink),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                Tab.TODAY -> TodayScreen(state, editing,
                    onSave = { e, isEdit ->
                        store.upsert(e); editing = null
                        scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(if (isEdit) "Saved" else "Added ${inr(e.amount)} · ${e.category}") }
                    },
                    onCancelEdit = { editing = null }, onEdit = ::edit, onDelete = ::deleteWithUndo)
                Tab.MONTH -> MonthScreen(state, onEdit = ::edit, onDelete = ::deleteWithUndo)
                Tab.TIPS -> TipsScreen(state)
                Tab.SETTINGS -> SettingsScreen(state, store)
            }
        }
    }
}

@Composable
private fun Header(state: SpendState, onSetBudget: () -> Unit) {
    val today = LocalDate.now()
    val ym = YearMonth.from(today)
    val todayTotal = state.expenses.filter { it.date == today }.total()
    val month = state.expenses.inMonth(ym).total()
    Column(
        Modifier.fillMaxWidth()
            .background(Yellow)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
            Text("Spend", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1.2f)) {
                    Text("Spent today", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(inr(todayTotal), color = Ink, style = MaterialTheme.typography.headlineLarge)
                }
                Column(Modifier.weight(1f)) {
                    Text("${ym.month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH)} so far", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(inr(month), color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (state.budget > 0) {
                val days = ym.lengthOfMonth()
                val left = state.budget - month
                val daysLeft = days - today.dayOfMonth + 1
                LinearProgressIndicator(
                    progress = { (month / state.budget).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp)),
                    color = Ink, trackColor = Ink.copy(alpha = 0.15f), strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (left <= 0) "Over budget by ${inr(-left)} (budget ${inr(state.budget.toDouble())})"
                    else "${inr(left)} left · about ${inr(left / daysLeft)} a day for $daysLeft day${if (daysLeft > 1) "s" else ""}",
                    color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("No monthly budget yet.", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = onSetBudget) { Text("Set one", color = Ink, fontWeight = FontWeight.ExtraBold) }
                }
            }
    }
}
