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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.spend.app.data.CATEGORIES
import `in`.spend.app.data.Expense
import `in`.spend.app.data.SmsTxn
import `in`.spend.app.data.categoryColor
import `in`.spend.app.data.inr
import java.time.format.DateTimeFormatter
import java.util.Locale

private val whenFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/** Lets the person confirm which SMS transactions become expenses. */
@Composable
fun SmsReviewDialog(
    found: List<SmsTxn>,
    onDone: (add: List<Expense>, skip: List<String>, learned: Map<String, String>) -> Unit,
    onLater: () -> Unit,
) {
    val picked = remember(found) { mutableStateMapOf<String, Boolean>().apply { found.forEach { put(it.smsId, true) } } }
    val cats = remember(found) { mutableStateMapOf<String, String>().apply { found.forEach { put(it.smsId, it.category) } } }
    val chosen = found.filter { picked[it.smsId] == true }

    Dialog(onDismissRequest = onLater, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Column(Modifier.fillMaxWidth().background(Brand).padding(16.dp)) {
                    Text("${found.size} spend${if (found.size == 1) "" else "s"} found in your SMS", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    Text("Untick anything that isn't a real expense, like money sent to your own account. Tap a category to change it.", color = Color.White, fontSize = 14.sp)
                    Row(Modifier.padding(top = 4.dp)) {
                        TextButton(onClick = { found.forEach { picked[it.smsId] = true } }) { Text("Select all", color = Color.White, fontWeight = FontWeight.Bold) }
                        TextButton(onClick = { found.forEach { picked[it.smsId] = false } }) { Text("Select none", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
                LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    items(found, key = { it.smsId }) { t ->
                        ReviewRow(t, picked[t.smsId] == true, cats[t.smsId] ?: t.category,
                            onToggle = { picked[t.smsId] = it },
                            onCat = { c ->
                                // Same payee everywhere in the list gets the same category.
                                val key = t.merchant.trim().lowercase()
                                found.filter { it.smsId == t.smsId || (key.isNotEmpty() && it.merchant.trim().lowercase() == key) }.forEach { cats[it.smsId] = c }
                            })
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(16.dp)) {
                    OutlinedButton(onClick = onLater, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp)) { Text("Later") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val add = chosen.map {
                                Expense(amount = it.amount, category = cats[it.smsId] ?: it.category, note = it.merchant,
                                    date = it.date, mode = it.mode, createdAt = it.millis, source = it.smsId, cardId = it.card, autopay = it.autopay)
                            }
                            val skip = found.filter { picked[it.smsId] != true }.map { it.smsId } + found.flatMap { it.dupIds }
                            val learned = found.filter { it.merchant.isNotBlank() && cats[it.smsId] != null && cats[it.smsId] != it.category }
                                .associate { it.merchant.trim().lowercase() to cats[it.smsId]!! }
                            onDone(add, skip, learned)
                        },
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) {
                        Text(if (chosen.isEmpty()) "Skip all" else "Add ${chosen.size} · ${inr(chosen.sumOf { it.amount })}", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewRow(t: SmsTxn, checked: Boolean, cat: String, onToggle: (Boolean) -> Unit, onCat: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onToggle)
        Column(Modifier.weight(1f)) {
            Text(t.merchant.ifEmpty { "Unknown payee" }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${t.date.format(whenFmt)} · ${t.mode}" + if (t.late) " · SMS came late" else "", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Box {
                TextButton(onClick = { menu = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(categoryColor(cat))))
                    Spacer(Modifier.width(6.dp))
                    Text("$cat ▾", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    CATEGORIES.forEach { (c, _) -> DropdownMenuItem(text = { Text(c) }, onClick = { onCat(c); menu = false }) }
                }
            }
        }
        Text(inr(t.amount), fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(end = 8.dp))
    }
}
