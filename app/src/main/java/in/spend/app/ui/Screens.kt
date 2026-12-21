package `in`.spend.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import `in`.spend.app.data.AiScope
import `in`.spend.app.data.AiSettings
import `in`.spend.app.data.askAi
import kotlinx.coroutines.launch
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.spend.app.data.Bill
import `in`.spend.app.data.BillParser
import `in`.spend.app.data.CATEGORIES
import `in`.spend.app.data.CREDIT
import `in`.spend.app.data.Expense
import `in`.spend.app.data.PAY_MODES
import `in`.spend.app.data.SmsReader
import `in`.spend.app.data.SpendState
import `in`.spend.app.data.Store
import `in`.spend.app.data.Tone
import `in`.spend.app.data.buildTips
import `in`.spend.app.data.byCategory
import `in`.spend.app.data.categoryColor
import `in`.spend.app.data.counts
import `in`.spend.app.data.inMonth
import `in`.spend.app.data.inr
import `in`.spend.app.data.spends
import `in`.spend.app.data.total
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.roundToInt

/* ============================== shared pieces ============================== */

private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val fullFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy 'at' h:mm a", Locale.ENGLISH)
private val dateOnlyFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
private fun monthName(ym: YearMonth) = ym.month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH) + " " + ym.year
private fun shortMonth(ym: YearMonth) = ym.month.getDisplayName(JTextStyle.SHORT, Locale.ENGLISH)
private val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val pagePad = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp)

private fun List<Expense>.newestFirst() = sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt })

private fun dayLabel(d: LocalDate): String {
    val t = LocalDate.now()
    return when (d) { t -> "Today"; t.minusDays(1) -> "Yesterday"; else -> d.format(dayFmt) }
}

/** Clock time of the payment (SMS time, or when it was added), if it was on the entry's own date. */
private fun Expense.timeText(): String? {
    if (createdAt <= 0) return null
    val z = Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault())
    return if (z.toLocalDate() == date) z.format(timeFmt) else null
}

private fun Expense.title() = note.ifBlank { category }

@Composable private fun purple() = if (isSystemInDarkTheme()) Color(0xFFB7A6FF) else CardPurple
@Composable private fun blue() = if (isSystemInDarkTheme()) Color(0xFF8CB8FF) else AutoBlue

/** White rounded card with a hairline border: the basic building block of every screen. */
@Composable
private fun Panel(modifier: Modifier = Modifier, pad: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(pad),
        content = content,
    )
}

@Composable
private fun ScreenTitle(title: String, sub: String? = null) {
    Column(Modifier.padding(top = 8.dp, bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (sub != null) Text(sub, color = Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SectionLabel(text: String, trailing: String? = null, top: Dp = 22.dp) {
    Row(Modifier.fillMaxWidth().padding(top = top, bottom = 8.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.titleSmall, color = Muted)
    }
}

@Composable
fun CategoryTile(category: String, size: Dp = 44.dp) {
    val c = Color(categoryColor(category))
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(c.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) { Icon(categoryIcon(category), contentDescription = null, tint = c, modifier = Modifier.size(size * 0.52f)) }
}

@Composable
private fun IconTile(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.52f)) }
}

@Composable
private fun Pill(text: String, fg: Color, icon: ImageVector? = null, bg: Color = fg.copy(alpha = 0.13f)) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The highlight labels on an entry: credit card, auto pay, tag, not counted. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryPills(e: Expense) {
    val credit = e.mode == CREDIT
    if (!credit && !e.autopay && e.tag.isBlank() && e.counts()) return
    FlowRow(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (credit) Pill(e.tag.ifBlank { "Credit card" }, purple(), Icons.Rounded.CreditCard)
        if (e.autopay) Pill("Auto pay", blue(), Icons.Rounded.Autorenew)
        if (!credit && e.tag.isNotBlank()) Pill(e.tag, Muted, bg = MaterialTheme.colorScheme.surfaceVariant)
        if (!e.counts()) Pill("Not counted", Muted, bg = MaterialTheme.colorScheme.surfaceVariant)
    }
}

@Composable
private fun ExpenseRow(e: Expense, showDate: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryTile(e.category)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                if (e.note.isNotBlank()) e.category else null,
                if (showDate) e.date.format(dayFmt) else e.timeText(),
                if (e.mode != CREDIT) e.mode else null,
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = Muted, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            EntryPills(e)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "−" + inr(e.amount),
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = if (e.counts()) MaterialTheme.colorScheme.onSurface else Muted,
            textDecoration = if (e.counts()) null else TextDecoration.LineThrough,
        )
    }
}

/** A day's entries in one card, with the day's total above it. */
@Composable
private fun DayGroup(day: LocalDate, list: List<Expense>, showDate: Boolean = false, onOpen: (Expense) -> Unit) {
    SectionLabel(dayLabel(day), inr(list.total()), top = 18.dp)
    Panel(pad = 0.dp) {
        list.forEachIndexed { i, e ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ExpenseRow(e, showDate, onClick = { onOpen(e) })
        }
    }
}

@Composable
private fun EmptyCard(icon: ImageVector, title: String, body: String) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/* ============================== Today ============================== */

