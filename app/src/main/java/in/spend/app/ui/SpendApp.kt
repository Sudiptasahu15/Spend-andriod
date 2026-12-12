package `in`.spend.app.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.spend.app.data.Expense
import `in`.spend.app.data.SmsReader
import `in`.spend.app.data.SmsTxn
import `in`.spend.app.data.SpendState
import `in`.spend.app.data.Store
import `in`.spend.app.data.inMonth
import `in`.spend.app.data.inr
import `in`.spend.app.data.total
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Home), MONTH("Month", Icons.Filled.DateRange),
    TIPS("Tips", Icons.Filled.Star), SETTINGS("Settings", Icons.Filled.Settings)
}

@Composable
fun SpendApp(store: Store, resumeTick: Int) {
    val state by store.state.collectAsState()
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("spend", Context.MODE_PRIVATE) }
    var smsAllowed by remember { mutableStateOf(SmsReader.hasPermission(ctx)) }
    var smsIntroHidden by remember { mutableStateOf(prefs.getBoolean("smsIntroHidden", false)) }
    var found by remember { mutableStateOf<List<SmsTxn>>(emptyList()) }
    var showReview by remember { mutableStateOf(false) }
    var openAfterScan by remember { mutableStateOf(false) }
    var scanTick by remember { mutableIntStateOf(0) }
    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        smsAllowed = ok
        if (ok) { openAfterScan = true; scanTick++ }
    }
    LaunchedEffect(resumeTick, scanTick) {
        smsAllowed = SmsReader.hasPermission(ctx)
        found = if (smsAllowed) withContext(Dispatchers.IO) { SmsReader.findNew(ctx, store.state.value) } else emptyList()
        val wasManual = openAfterScan
        openAfterScan = false
        if (wasManual && found.isNotEmpty()) showReview = true
        else if (wasManual && smsAllowed) snack.showSnackbar("No new spends found in your SMS")
    }
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var editing by remember { mutableStateOf<Expense?>(null) }

    fun deleteWithUndo(e: Expense) {
        store.delete(e.id)
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val r = snack.showSnackbar("Deleted ${inr(e.amount)} · ${e.category}", actionLabel = "Undo", withDismissAction = true)
            if (r == SnackbarResult.ActionPerformed) store.upsert(e)
        }
    }
    fun edit(e: Expense) { editing = e; tab = Tab.TODAY }
    fun checkSms() { if (smsAllowed) { openAfterScan = true; scanTick++ } else askSms.launch(Manifest.permission.READ_SMS) }

    if (showReview && found.isNotEmpty()) {
        SmsReviewDialog(found,
            onDone = { add, skip ->
                store.importSms(add, skip); found = emptyList(); showReview = false
                scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(if (add.isEmpty()) "Skipped" else "Added ${add.size} from SMS · ${inr(add.sumOf { it.amount })}") }
            },
            onLater = { showReview = false })
    }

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
                    onCancelEdit = { editing = null }, onEdit = ::edit, onDelete = ::deleteWithUndo,
                    top = {
                        SmsBanner(smsAllowed, smsIntroHidden, found.size,
                            onAllow = { askSms.launch(Manifest.permission.READ_SMS) },
                            onHide = { smsIntroHidden = true; prefs.edit().putBoolean("smsIntroHidden", true).apply() },
                            onReview = { showReview = true })
                    })
                Tab.MONTH -> MonthScreen(state, onEdit = ::edit, onDelete = ::deleteWithUndo)
                Tab.TIPS -> TipsScreen(state)
                Tab.SETTINGS -> SettingsScreen(state, store, smsAllowed, found.size, onCheckSms = ::checkSms)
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

@Composable
private fun SmsBanner(allowed: Boolean, introHidden: Boolean, count: Int, onAllow: () -> Unit, onHide: () -> Unit, onReview: () -> Unit) {
    if (allowed && count == 0) return
    if (!allowed && introHidden) return
    Column(
        Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(14.dp)
    ) {
        if (allowed) {
            Text("$count new spend${if (count == 1) "" else "s"} in your SMS", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text("From your bank and UPI messages. Check them before they're added.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            androidx.compose.material3.Button(onClick = onReview, modifier = Modifier.padding(top = 8.dp)) { Text("Review", fontWeight = FontWeight.Bold) }
        } else {
            Text("Add spends from bank SMS automatically", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text("Spend can read your bank and UPI debit messages on this phone and suggest them as expenses. You confirm each one. Nothing leaves your phone.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            Row(Modifier.padding(top = 8.dp)) {
                androidx.compose.material3.Button(onClick = onAllow) { Text("Allow SMS access", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onHide) { Text("No thanks") }
            }
        }
    }
}
