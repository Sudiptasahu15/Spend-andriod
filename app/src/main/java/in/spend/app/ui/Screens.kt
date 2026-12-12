package `in`.spend.app.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.spend.app.data.CATEGORIES
import `in`.spend.app.data.Expense
import `in`.spend.app.data.PAY_MODES
import `in`.spend.app.data.SpendState
import `in`.spend.app.data.Store
import `in`.spend.app.data.SmsReader
import `in`.spend.app.data.Tone
import `in`.spend.app.data.buildTips
import `in`.spend.app.data.byCategory
import `in`.spend.app.data.categoryColor
import `in`.spend.app.data.inMonth
import `in`.spend.app.data.inr
import `in`.spend.app.data.spends
import `in`.spend.app.data.counts
import `in`.spend.app.data.CREDIT
import `in`.spend.app.data.total
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private fun monthName(ym: YearMonth) = ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.year
private val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val pagePad = PaddingValues(horizontal = 16.dp, vertical = 16.dp)

private fun List<Expense>.newestFirst() = sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt })

@Composable
private fun SectionTitle(t: String, top: Int = 20) =
    Text(t, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = top.dp, bottom = 8.dp))

/* ------------------------------ Today ------------------------------ */

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: SpendState, editing: Expense?,
    onSave: (Expense, Boolean) -> Unit, onCancelEdit: () -> Unit,
    onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit,
    top: @Composable () -> Unit = {},
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Food") }
    var note by rememberSaveable { mutableStateOf("") }
    var dateStr by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var mode by rememberSaveable { mutableStateOf("UPI") }
    var tag by rememberSaveable { mutableStateOf("") }
    var showDate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    LaunchedEffect(editing?.id) {
        editing?.let {
            amount = if (it.amount % 1.0 == 0.0) it.amount.toLong().toString() else it.amount.toString()
            category = it.category; note = it.note; dateStr = it.date.toString(); mode = it.mode; tag = it.tag
        }
    }
    fun reset() { amount = ""; note = ""; tag = ""; dateStr = LocalDate.now().toString() }

    val today = LocalDate.now()
    val todays = state.expenses.filter { it.date == today }.newestFirst()
    val week = state.expenses.filter { it.date < today && it.date >= today.minusDays(6) }.newestFirst()

    LazyColumn(contentPadding = pagePad) {
        item { top() }
        item {
            SectionTitle(if (editing != null) "Edit expense" else "Add expense", top = 0)
            OutlinedTextField(
                value = amount,
                onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' }.take(10); error = false },
                prefix = { Text("₹ ", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold) },
                placeholder = { Text("0", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold) },
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = error, singleLine = true,
                supportingText = if (error) { { Text("Enter an amount above zero") } } else null,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CATEGORIES.forEach { (c, col) ->
                    FilterChip(
                        selected = category == c, onClick = { category = c },
                        label = { Text(c) },
                        leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(col))) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it.take(120) },
                placeholder = { Text("Note (e.g. Swiggy dinner, auto to office)") },
                singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val d = LocalDate.parse(dateStr)
                OutlinedButton(onClick = { showDate = true }, shape = RoundedCornerShape(12.dp)) {
                    Text(if (d == today) "Today" else d.format(dayFmt))
                }
                Spacer(Modifier.width(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    PAY_MODES.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                    }
                }
            }
            if (mode == CREDIT || tag.isNotBlank()) {
                OutlinedTextField(
                    value = tag, onValueChange = { tag = it.take(40) },
                    label = { Text(if (mode == CREDIT) "Which card? (tag)" else "Tag") },
                    placeholder = { Text("e.g. HDFC Regalia") },
                    supportingText = editing?.cardId?.let { cid -> { Text("Renames $cid on every entry") } },
                    singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                )
                val known = state.expenses.map { it.tag }.filter { it.isNotBlank() && it != tag }.distinct().take(6)
                if (known.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    known.forEach { t -> FilterChip(selected = false, onClick = { tag = t }, label = { Text(t) }) }
                }
            }
            Row(Modifier.padding(top = 10.dp)) {
                Button(
                    onClick = {
                        val a = amount.toDoubleOrNull()
                        if (a == null || a <= 0) { error = true; return@Button }
                        val e = (editing ?: Expense(amount = a, category = category, note = "", date = today, mode = mode))
                            .copy(amount = (a * 100).roundToInt() / 100.0, category = category, note = note.trim(), date = LocalDate.parse(dateStr), mode = mode, tag = tag.trim())
                        onSave(e, editing != null); reset()
                    },
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    val a = amount.toDoubleOrNull()
                    Text(
                        when { editing != null -> "Save changes"; a != null && a > 0 -> "Add ${inr(a)}"; else -> "Add expense" },
                        fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                    )
                }
                if (editing != null) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { reset(); onCancelEdit() }, modifier = Modifier.height(52.dp), shape = RoundedCornerShape(12.dp)) { Text("Cancel") }
                }
            }
        }
        item { SectionTitle("Today · ${inr(todays.total())}") }
        expenseRows(todays, showDate = false, empty = "Nothing spent today yet.", onEdit, onDelete)
        item { SectionTitle("Earlier this week") }
        expenseRows(week, showDate = true, empty = "No entries in the last 6 days.", onEdit, onDelete)
    }

    if (showDate) {
        val ps = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.parse(dateStr).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    ps.selectedDateMillis?.let { dateStr = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = ps) }
    }
}