@Composable
fun TodayScreen(
    state: SpendState,
    onBudget: () -> Unit,
    onEdit: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
    banner: @Composable () -> Unit = {},
    bills: List<Bill> = emptyList(),
    onBillPaid: (Bill) -> Unit = {},
) {
    var openBill by remember { mutableStateOf<Bill?>(null) }
    openBill?.let { b -> BillDetail(b, onDismiss = { openBill = null }, onPaid = { openBill = null; onBillPaid(b) }) }
    var open by remember { mutableStateOf<Expense?>(null) }
    open?.let { e -> ExpenseDetail(e, onDismiss = { open = null }, onEdit = { open = null; onEdit(e) }, onDelete = { open = null; onDelete(e) }) }

    val today = LocalDate.now()
    val ym = YearMonth.from(today)
    val recent = state.expenses.filter { !it.date.isAfter(today) && it.date >= today.minusDays(6) }.newestFirst()
    val groups = recent.groupBy { it.date }.toList()
    val mon = state.expenses.inMonth(ym)
    val cc = mon.filter { it.mode == CREDIT && it.counts() }.total()
    val auto = mon.filter { it.autopay && it.counts() }.total()
    var list by remember { mutableStateOf<String?>(null) } // "credit" or "auto"
    when (list) {
        "credit" -> CreditCardSheet(mon, null, onDismiss = { list = null }, onEdit = onEdit, onDelete = onDelete)
        "auto" -> EntryListSheet("Auto pay", Icons.Rounded.Autorenew, blue(), mon.filter { it.autopay }, null, onDismiss = { list = null }, onEdit = onEdit, onDelete = onDelete)
    }
    var catSheet by remember { mutableStateOf<String?>(null) } // "" = all categories
    catSheet?.let { c -> CategorySheet(mon.spends(), c.ifEmpty { null }, onDismiss = { catSheet = null }, onEdit = onEdit, onDelete = onDelete) }
    val monTot = mon.total()
    val bc = mon.byCategory().entries.sortedByDescending { it.value }
    val pc = state.expenses.inMonth(ym.minusMonths(1), minOf(today.dayOfMonth, ym.minusMonths(1).lengthOfMonth())).byCategory()

    LazyColumn(contentPadding = pagePad) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SmartSpend", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)), color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            HeroCard(state, onBudget)
            Spacer(Modifier.height(12.dp))
            banner()
            if (cc > 0 || auto > 0) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(Icons.Rounded.CreditCard, purple(), "Credit cards", inr(cc), Modifier.weight(1f)) { list = "credit" }
                    StatTile(Icons.Rounded.Autorenew, blue(), "Auto pay", inr(auto), Modifier.weight(1f)) { list = "auto" }
                }
            }
            UpcomingBills(bills) { openBill = it }
            AiCoachCard(state, AiScope.DAY)
            if (bc.isNotEmpty()) {
                SectionLabel("This month by category")
                Panel {
                    val max = bc.first().value
                    bc.take(4).forEachIndexed { i, (c, v) ->
                        if (i > 0) Spacer(Modifier.height(12.dp))
                        CategoryRow(c, v, monTot, max, pc[c] ?: 0.0) { catSheet = c }
                    }
                    Text(
                        if (bc.size > 4) "See all ${bc.size} categories  ›" else "See all spends by category  ›",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp)).clickable { catSheet = "" }.padding(vertical = 4.dp),
                    )
                }
            }
        }
        if (groups.isEmpty()) item {
            Spacer(Modifier.height(18.dp))
            EmptyCard(Icons.Rounded.Savings, "Nothing in the last 7 days", "Tap Add expense, or let Spend read your bank SMS.")
        }
        items(groups, key = { it.first.toString() }) { (d, list) -> DayGroup(d, list) { open = it } }
    }
}

