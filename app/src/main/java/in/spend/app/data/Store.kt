package `in`.spend.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID

data class Expense(
    val id: String = UUID.randomUUID().toString(),
    val amount: Double,
    val category: String,
    val note: String,
    val date: LocalDate,
    val mode: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** "sms:<id>" when imported from a bank or UPI SMS, else null. */
    val source: String? = null,
    /** Free label, e.g. which credit card: "HDFC Regalia". */
    val tag: String = "",
    /** Card found in the SMS, e.g. "HDFC ••1234"; tagging one entry names that card everywhere. */
    val cardId: String? = null,
    /** Auto-debit: UPI AutoPay, e-mandate, NACH/ECS, standing instruction. */
    val autopay: Boolean = false,
)

data class SpendState(
    val expenses: List<Expense> = emptyList(),
    val budget: Long = 0,
    /** SMS ids the person chose not to import, so they are not offered again. */
    val skippedSms: Set<String> = emptySet(),
    /** The person's own name as banks write it, to spot transfers to their own accounts. */
    val ownerName: String = "",
    /** Payee (lower case) -> "Self transfer" or "Card bill", learned when the person marks an SMS entry. */
    val payeeRules: Map<String, String> = emptyMap(),
    /** Card id from SMS -> the person's name for that card. */
    val cardNames: Map<String, String> = emptyMap(),
    /** Bill SMS ids the person marked paid or dismissed. */
    val paidBills: Set<String> = emptySet(),
)

private val cardBillRx = Regex("""\bcred\b|credit card|card bill|cc bill|cardbill""", RegexOption.IGNORE_CASE)

/** True when [payee] looks like the owner's own name: two name words match, or the whole name if it is one word. */
fun isOwner(payee: String, owner: String): Boolean {
    val words = owner.lowercase().split(Regex("[^a-z]+")).filter { it.length >= 3 }
    if (words.isEmpty()) return false
    val p = payee.lowercase().split(Regex("[^a-z]+")).toSet()
    val hits = words.count { it in p }
    return if (words.size == 1) hits == 1 && p.filter { it.isNotEmpty() }.size <= 2 else hits >= 2
}

/** "Self transfer", "Card bill" or null (a normal spend) for an imported payee name. */
fun classifyPayee(payee: String, s: SpendState): String? {
    val key = payee.trim().lowercase()
    if (key.isEmpty()) return null
    s.payeeRules[key]?.let { return it }
    if (isOwner(payee, s.ownerName)) return "Self transfer"
    if (cardBillRx.containsMatchIn(payee)) return "Card bill"
    if (INVEST_RX.containsMatchIn(payee)) return "Investment"
    return null
}

/** Re-labels imported entries by learned payee rules, and spots transfers and card bill payments. */
fun reclassify(s: SpendState): SpendState = s.copy(expenses = s.expenses.map { e ->
    val learned = s.payeeRules[e.note.trim().lowercase()]
    when {
        e.source == null -> e
        learned != null -> if (e.category == learned) e else e.copy(category = learned)
        e.category in NOT_SPEND -> e
        else -> classifyPayee(e.note, s)?.let { e.copy(category = it) } ?: e
    }
})