private fun LazyListScope.expenseRows(
    list: List<Expense>, showDate: Boolean, empty: String,
    onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit,
) {
    if (list.isEmpty()) item { Text(empty, color = Muted, modifier = Modifier.padding(vertical = 8.dp)) }
    items(list, key = { it.id + showDate }) { e -> ExpenseRow(e, showDate, onEdit, onDelete) }
}

@Composable
private fun ExpenseRow(e: Expense, showDate: Boolean, onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (open) ExpenseDetail(e, onDismiss = { open = false }, onEdit = { open = false; onEdit(e) })
    Column {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(categoryColor(e.category))),
                contentAlignment = Alignment.Center,
            ) { Text(e.category.take(2), color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (e.counts()) e.category else e.category + " · not counted", fontWeight = FontWeight.Bold)
                val sub = listOfNotNull(e.note.ifBlank { null }, if (showDate) e.date.format(dayFmt) else null, e.mode).joinToString(" · ")
                Text(sub, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (e.mode == CREDIT || e.tag.isNotBlank()) TagPill(if (e.mode == CREDIT) "Credit card" + (if (e.tag.isNotBlank()) " · " + e.tag else "") else e.tag, credit = e.mode == CREDIT)
            }
            Text(inr(e.amount), fontWeight = FontWeight.ExtraBold, color = if (e.counts()) Color.Unspecified else Muted)
            IconButton(onClick = { onEdit(e) }) { Icon(Icons.Filled.Edit, "Edit", tint = Muted) }
            IconButton(onClick = { onDelete(e) }) { Icon(Icons.Filled.Delete, "Delete", tint = Muted) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

/* ------------------------------ Month ------------------------------ */

@Composable
fun MonthScreen(state: SpendState, onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit) {
    val now = YearMonth.now()
    var ymStr by rememberSaveable { mutableStateOf(now.toString()) }
    val ym = YearMonth.parse(ymStr)
    val isCurrent = ym == now
    val days = ym.lengthOfMonth()
    val upto = if (isCurrent) LocalDate.now().dayOfMonth else days
    val prev = ym.minusMonths(1)
    val mon = state.expenses.inMonth(ym)
    val prevSame = state.expenses.inMonth(prev, minOf(upto, prev.lengthOfMonth()))
    val tot = mon.total()
    val pt = prevSame.total()
    val change = if (pt > 0) ((tot - pt) / pt * 100) else null

    LazyColumn(contentPadding = pagePad) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { ymStr = ym.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                Text(monthName(ym), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { ymStr = ym.plusMonths(1).toString() }, enabled = !isCurrent) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Kpi(inr(tot), if (isCurrent) "Spent so far" else "Total spent", highlight = true, modifier = Modifier.weight(1f))
                Kpi(inr(tot / upto), "Average a day", modifier = Modifier.weight(1f))
                Kpi(
                    change?.let { (if (it > 0) "+" else "") + it.roundToInt() + "%" } ?: "—",
                    "vs ${prev.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} same days",
                    valueColor = change?.let { if (it > 0) Bad else Good }, modifier = Modifier.weight(1f),
                )
            }
            Text("Spending by day", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            DayChart(mon, ym, upto)
            Text("By category", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp))
            Text("Change is compared with the same days of the previous month.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            val bc = mon.byCategory().entries.sortedByDescending { it.value }
            val pc = prevSame.byCategory()
            if (bc.isEmpty()) Text("No expenses this month.", color = Muted)
            val max = bc.firstOrNull()?.value ?: 1.0
            bc.forEach { (c, v) -> CategoryRow(c, v, tot, max, pc[c] ?: 0.0) }
            val cc = mon.filter { it.mode == CREDIT && it.counts() }
            if (cc.isNotEmpty()) {
                SectionTitle("On credit cards · ${inr(cc.total())}")
                cc.groupBy { it.tag.ifBlank { "No tag yet" } }.mapValues { it.value.total() }.entries.sortedByDescending { it.value }.forEach { (t, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TagPill(t, credit = true)
                        Spacer(Modifier.weight(1f))
                        Text(inr(v), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            SectionTitle("All expenses")
        }
        expenseRows(mon.newestFirst(), showDate = true, empty = "Nothing recorded.", onEdit, onDelete)
    }
}

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier = Modifier, highlight: Boolean = false, valueColor: Color? = null) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(if (highlight) Yellow else MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = valueColor ?: if (highlight) Ink else MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, fontSize = 12.sp, color = if (highlight) Ink.copy(alpha = .75f) else Muted, lineHeight = 15.sp)
    }
}

@Composable
private fun DayChart(mon: List<Expense>, ym: YearMonth, upto: Int) {
    val days = ym.lengthOfMonth()
    val per = DoubleArray(days).also { a -> mon.spends().forEach { a[it.date.dayOfMonth - 1] += it.amount } }
    val max = (per.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (days - 1)) / days
        for (i in 0 until days) {
            val h = (per[i] / max * size.height).toFloat().coerceAtLeast(if (i < upto) 1.5f else 0f)
            val color = when { i + 1 > upto -> faint; i + 1 == upto && ym == YearMonth.now() -> Yellow; else -> ink }
            drawRoundRect(color, Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(3f, 3f))
        }
        drawLine(faint, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text("1", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.weight(1f)); Text("${(days + 1) / 2}", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.weight(1f)); Text("$days", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun CategoryRow(c: String, v: Double, tot: Double, max: Double, prev: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(96.dp)) {
            Text(c, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("${(v / tot * 100).roundToInt()}%", fontSize = 12.sp, color = Muted)
        }
        Box(Modifier.weight(1f).height(14.dp)) {
            Box(
                Modifier.fillMaxWidth((v / max).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp)).background(Color(categoryColor(c)))
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(inr(v), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            if (prev > 0) {
                val d = ((v - prev) / prev * 100).roundToInt()
                Text((if (d > 0) "+" else "") + "$d%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (d > 0) Bad else Good)
            } else Text("new", fontSize = 12.sp, color = Muted)
        }
    }
}

/* ------------------------------ Tips ------------------------------ */

@Composable
fun TipsScreen(state: SpendState) {
    val tips = remember(state) { buildTips(state.expenses, state.budget) }
    LazyColumn(contentPadding = pagePad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionTitle("Suggestions", top = 0) }
        items(tips) { t ->
            val edge = when (t.tone) { Tone.WARN -> Bad; Tone.GOOD -> Good; Tone.INFO -> Yellow }
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(Modifier.width(6.dp).fillMaxHeight().background(edge))
                Column(Modifier.padding(14.dp)) {
                    Text(t.title, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text(t.body, color = Muted, fontSize = 15.sp)
                }
            }
        }
        item {
            Text(
                "Suggestions come from simple rules on your own entries: budget pace, month-on-month changes and small spends. Everything stays on this phone.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/* ------------------------------ Settings ------------------------------ */

@Composable
fun SettingsScreen(state: SpendState, store: Store, smsAllowed: Boolean, smsFound: Int, onCheckSms: () -> Unit) {
    val ctx = LocalContext.current
    var budget by rememberSaveable { mutableStateOf(if (state.budget > 0) state.budget.toString() else "") }
    var saved by remember { mutableStateOf<String?>(null) }
    var owner by rememberSaveable { mutableStateOf(state.ownerName) }
    var ownerSaved by remember { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = pagePad) {
        item {
            SectionTitle("Settings", top = 0)
            Text("Monthly budget", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = budget, onValueChange = { budget = it.filter(Char::isDigit).take(9); saved = null },
                prefix = { Text("₹ ") }, placeholder = { Text("e.g. 30000") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Button(
                onClick = {
                    val b = budget.toLongOrNull() ?: 0
                    store.setBudget(b)
                    saved = if (b > 0) "Budget saved: ${inr(b.toDouble())} a month." else "Budget removed."
                },
                colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Ink),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
            ) { Text("Save budget", fontWeight = FontWeight.ExtraBold) }
            saved?.let { Text(it, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }

            Text("Your name", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 28.dp))
            Text(
                "Money sent to your own name, credit card bill payments (like CRED) and anything marked Self transfer or Card bill is listed but not counted as spending.",
                color = Muted, fontSize = 14.sp,
            )
            OutlinedTextField(
                value = owner, onValueChange = { owner = it.take(60); ownerSaved = null },
                placeholder = { Text("As it appears in bank SMS, e.g. Sudipta Sahu") }, singleLine = true,
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            OutlinedButton(
                onClick = {
                    store.setOwnerName(owner)
                    ownerSaved = if (owner.isBlank()) "Name removed." else "Saved. Transfers to ${owner.trim()} no longer count as spending."
                },
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
            ) { Text("Save name") }
            ownerSaved?.let { Text(it, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }

            Text("Import from SMS", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 28.dp))
            Text(
                if (smsAllowed) "On. Spend checks your bank and UPI debit messages each time you open it, from the start of last month, and asks you before adding anything." +
                    (if (smsFound > 0) " $smsFound waiting for review." else "")
                else "Off. Allow SMS access to turn bank and UPI debit messages into expenses after you review them.",
                color = Muted, fontSize = 14.sp,
            )
            OutlinedButton(
                onClick = onCheckSms, shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
            ) { Text(if (smsAllowed) "Check SMS now" else "Allow SMS access") }
            if (smsAllowed) Text("To turn it off, remove the SMS permission in Android Settings → Apps → Spend → Permissions.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))

            Text("Export", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 28.dp))
            Text("Share all ${state.expenses.size} expenses as CSV, to open in Excel or Google Sheets or keep as a backup.", color = Muted, fontSize = 14.sp)
            OutlinedButton(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Spend export ${LocalDate.now()}")
                        putExtra(Intent.EXTRA_TEXT, store.toCsv())
                    }
                    ctx.startActivity(Intent.createChooser(send, "Export expenses"))
                },
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
            ) { Text("Share as CSV") }

            Text("Privacy", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 28.dp))
            Text("Your expenses are stored only on this phone, inside the app. The app has no internet access, so SMS contents never leave the phone. Uninstalling the app deletes them, so export a CSV first if you want a copy.", color = Muted, fontSize = 14.sp)
        }
    }
}

/* ------------------------------ Detail ------------------------------ */

private val fullFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy 'at' h:mm a", Locale.ENGLISH)
private val dateOnlyFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

/** Tap an entry: amount, payee, date and time, tag, and the original SMS for imported ones. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseDetail(e: Expense, onDismiss: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    var tagText by remember(e.id) { mutableStateOf(e.tag) }
    val changed = tagText.trim() != e.tag
    val knownTags = remember(e.id) { store.state.value.expenses.map { it.tag }.filter { it.isNotBlank() }.distinct().take(8) }
    val src = e.source
    var sms by remember(e.id) { mutableStateOf<Pair<String, Long>?>(null) }
    var loaded by remember(e.id) { mutableStateOf(src == null) }
    LaunchedEffect(e.id) {
        if (src != null) {
            sms = withContext(Dispatchers.IO) { SmsReader.fetch(ctx, src) }
            loaded = true
        }
    }
    val found = sms
    val whenMillis = found?.second ?: e.createdAt.takeIf { src == null && it > 0 }
    val whenText = whenMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(fullFmt) } ?: e.date.format(dateOnlyFmt)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                if (changed) store.upsert(e.copy(tag = tagText.trim()))
                onDismiss()
            }) { Text(if (changed) "Save tag" else "Close", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onEdit) { Text("Edit") } },
        title = { Text(inr(e.amount), fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DetailLine("When", whenText)
                if (e.note.isNotBlank()) DetailLine(if (src != null) "Paid to" else "Note", e.note)
                DetailLine("Category", if (e.counts()) e.category else e.category + " (not counted)")
                DetailLine("Paid by", e.mode)
                Text("Tag", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                OutlinedTextField(
                    value = tagText, onValueChange = { tagText = it.take(40) },
                    placeholder = { Text(if (e.mode == CREDIT) "e.g. HDFC Regalia" else "e.g. Trip, Office, Gift") },
                    singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                )
                val suggestions = knownTags.filter { it != tagText.trim() }
                if (suggestions.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { t -> FilterChip(selected = false, onClick = { tagText = t }, label = { Text(t) }) }
                }
                e.cardId?.let { cid ->
                    if (changed && tagText.isNotBlank()) Text("Also renames every entry from $cid.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (src != null) {
                    Text("Original SMS", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                    when {
                        !loaded -> Text("Loading…", color = Muted)
                        found != null -> Text(
                            found.first, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                        )
                        !SmsReader.hasPermission(ctx) -> Text("Allow SMS access in Settings to see the original message.", color = Muted)
                        else -> Text("This SMS is no longer on your phone.", color = Muted)
                    }
                } else {
                    Text("Added by hand", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
        },
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(label, color = Muted, fontSize = 14.sp, modifier = Modifier.width(80.dp))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

private val CardPurple = Color(0xFF5E35B1)

/** Small label under an entry; purple for credit card spends so they stand out. */
@Composable
private fun TagPill(text: String, credit: Boolean) {
    Text(
        text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = if (credit) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp))
            .background(if (credit) CardPurple else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
