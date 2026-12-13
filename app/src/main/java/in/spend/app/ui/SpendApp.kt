package `in`.spend.app.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.spend.app.data.Bill
import `in`.spend.app.data.BillParser
import `in`.spend.app.data.Expense
import `in`.spend.app.data.SmsReader
import `in`.spend.app.data.SmsTxn
import `in`.spend.app.data.Store
import `in`.spend.app.data.inr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Home", Icons.Rounded.Home), MONTH("Month", Icons.Rounded.CalendarMonth),
    TIPS("Insights", Icons.Rounded.Insights), SETTINGS("Settings", Icons.Rounded.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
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
    var bills by remember { mutableStateOf<List<Bill>>(emptyList()) }
    var showReview by remember { mutableStateOf(false) }
    var openAfterScan by remember { mutableStateOf(false) }
    var scanTick by remember { mutableIntStateOf(0) }
    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        smsAllowed = ok
        if (ok) { openAfterScan = true; scanTick++ }
    }
    LaunchedEffect(resumeTick, scanTick) {
        smsAllowed = SmsReader.hasPermission(ctx)
        val sc = if (smsAllowed) withContext(Dispatchers.IO) { SmsReader.scan(ctx, store.state.value) } else SmsReader.Scan()
        found = sc.found
        bills = sc.bills
        store.applyScan(sc.skip, sc.dropExisting, sc.autopay, sc.invalid, sc.unskip, sc.redate, sc.renote)
        if (sc.redate.isNotEmpty()) snack.showSnackbar("Moved ${sc.redate.size} late SMS entr${if (sc.redate.size == 1) "y" else "ies"} to the date the payment was made")
        if (sc.invalid.isNotEmpty()) snack.showSnackbar("Removed ${sc.invalid.size} ad or advance-notice SMS that weren't real spends")
        val wasManual = openAfterScan
        openAfterScan = false
        if (wasManual && found.isNotEmpty()) showReview = true
        else if (wasManual && smsAllowed) snack.showSnackbar("No new spends found in your SMS")
    }
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    var adding by remember { mutableStateOf(false) }

    fun deleteWithUndo(e: Expense) {
        store.delete(e.id)
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val r = snack.showSnackbar("Deleted ${inr(e.amount)} · ${e.category}", actionLabel = "Undo", withDismissAction = true)
            if (r == SnackbarResult.ActionPerformed) store.upsert(e)
        }
    }
    fun edit(e: Expense) { editing = e }
    fun checkSms() { if (smsAllowed) { openAfterScan = true; scanTick++ } else askSms.launch(Manifest.permission.READ_SMS) }

    if (showReview && found.isNotEmpty()) {
        SmsReviewDialog(found,
            onDone = { add, skip, learned ->
                store.importSms(add, skip, learned); found = emptyList(); showReview = false
                scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(if (add.isEmpty()) "Skipped" else "Added ${add.size} from SMS · ${inr(add.sumOf { it.amount })}") }
            },
            onLater = { showReview = false })
    }
    if (adding || editing != null) {
        ExpenseSheet(state, editing,
            onSave = { e, isEdit ->
                val old = state.expenses.firstOrNull { it.id == e.id }
                val alsoN = if (old != null && old.category != e.category) store.samePayeeCount(e, e.category) else 0
                store.upsert(e); editing = null; adding = false
                val msg = when {
                    alsoN > 0 -> "Saved · also moved $alsoN other ${e.note.trim()} entr${if (alsoN == 1) "y" else "ies"} to ${e.category}"
                    isEdit -> "Saved"
                    else -> "Added ${inr(e.amount)} · ${e.category}"
                }
                scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(msg) }
            },
            onDismiss = { editing = null; adding = false })
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButton = {
            if (tab == Tab.TODAY || tab == Tab.MONTH) {
                ExtendedFloatingActionButton(
                    onClick = { adding = true },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Add expense", fontWeight = FontWeight.SemiBold) },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) }, label = { Text(t.label, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                Tab.TODAY -> TodayScreen(state, onBudget = { tab = Tab.SETTINGS }, onEdit = ::edit, onDelete = ::deleteWithUndo,
                    bills = BillParser.upcoming(bills, state.paidBills),
                    onBillPaid = { b ->
                        store.setBillPaid(b.smsId, true)
                        scope.launch {
                            snack.currentSnackbarData?.dismiss()
                            if (snack.showSnackbar("Marked ${b.title} paid", actionLabel = "Undo", withDismissAction = true) == SnackbarResult.ActionPerformed)
                                store.setBillPaid(b.smsId, false)
                        }
                    },
                    banner = {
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
private fun SmsBanner(allowed: Boolean, introHidden: Boolean, count: Int, onAllow: () -> Unit, onHide: () -> Unit, onReview: () -> Unit) {
    if (allowed && count == 0) return
    if (!allowed && introHidden) return
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Sms, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (allowed) "$count new spend${if (count == 1) "" else "s"} in your SMS" else "Add spends from bank SMS",
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    if (allowed) "Check them before they're added." else "Bank, card and UPI messages become expenses after you confirm. Nothing leaves your phone.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                )
            }
        }
        Row(Modifier.padding(top = 10.dp)) {
            if (allowed) {
                Button(onClick = onReview, shape = RoundedCornerShape(12.dp)) { Text("Review") }
            } else {
                Button(onClick = onAllow, shape = RoundedCornerShape(12.dp)) { Text("Allow SMS access") }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onHide) { Text("Not now") }
            }
        }
    }
}