@Composable
private fun StatTile(icon: ImageVector, tint: Color, label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier, pad = 14.dp, onClick = onClick) {
        IconTile(icon, tint, 34.dp)
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
        Text("$label · this month  ›", color = Muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun HeroCard(state: SpendState, onBudget: () -> Unit) {
    val today = LocalDate.now()
    val ym = YearMonth.from(today)
    val month = state.expenses.inMonth(ym).total()
    val todayTotal = state.expenses.filter { it.date == today }.total()
    val prev = ym.minusMonths(1)
    val prevSame = state.expenses.inMonth(prev, minOf(today.dayOfMonth, prev.lengthOfMonth())).total()
    val white = Color.White
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(HeroBrush).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${ym.month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH)} spending", color = white.copy(alpha = 0.78f), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                "Today ${inr(todayTotal)}", color = white, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(white.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(inr(month), color = white, style = MaterialTheme.typography.displaySmall)
        if (prevSame > 0) {
            val d = ((month - prevSame) / prevSame * 100).roundToInt()
            Text(
                (if (d > 0) "▲ $d% more" else if (d < 0) "▼ ${-d}% less" else "Same") + " than ${shortMonth(prev)} by this day",
                color = if (d > 0) Color(0xFFFFB59A) else Lime, style = MaterialTheme.typography.labelLarge,
            )
        }
        Spacer(Modifier.height(16.dp))
        if (state.budget > 0) {
            val left = state.budget - month
            val daysLeft = ym.lengthOfMonth() - today.dayOfMonth + 1
            LinearProgressIndicator(
                progress = { (month / state.budget).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = if (left < 0) Color(0xFFFF8A65) else Lime, trackColor = white.copy(alpha = 0.18f),
                strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (left <= 0) "Over your ${inr(state.budget.toDouble())} budget by ${inr(-left)}"
                else "${inr(left)} left of ${inr(state.budget.toDouble())} · ${inr(left / daysLeft)} a day",
                color = white.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text(
                "Set a monthly budget →", color = Lime, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBudget).padding(vertical = 4.dp),
            )
        }
    }
}

/* ============================== Add / edit sheet ============================== */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseSheet(state: SpendState, editing: Expense?, onSave: (Expense, Boolean) -> Unit, onDismiss: () -> Unit) {
    val e0 = editing
    var amount by rememberSaveable { mutableStateOf(e0?.let { if (it.amount % 1.0 == 0.0) it.amount.toLong().toString() else it.amount.toString() } ?: "") }
    var category by rememberSaveable { mutableStateOf(e0?.category ?: "Food") }
    var note by rememberSaveable { mutableStateOf(e0?.note ?: "") }
    var dateStr by rememberSaveable { mutableStateOf((e0?.date ?: LocalDate.now()).toString()) }
    var mode by rememberSaveable { mutableStateOf(e0?.mode ?: "UPI") }
    var tag by rememberSaveable { mutableStateOf(e0?.tag ?: "") }
    var autopay by rememberSaveable { mutableStateOf(e0?.autopay ?: false) }
    var showDate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = LocalDate.now()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding()) {
            Text(if (e0 != null) "Edit expense" else "Add expense", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = amount,
                onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' }.take(10); error = false },
                prefix = { Text("₹ ", style = MaterialTheme.typography.headlineMedium) },
                placeholder = { Text("0", style = MaterialTheme.typography.headlineMedium) },
                textStyle = MaterialTheme.typography.headlineMedium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = error, singleLine = true,
                supportingText = if (error) { { Text("Enter an amount above zero") } } else null,
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
            )
            FieldLabel("Category")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CATEGORIES.forEach { (c, _) ->
                    FilterChip(
                        selected = category == c, onClick = { category = c },
                        label = { Text(c) },
                        leadingIcon = { Icon(categoryIcon(c), null, Modifier.size(18.dp), tint = if (category == c) MaterialTheme.colorScheme.onPrimary else Color(categoryColor(c))) },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            FieldLabel("Paid with")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PAY_MODES.forEach { m ->
                    FilterChip(
                        selected = mode == m, onClick = { mode = m }, label = { Text(m) }, shape = RoundedCornerShape(12.dp),
                        leadingIcon = if (m == CREDIT) { { Icon(Icons.Rounded.CreditCard, null, Modifier.size(18.dp)) } } else null,
                    )
                }
            }
            if (mode == CREDIT || tag.isNotBlank()) {
                OutlinedTextField(
                    value = tag, onValueChange = { tag = it.take(40) },
                    label = { Text(if (mode == CREDIT) "Which card?" else "Tag") },
                    placeholder = { Text("e.g. HDFC Regalia") },
                    supportingText = e0?.cardId?.let { cid -> { Text("Renames $cid on every entry") } },
                    singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                val known = state.expenses.map { it.tag }.filter { it.isNotBlank() && it != tag }.distinct().take(6)
                if (known.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    known.forEach { t -> SuggestionChip(onClick = { tag = t }, label = { Text(t) }) }
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it.take(120) },
                label = { Text("Paid to / note") }, placeholder = { Text("e.g. Swiggy dinner") },
                singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val d = LocalDate.parse(dateStr)
                OutlinedButton(onClick = { showDate = true }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.CalendarToday, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (d == today) "Today" else d.format(dayFmt))
                }
                Spacer(Modifier.weight(1f))
                Text("Auto pay", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                Switch(checked = autopay, onCheckedChange = { autopay = it })
            }
            Button(
                onClick = {
                    val a = amount.toDoubleOrNull()
                    if (a == null || a <= 0) { error = true; return@Button }
                    val e = (e0 ?: Expense(amount = a, category = category, note = "", date = today, mode = mode))
                        .copy(amount = (a * 100).roundToInt() / 100.0, category = category, note = note.trim(), date = LocalDate.parse(dateStr), mode = mode, tag = tag.trim(), autopay = autopay)
                    onSave(e, e0 != null)
                },
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(56.dp),
            ) {
                val a = amount.toDoubleOrNull()
                Text(when { e0 != null -> "Save changes"; a != null && a > 0 -> "Add ${inr(a)}"; else -> "Add expense" }, style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (showDate) {
        val ps = rememberDatePickerState(initialSelectedDateMillis = LocalDate.parse(dateStr).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    ps.selectedDateMillis?.let { dateStr = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(ps) }
    }
}

@Composable
private fun FieldLabel(t: String) = Text(t, style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))

/* ============================== Month ============================== */

@Composable
fun MonthScreen(state: SpendState, onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit) {
    var open by remember { mutableStateOf<Expense?>(null) }
    open?.let { e -> ExpenseDetail(e, onDismiss = { open = null }, onEdit = { open = null; onEdit(e) }, onDelete = { open = null; onDelete(e) }) }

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
    val groups = mon.newestFirst().groupBy { it.date }.toList()
    var cardSheet by remember { mutableStateOf<String?>(null) } // "" = all cards
    var autoSheet by remember { mutableStateOf(false) }
    var catSheet by remember { mutableStateOf<String?>(null) }
    catSheet?.let { c -> CategorySheet(mon.spends(), c, onDismiss = { catSheet = null }, onEdit = onEdit, onDelete = onDelete) }
    cardSheet?.let { f -> CreditCardSheet(mon, f.ifEmpty { null }, onDismiss = { cardSheet = null }, onEdit = onEdit, onDelete = onDelete) }
    if (autoSheet) EntryListSheet("Auto pay", Icons.Rounded.Autorenew, blue(), mon.filter { it.autopay }, null, onDismiss = { autoSheet = false }, onEdit = onEdit, onDelete = onDelete)

    LazyColumn(contentPadding = pagePad) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(monthName(ym), style = MaterialTheme.typography.headlineMedium)
                    Text(if (isCurrent) "So far this month" else "Full month", color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
                FilledTonalIconButton(onClick = { ymStr = ym.minusMonths(1).toString() }) { Icon(Icons.Rounded.ChevronLeft, "Previous month") }
                Spacer(Modifier.width(6.dp))
                FilledTonalIconButton(onClick = { ymStr = ym.plusMonths(1).toString() }, enabled = !isCurrent) { Icon(Icons.Rounded.ChevronRight, "Next month") }
            }
            Panel {
                Text("Total spent", color = Muted, style = MaterialTheme.typography.labelLarge)
                Text(inr(tot), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    MiniStat("Daily average", inr(tot / upto), null, Modifier.weight(1f))
                    MiniStat(
                        "vs ${shortMonth(prev)} same days",
                        change?.let { (if (it > 0) "+" else "") + it.roundToInt() + "%" } ?: "—",
                        change?.let { if (it > 0) Bad else Good }, Modifier.weight(1f),
                    )
                    MiniStat("Entries", "${mon.count { it.counts() }}", null, Modifier.weight(0.7f))
                }
                Spacer(Modifier.height(16.dp))
                DayChart(mon, ym, upto)
            }
            if (isCurrent) AiCoachCard(state, AiScope.MONTH)

            val bc = mon.byCategory().entries.sortedByDescending { it.value }
            val pc = prevSame.byCategory()
            if (bc.isNotEmpty()) {
                SectionLabel("By category")
                Panel {
                    val max = bc.first().value
                    bc.forEachIndexed { i, (c, v) ->
                        if (i > 0) Spacer(Modifier.height(12.dp))
                        CategoryRow(c, v, tot, max, pc[c] ?: 0.0) { catSheet = c }
                    }
                    Text("Tap a category to see its spends  ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                }
            }

            val cc = mon.filter { it.mode == CREDIT && it.counts() }
            if (cc.isNotEmpty()) {
                SectionLabel("Credit cards", inr(cc.total()))
                Panel(onClick = { cardSheet = "" }) {
                    val byCard = cc.groupBy { it.tag.ifBlank { "Untagged card" } }.mapValues { it.value.total() }.entries.sortedByDescending { it.value }
                    byCard.forEachIndexed { i, (t, v) ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.clickable { cardSheet = t }, verticalAlignment = Alignment.CenterVertically) {
                            IconTile(Icons.Rounded.CreditCard, purple(), 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t, style = MaterialTheme.typography.titleSmall)
                                Text("${cc.count { it.tag.ifBlank { "Untagged card" } == t }} spends", color = Muted, style = MaterialTheme.typography.labelMedium)
                            }
                            Text(inr(v), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
                        }
                    }
                    Text("See all credit card spends  ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                }
            }

            val ap = mon.filter { it.autopay && it.counts() }.newestFirst()
            if (ap.isNotEmpty()) {
                SectionLabel("Auto pay", inr(ap.total()))
                Panel(onClick = { autoSheet = true }) {
                    ap.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.clickable { open = e }, verticalAlignment = Alignment.CenterVertically) {
                            IconTile(Icons.Rounded.Autorenew, blue(), 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.title(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${e.date.format(dayFmt)} · ${e.category}", color = Muted, style = MaterialTheme.typography.labelMedium)
                            }
                            Text(inr(e.amount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (groups.isEmpty()) {
                Spacer(Modifier.height(18.dp))
                EmptyCard(Icons.Rounded.Savings, "Nothing recorded", "No expenses in ${monthName(ym)}.")
            }
        }
        items(groups, key = { "m" + it.first.toString() }) { (d, list) -> DayGroup(d, list) { open = it } }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color?, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, color = color ?: MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, color = Muted, style = MaterialTheme.typography.labelMedium, maxLines = 2)
    }
}

@Composable
private fun DayChart(mon: List<Expense>, ym: YearMonth, upto: Int) {
    val days = ym.lengthOfMonth()
    val per = DoubleArray(days).also { a -> mon.spends().forEach { a[it.date.dayOfMonth - 1] += it.amount } }
    val max = (per.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val bar = MaterialTheme.colorScheme.primary
    val faint = MaterialTheme.colorScheme.outline
    val todayIdx = if (ym == YearMonth.now()) upto - 1 else -1
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (days - 1)) / days
        for (i in 0 until days) {
            val h = (per[i] / max * size.height).toFloat().coerceAtLeast(if (i < upto) 3.dp.toPx() else 2.dp.toPx())
            val color = when { i >= upto -> faint; i == todayIdx -> Color(0xFF8DBF2E); per[i] == 0.0 -> faint; else -> bar }
            drawRoundRect(color, Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(w / 2, w / 2))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text("1 ${shortMonth(ym)}", color = Muted, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.weight(1f))
        Text("$days ${shortMonth(ym)}", color = Muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun CategoryRow(c: String, v: Double, tot: Double, max: Double, prev: Double, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        CategoryTile(c, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(inr(v), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.fillMaxWidth((v / max).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Color(categoryColor(c))))
            }
            Spacer(Modifier.height(4.dp))
            Row {
                Text("${if (tot > 0) (v / tot * 100).roundToInt() else 0}% of spending", color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                if (prev > 0) {
                    val d = ((v - prev) / prev * 100).roundToInt()
                    Text((if (d > 0) "+" else "") + "$d% vs last month", style = MaterialTheme.typography.labelMedium, color = if (d > 0) Bad else Good)
                } else Text("New this month", color = Muted, style = MaterialTheme.typography.labelMedium)
            }
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

/* ============================== AI coach ============================== */

/** Card that asks OpenAI to analyse today's or this month's spending and shows the suggestions. */
@Composable
fun AiCoachCard(state: SpendState, scope: AiScope, top: Dp = 18.dp) {
    val ctx = LocalContext.current
    val co = rememberCoroutineScope()
    var result by rememberSaveable(scope.name) { mutableStateOf<String?>(null) }
    var error by rememberSaveable(scope.name + "e") { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val label = if (scope == AiScope.DAY) "today" else "this month"
    Spacer(Modifier.height(top))
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.AutoAwesome, purple(), 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("AI coach · ${label.replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.titleSmall)
                Text(if (scope == AiScope.DAY) "How did today go, and what to change tomorrow" else "Where your money went and how to save more",
                    color = Muted, style = MaterialTheme.typography.labelMedium)
            }
        }
        result?.let { Spacer(Modifier.height(12.dp)); AiText(it) }
        error?.let { Text(it, color = Bad, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp)) }
        Button(
            enabled = !busy,
            onClick = {
                busy = true; error = null
                co.launch {
                    runCatching { askAi(ctx, state, scope) }
                        .onSuccess { result = it }
                        .onFailure { error = it.message ?: "Something went wrong." }
                    busy = false
                }
            },
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp),
        ) {
            if (busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.width(10.dp)); Text("Analysing…") }
            else Text(if (result == null) "Analyse $label" else "Analyse again")
        }
    }
}

/** Shows the model's reply, turning **bold** into bold and "- " into bullets. */
@Composable
private fun AiText(md: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        md.lines().map { it.trimEnd() }.filter { it.isNotBlank() }.forEach { raw ->
            val bullet = raw.trimStart().let { it.startsWith("- ") || it.startsWith("* ") || it.startsWith("• ") }
            val line = if (bullet) raw.trimStart().drop(2) else raw.trimStart().removePrefix("#").removePrefix("#").removePrefix("#").trimStart()
            val text = buildAnnotatedString {
                if (bullet) append("•  ")
                line.split("**").forEachIndexed { i, part -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part) }
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = if (bullet) Modifier.padding(start = 6.dp) else Modifier)
        }
    }
}

/* ============================== Tips ============================== */

@Composable
fun TipsScreen(state: SpendState) {
    val tips = remember(state) { buildTips(state.expenses, state.budget) }
    LazyColumn(contentPadding = pagePad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ScreenTitle("Insights", "AI coach plus simple rules on your own spending.") }
        item { AiCoachCard(state, AiScope.DAY, top = 0.dp) }
        item { AiCoachCard(state, AiScope.MONTH, top = 0.dp) }
        items(tips) { t ->
            val (icon, tint) = when (t.tone) {
                Tone.WARN -> Icons.Rounded.Warning to Bad
                Tone.GOOD -> Icons.Rounded.CheckCircle to Good
                Tone.INFO -> Icons.Rounded.Lightbulb to MaterialTheme.colorScheme.primary
            }
            Panel {
                Row {
                    IconTile(icon, tint)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(t.body, color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/* ============================== Settings ============================== */

@Composable
fun SettingsScreen(state: SpendState, store: Store, smsAllowed: Boolean, smsFound: Int, onCheckSms: () -> Unit) {
    val ctx = LocalContext.current
    var budget by rememberSaveable { mutableStateOf(if (state.budget > 0) state.budget.toString() else "") }
    var saved by remember { mutableStateOf<String?>(null) }
    var owner by rememberSaveable { mutableStateOf(state.ownerName) }
    var ownerSaved by remember { mutableStateOf<String?>(null) }
    var aiKey by remember { mutableStateOf(AiSettings.key(ctx)) }
    var aiModel by remember { mutableStateOf(AiSettings.model(ctx)) }
    var aiSaved by remember { mutableStateOf<String?>(null) }
    var backupMsg by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) backupMsg = runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(store.exportJson().toByteArray()) }
            "Backup saved with ${state.expenses.size} entries and all your labels."
        }.getOrElse { "Couldn't save the backup." }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
            .onSuccess { pendingRestore = it }.onFailure { backupMsg = "Couldn't read that file." }
    }
    pendingRestore?.let { txt ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore backup?") },
            text = { Text("This replaces everything in the app now (${state.expenses.size} entries) with the backup.") },
            confirmButton = { TextButton(onClick = {
                val n = store.restore(txt); pendingRestore = null
                backupMsg = if (n == null) "That isn't a SmartSpend backup file." else "Restored $n entries with your labels."
            }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } },
        )
    }

    LazyColumn(contentPadding = pagePad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle("Settings") }
        item {
            SettingCard(Icons.Rounded.Savings, "Monthly budget", "Shows how much you can spend each day.") {
                OutlinedTextField(
                    value = budget, onValueChange = { budget = it.filter(Char::isDigit).take(9); saved = null },
                    prefix = { Text("₹ ") }, placeholder = { Text("e.g. 30000") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val b = budget.toLongOrNull() ?: 0
                        store.setBudget(b)
                        saved = if (b > 0) "Saved: ${inr(b.toDouble())} a month." else "Budget removed."
                    },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(50.dp),
                ) { Text("Save budget") }
                saved?.let { Text(it, color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        item {
            SettingCard(Icons.Rounded.Person, "Your name", "Money sent to your own name and credit card bill payments are shown but not counted as spending.") {
                OutlinedTextField(
                    value = owner, onValueChange = { owner = it.take(60); ownerSaved = null },
                    placeholder = { Text("As in bank SMS, e.g. Sudipta Sahu") }, singleLine = true,
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        store.setOwnerName(owner)
                        ownerSaved = if (owner.isBlank()) "Name removed." else "Saved. Transfers to ${owner.trim()} no longer count."
                    },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(50.dp),
                ) { Text("Save name") }
                ownerSaved?.let { Text(it, color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        item {
            SettingCard(
                Icons.Rounded.Sms, "Import from SMS",
                if (smsAllowed) "On. Checks bank, card and UPI messages each time you open the app, and asks before adding anything." + (if (smsFound > 0) " $smsFound waiting." else "")
                else "Off. Allow SMS access to turn bank and UPI messages into expenses after you review them.",
            ) {
                OutlinedButton(onClick = onCheckSms, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text(if (smsAllowed) "Check SMS now" else "Allow SMS access")
                }
            }
        }
        item {
            SettingCard(Icons.Rounded.Backup, "Backup & restore", "Saves every entry, category label, card name and payee rule to a file. Back up before reinstalling, then restore.") {
                Button(onClick = { saveBackup.launch("SmartSpend-backup-${LocalDate.now()}.json") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Save backup file") }
                OutlinedButton(onClick = { openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(50.dp)) {
                    Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Restore from backup")
                }
                backupMsg?.let { Text(it, color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        item {
            SettingCard(Icons.Rounded.AutoAwesome, "AI coach (OpenAI)", "Your key stays on this phone. Only spending totals, categories and payee names are sent when you tap Analyse, never your SMS.") {
                OutlinedTextField(
                    value = aiKey, onValueChange = { aiKey = it.trim(); aiSaved = null }, label = { Text("OpenAI API key") },
                    placeholder = { Text("sk-…") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = aiModel, onValueChange = { aiModel = it.trim(); aiSaved = null }, label = { Text("Model") },
                    singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                OutlinedButton(
                    onClick = { AiSettings.save(ctx, aiKey, aiModel); aiSaved = if (aiKey.isBlank()) "Key removed." else "Saved. Try Analyse on the Today or Month screen." },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(50.dp),
                ) { Text("Save AI settings") }
                aiSaved?.let { Text(it, color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        item {
            SettingCard(Icons.Rounded.Download, "Export", "Share all ${state.expenses.size} entries as CSV for Excel or Google Sheets.") {
                OutlinedButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "SmartSpend export ${LocalDate.now()}")
                            putExtra(Intent.EXTRA_TEXT, store.toCsv())
                        }
                        ctx.startActivity(Intent.createChooser(send, "Export from SmartSpend"))
                    },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Share as CSV") }
            }
        }
        item {
            SettingCard(Icons.Rounded.Lock, "Privacy", "Everything stays on this phone. The app only goes online when you tap Analyse, and then sends spending totals, not SMS. Uninstalling deletes your data, so save a backup first.") {}
        }
    }
}

@Composable
private fun SettingCard(icon: ImageVector, title: String, body: String, content: @Composable ColumnScope.() -> Unit) {
    Panel {
        Row {
            IconTile(icon, MaterialTheme.colorScheme.primary, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

/* ============================== Entry detail ============================== */

/** Tap an entry: amount, payee, exact time, highlights, tag, auto pay, and the original SMS. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseDetail(e: Expense, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val src = e.source
    var sms by remember(e.id) { mutableStateOf<Pair<String, Long>?>(null) }
    var loaded by remember(e.id) { mutableStateOf(src == null) }
    var tagText by remember(e.id) { mutableStateOf(e.tag) }
    var autopay by remember(e.id) { mutableStateOf(e.autopay) }
    val changed = tagText.trim() != e.tag || autopay != e.autopay
    val knownTags = remember(e.id) { store.state.value.expenses.map { it.tag }.filter { it.isNotBlank() }.distinct().take(8) }
    LaunchedEffect(e.id) {
        if (src != null) {
            sms = withContext(Dispatchers.IO) { SmsReader.fetch(ctx, src) }
            loaded = true
        }
    }
    val found = sms
    fun onDate(ms: Long?) = ms?.takeIf { it > 0 && Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() == e.date }
    // The payment time saved on the entry (read from the SMS text), else the SMS arrival time if it's the same day.
    val whenMillis = onDate(e.createdAt) ?: onDate(found?.second)
    val whenText = whenMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(fullFmt) } ?: e.date.format(dateOnlyFmt)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryTile(e.category, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title(), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(e.category, color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                inr(e.amount), style = MaterialTheme.typography.displaySmall,
                color = if (e.counts()) MaterialTheme.colorScheme.onSurface else Muted,
                textDecoration = if (e.counts()) null else TextDecoration.LineThrough,
            )
            EntryPills(e.copy(autopay = autopay, tag = tagText.trim()))

            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 14.dp, vertical = 6.dp)) {
                DetailLine("When", whenText)
                DetailLine("Paid with", e.mode)
                e.cardId?.let { DetailLine("Card", it) }
                DetailLine("Counted", if (e.counts()) "Yes" else "No, it's a ${e.category.lowercase()}")
            }

            FieldLabel("Tag")
            OutlinedTextField(
                value = tagText, onValueChange = { tagText = it.take(40) },
                placeholder = { Text(if (e.mode == CREDIT) "e.g. HDFC Regalia" else "e.g. Trip, Office, Gift") },
                singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
            )
            val suggestions = knownTags.filter { it != tagText.trim() }
            if (suggestions.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                suggestions.forEach { t -> SuggestionChip(onClick = { tagText = t }, label = { Text(t) }) }
            }
            e.cardId?.let { cid ->
                if (tagText.trim() != e.tag && tagText.isNotBlank()) Text("Also renames every entry from $cid.", color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }

            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.Autorenew, blue(), 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Auto pay", style = MaterialTheme.typography.titleSmall)
                    Text("Recurring auto-debit, mandate or subscription", color = Muted, style = MaterialTheme.typography.labelMedium)
                }
                Switch(checked = autopay, onCheckedChange = { autopay = it })
            }

            if (src != null) {
                FieldLabel("Original SMS")
                when {
                    !loaded -> Text("Loading…", color = Muted)
                    found != null -> Text(
                        found.first, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(14.dp),
                    )
                    !SmsReader.hasPermission(ctx) -> Text("Allow SMS access in Settings to see the original message.", color = Muted)
                    else -> Text("This SMS is no longer on your phone.", color = Muted)
                }
            }

            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDelete, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(50.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Icon(Icons.Rounded.Delete, "Delete", Modifier.size(20.dp)) }
                OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(50.dp)) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Edit")
                }
                Button(
                    onClick = {
                        if (changed) store.upsert(e.copy(tag = tagText.trim(), autopay = autopay))
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(50.dp),
                ) { Text(if (changed) "Save" else "Done") }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(88.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/* ============================== Filtered lists ============================== */

private const val NO_TAG = "Untagged card"

/** Every credit card spend in the given entries, with a chip per card. */
@Composable
private fun CreditCardSheet(entries: List<Expense>, card: String?, onDismiss: () -> Unit, onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit) {
    EntryListSheet(
        "Credit card spends", Icons.Rounded.CreditCard, purple(),
        entries.filter { it.mode == CREDIT }, filterBy = { it.tag.ifBlank { NO_TAG } }, initial = card,
        onDismiss = onDismiss, onEdit = onEdit, onDelete = onDelete,
    )
}

/** Every spend in the given entries for one category, with chips to switch category. */
@Composable
private fun CategorySheet(entries: List<Expense>, category: String?, onDismiss: () -> Unit, onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit) {
    EntryListSheet(
        "All categories", Icons.Rounded.Savings, MaterialTheme.colorScheme.primary,
        entries, filterBy = { it.category }, initial = category,
        keyStyle = { k -> categoryIcon(k) to Color(categoryColor(k)) },
        onDismiss = onDismiss, onEdit = onEdit, onDelete = onDelete,
    )
}

/** A bottom sheet listing entries (newest first, by day), with optional filter chips and a running total. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EntryListSheet(
    title: String, icon: ImageVector, tint: Color, entries: List<Expense>,
    filterBy: ((Expense) -> String)?, initial: String? = null,
    keyStyle: (@Composable (String) -> Pair<ImageVector, Color>)? = null,
    onDismiss: () -> Unit, onEdit: (Expense) -> Unit, onDelete: (Expense) -> Unit,
) {
    var filter by remember { mutableStateOf(initial) }
    var open by remember { mutableStateOf<Expense?>(null) }
    open?.let { e -> ExpenseDetail(e, onDismiss = { open = null }, onEdit = { open = null; onDismiss(); onEdit(e) }, onDelete = { open = null; onDelete(e) }) }
    val shown = entries.filter { f -> filter == null || filterBy?.invoke(f) == filter }.newestFirst()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (hIcon, hTint) = filter?.let { k -> keyStyle?.invoke(k) } ?: (icon to tint)
                IconTile(hIcon, hTint, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (keyStyle != null) filter ?: title else title, style = MaterialTheme.typography.titleLarge)
                    val ym = shown.firstOrNull()?.let { YearMonth.from(it.date) } ?: YearMonth.now()
                    Text("${shown.size} in ${monthName(ym)}", color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
                Text(inr(shown.total()), style = MaterialTheme.typography.headlineMedium)
            }
            if (filterBy != null) {
                val totals = entries.groupBy(filterBy).mapValues { it.value.total() }.entries.sortedByDescending { it.value }
                if (totals.size > 1) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All · ${inr(entries.total())}") }, shape = RoundedCornerShape(12.dp))
                    totals.forEach { (k, v) ->
                        val (kIcon, kTint) = keyStyle?.invoke(k) ?: (icon to tint)
                        FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text("$k · ${inr(v)}") }, shape = RoundedCornerShape(12.dp),
                            leadingIcon = { Icon(kIcon, null, Modifier.size(16.dp), tint = kTint) })
                    }
                }
            }
            if (shown.isEmpty()) {
                Spacer(Modifier.height(16.dp))
                EmptyCard(icon, "Nothing here yet", "No matching entries this month.")
            }
            shown.groupBy { it.date }.forEach { (d, list) -> DayGroup(d, list) { open = it } }
        }
    }
}

/* ============================== Upcoming bills ============================== */

private val dueFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

private fun billIcon(kind: String): ImageVector = when (kind) {
    BillParser.CARD -> Icons.Rounded.CreditCard
    BillParser.POWER -> Icons.Rounded.ElectricBolt
    BillParser.CHALLAN -> Icons.Rounded.LocalPolice
    else -> Icons.AutoMirrored.Rounded.ReceiptLong
}

@Composable
private fun billTint(kind: String): Color = when (kind) {
    BillParser.CARD -> purple()
    BillParser.POWER -> Color(0xFFE2A100)
    BillParser.CHALLAN -> MaterialTheme.colorScheme.error
    else -> Color(0xFF00A3A3)
}

/** "Due in 5 days", "Due today", "Overdue by 2 days", or when the SMS came if there's no due date. */
private fun dueText(b: Bill): Pair<String, Boolean> {
    val d = b.dueDate ?: return "Received ${b.received.format(dueFmt)}" to false
    val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), d)
    return when {
        days < 0 -> "Overdue by ${-days} day${if (days == -1L) "" else "s"} · ${d.format(dueFmt)}" to true
        days == 0L -> "Due today" to true
        days == 1L -> "Due tomorrow" to true
        else -> "Due ${d.format(dueFmt)} · in $days days" to (days <= 3)
    }
}

@Composable
private fun UpcomingBills(bills: List<Bill>, onOpen: (Bill) -> Unit) {
    SectionLabel("Upcoming bills", if (bills.isEmpty()) null else inr(bills.sumOf { it.amount ?: 0.0 }), top = 18.dp)
    if (bills.isEmpty()) {
        EmptyCard(Icons.AutoMirrored.Rounded.ReceiptLong, "No bills due", "Card statements, electricity bills and challans from your SMS show up here.")
        return
    }
    Panel(pad = 0.dp) {
        bills.forEachIndexed { i, b ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)
            val (due, urgent) = dueText(b)
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(b) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(billIcon(b.kind), billTint(b.kind), 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(due, color = if (urgent) MaterialTheme.colorScheme.error else Muted, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp,
                        fontWeight = if (urgent) FontWeight.SemiBold else null)
                    b.minDue?.let { Text("Min due ${inr(it)}", color = Muted, style = MaterialTheme.typography.labelMedium) }
                }
                Spacer(Modifier.width(10.dp))
                Text(b.amount?.let { inr(it) } ?: "—", style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillDetail(b: Bill, onDismiss: () -> Unit, onPaid: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(billIcon(b.kind), billTint(b.kind), 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(b.kind, color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(b.amount?.let { inr(it) } ?: "Amount not in SMS", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 14.dp, vertical = 6.dp)) {
                DetailLine("Due", b.dueDate?.format(dateOnlyFmt) ?: "Not mentioned")
                b.minDue?.let { DetailLine("Min due", inr(it)) }
                DetailLine("SMS on", b.received.format(dateOnlyFmt))
            }
            FieldLabel("Original SMS")
            Text(
                b.body, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(14.dp),
            )
            Text("Paid bills drop off on their own when the payment SMS or a matching entry shows up.", color = Muted,
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(50.dp)) { Text("Close") }
                Button(onClick = onPaid, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Mark as paid")
                }
            }
        }
    }
}
