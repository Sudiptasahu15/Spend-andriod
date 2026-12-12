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
)

data class SpendState(val expenses: List<Expense> = emptyList(), val budget: Long = 0)

/** Keeps every expense in one JSON file in the app's private storage. */
class Store private constructor(context: Context) {
    private val file = File(context.filesDir, "spend.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<SpendState> = _state.asStateFlow()

    fun upsert(e: Expense) = update { s ->
        val rest = s.expenses.filterNot { it.id == e.id }
        s.copy(expenses = rest + e)
    }

    fun delete(id: String) = update { s -> s.copy(expenses = s.expenses.filterNot { it.id == id }) }

    fun setBudget(b: Long) = update { it.copy(budget = b.coerceAtLeast(0)) }

    private fun update(f: (SpendState) -> SpendState) {
        val next = f(_state.value)
        _state.value = next
        scope.launch { mutex.withLock { save(next) } }
    }

    private fun load(): SpendState = try {
        if (!file.exists()) SpendState() else {
            val o = JSONObject(file.readText())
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
                    )
                }.getOrNull()
            }
            SpendState(list, o.optLong("budget", 0))
        }
    } catch (e: Exception) {
        SpendState()
    }

    private fun save(s: SpendState) {
        val arr = JSONArray()
        s.expenses.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("amount", it.amount); put("category", it.category)
                put("note", it.note); put("date", it.date.toString()); put("mode", it.mode)
                put("createdAt", it.createdAt)
            })
        }
        val o = JSONObject().put("version", 1).put("budget", s.budget).put("expenses", arr)
        val tmp = File(file.parentFile, "spend.json.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) { file.writeText(o.toString()); tmp.delete() }
    }

    fun toCsv(): String {
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        return buildString {
            append("Date,Amount,Category,Note,Paid by\n")
            _state.value.expenses.sortedByDescending { it.date }.forEach {
                append("${it.date},${it.amount},${q(it.category)},${q(it.note)},${q(it.mode)}\n")
            }
        }
    }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(ctx: Context): Store =
            instance ?: synchronized(this) { instance ?: Store(ctx.applicationContext).also { instance = it } }
    }
}