/** Keeps every expense in one JSON file in the app's private storage. */
class Store private constructor(context: Context) {
    private val file = File(context.filesDir, "spend.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<SpendState> = _state.asStateFlow()

    /**
     * Saves an entry. Changing its category also changes every other entry with the same payee,
     * and remembers that payee's category for SMS found later.
     */
    fun upsert(e: Expense) = update { s ->
        val before = s.expenses.firstOrNull { it.id == e.id }
        val rest = s.expenses.filterNot { it.id == e.id }
        val key = e.note.trim().lowercase()
        val recategorized = before != null && before.category != e.category && key.isNotEmpty()
        val rules = when {
            key.isEmpty() -> s.payeeRules
            recategorized || e.category in NOT_SPEND -> s.payeeRules + (key to e.category)
            else -> s.payeeRules
        }
        val others = if (recategorized) rest.map { if (it.note.trim().lowercase() == key) it.copy(category = e.category) else it } else rest
        var next = s.copy(expenses = others + e, payeeRules = rules)
        val card = e.cardId
        if (card != null && e.tag.isNotBlank() && s.cardNames[card] != e.tag) {
            next = next.copy(
                cardNames = next.cardNames + (card to e.tag),
                expenses = next.expenses.map { if (it.cardId == card) it.copy(tag = e.tag) else it },
            )
        }
        if (e.category in NOT_SPEND) reclassify(next) else next
    }

    /** How many other entries share [e]'s payee but not [category]: what [upsert] will also change. */
    fun samePayeeCount(e: Expense, category: String): Int {
        val key = e.note.trim().lowercase()
        if (key.isEmpty()) return 0
        return _state.value.expenses.count { it.id != e.id && it.note.trim().lowercase() == key && it.category != category }
    }

    /** Applies an SMS scan: skips duplicates of entries already added, removes duplicate entries, flags auto pay. */
    fun applyScan(
        skip: Set<String>, dropExisting: Set<String>, autopay: Set<String>, invalid: Set<String> = emptySet(),
        unskip: Set<String> = emptySet(), redate: Map<String, Pair<LocalDate, Long>> = emptyMap(), renote: Map<String, String> = emptyMap(),
    ) {
        if (skip.isEmpty() && dropExisting.isEmpty() && autopay.isEmpty() && invalid.isEmpty() && unskip.isEmpty() && redate.isEmpty() && renote.isEmpty()) return
        update { s ->
            reclassify(s.copy(
                expenses = s.expenses.filter { it.source !in dropExisting && it.source !in invalid }
                    .map { if (it.source in autopay && !it.autopay) it.copy(autopay = true) else it }
                    .map { e -> redate[e.source]?.let { (d, ms) -> e.copy(date = d, createdAt = ms) } ?: e }
                    .map { e -> renote[e.source]?.let { n -> e.copy(note = n) } ?: e },
                skippedSms = s.skippedSms - unskip + skip + dropExisting + invalid,
            ))
        }
    }

    /** Flags imported entries whose SMS turned out to be an auto-debit. */
    fun markAutopay(sources: Set<String>) {
        if (sources.isEmpty()) return
        update { s -> s.copy(expenses = s.expenses.map { if (it.source in sources && !it.autopay) it.copy(autopay = true) else it }) }
    }

    fun setOwnerName(n: String) = update { reclassify(it.copy(ownerName = n.trim())) }

    /** Deleting an SMS import also marks that SMS as skipped, so the next scan doesn't offer it again. */
    fun delete(id: String) = update { s ->
        val src = s.expenses.firstOrNull { it.id == id }?.source
        s.copy(expenses = s.expenses.filterNot { it.id == id }, skippedSms = if (src != null) s.skippedSms + src else s.skippedSms)
    }

    /** Adds the chosen SMS transactions and remembers the rest as skipped. */
    fun importSms(add: List<Expense>, skip: Collection<String>, learned: Map<String, String> = emptyMap()) = update { s ->
        val known = s.expenses.mapNotNull { it.source }.toSet()
        val named = add.filter { it.source !in known }.map { x ->
            val card = x.cardId
            if (card != null && x.tag.isBlank()) x.copy(tag = s.cardNames[card] ?: card) else x
        }
        val rules = s.payeeRules + learned.filterKeys { it.isNotBlank() }
        reclassify(s.copy(expenses = s.expenses + named, skippedSms = s.skippedSms + skip, payeeRules = rules))
    }

    /** Hides a bill from Upcoming (paid, or not really a bill); [paid] false brings it back. */
    fun setBillPaid(id: String, paid: Boolean) = update { s -> s.copy(paidBills = if (paid) s.paidBills + id else s.paidBills - id) }

    fun setBudget(b: Long) = update { it.copy(budget = b.coerceAtLeast(0)) }

    private fun update(f: (SpendState) -> SpendState) {
        val next = f(_state.value)
        _state.value = next
        scope.launch { mutex.withLock { save(next) } }
    }

    private fun load(): SpendState = try {
        if (!file.exists()) SpendState() else parse(file.readText())
    } catch (e: Exception) {
        SpendState()
    }

    /** All data (entries, labels, payee rules, card names, budget) as one JSON backup. */
    fun exportJson(): String = toJson(_state.value).toString()

    /** Replaces everything with a backup made by [exportJson]. Returns how many entries were restored, or null if the file isn't a SmartSpend backup. */
    fun restore(text: String): Int? {
        val s = runCatching { JSONObject(text).also { require(it.has("expenses")) }; parse(text) }.getOrNull() ?: return null
        update { s }
        return s.expenses.size
    }

    private fun parse(text: String): SpendState {
        val o0 = text
        return run {
            val o = JSONObject(o0)
            val arr = o.optJSONArray("expenses") ?: JSONArray()
            val list = (0 until arr.length()).mapNotNull { i ->
                val x = arr.getJSONObject(i)
                runCatching {
                    Expense(
                        id = x.getString("id"),
                        amount = x.getDouble("amount"),
                        category = x.optString("category", "Other"),
                        note = x.optString("note", ""),
                        date = LocalDate.parse(x.getString("date")),
                        mode = x.optString("mode", "UPI"),
                        createdAt = x.optLong("createdAt", 0),
                        source = x.optString("source", "").ifBlank { null },
                        tag = x.optString("tag", ""),
                        cardId = x.optString("cardId", "").ifBlank { null },
                        autopay = x.optBoolean("autopay", false),
                    )
                }.getOrNull()
            }
            val sk = o.optJSONArray("skippedSms") ?: JSONArray()
            val rj = o.optJSONObject("payeeRules") ?: JSONObject()
            val rules = rj.keys().asSequence().associateWith { rj.getString(it) }
            val cj = o.optJSONObject("cardNames") ?: JSONObject()
            val cards = cj.keys().asSequence().associateWith { cj.getString(it) }
            val pb = o.optJSONArray("paidBills") ?: JSONArray()
            reclassify(SpendState(list, o.optLong("budget", 0), (0 until sk.length()).map { sk.getString(it) }.toSet(), o.optString("ownerName", ""), rules, cards,
                (0 until pb.length()).map { pb.getString(it) }.toSet()))
        }
    }

    private fun toJson(s: SpendState): JSONObject {
        val arr = JSONArray()
        s.expenses.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("amount", it.amount); put("category", it.category)
                put("note", it.note); put("date", it.date.toString()); put("mode", it.mode)
                put("createdAt", it.createdAt)
                it.source?.let { src -> put("source", src) }
                if (it.tag.isNotBlank()) put("tag", it.tag)
                it.cardId?.let { c -> put("cardId", c) }
                if (it.autopay) put("autopay", true)
            })
        }
        val o = JSONObject().put("version", 1).put("budget", s.budget).put("expenses", arr)
            .put("skippedSms", JSONArray(s.skippedSms.toList()))
            .put("ownerName", s.ownerName).put("payeeRules", JSONObject(s.payeeRules)).put("cardNames", JSONObject(s.cardNames))
            .put("paidBills", JSONArray(s.paidBills.toList()))
        return o
    }

    private fun save(s: SpendState) {
        val o = toJson(s)
        val tmp = File(file.parentFile, "spend.json.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) { file.writeText(o.toString()); tmp.delete() }
    }

    fun toCsv(): String {
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        return buildString {
            append("Date,Amount,Category,Note,Paid by,Tag\n")
            _state.value.expenses.sortedByDescending { it.date }.forEach {
                append("${it.date},${it.amount},${q(it.category)},${q(it.note)},${q(it.mode)},${q(it.tag)}\n")
            }
        }
    }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(ctx: Context): Store =
            instance ?: synchronized(this) { instance ?: Store(ctx.applicationContext).also { instance = it } }
    }
}
