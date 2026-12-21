package `in`.spend.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToLong

/** OpenAI settings kept in the app's private preferences. Only spending summaries are ever sent, never SMS text. */
object AiSettings {
    const val DEFAULT_MODEL = "gpt-4o-mini"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ai", Context.MODE_PRIVATE)
    fun key(ctx: Context): String = prefs(ctx).getString("key", "") ?: ""
    fun model(ctx: Context): String = (prefs(ctx).getString("model", "") ?: "").ifBlank { DEFAULT_MODEL }
    fun save(ctx: Context, key: String, model: String) =
        prefs(ctx).edit().putString("key", key.trim()).putString("model", model.trim()).apply()
}

enum class AiScope { DAY, MONTH }

private fun r(v: Double) = "₹" + v.roundToLong()

/** A compact, anonymous summary of the person's spending for the model to read. */
fun aiSummary(s: SpendState, scope: AiScope, today: LocalDate = LocalDate.now()): String = buildString {
    val ym = YearMonth.from(today)
    val prev = ym.minusMonths(1)
    val all = s.expenses.filter { !it.date.isAfter(today) }
    val mon = all.inMonth(ym)
    val prevSame = all.inMonth(prev, minOf(today.dayOfMonth, prev.lengthOfMonth()))
    val prevFull = all.inMonth(prev)
    fun cats(l: List<Expense>) = l.byCategory().entries.sortedByDescending { it.value }.joinToString { "${it.key} ${r(it.value)}" }
    fun payees(l: List<Expense>, n: Int) = l.spends().filter { it.note.isNotBlank() }.groupBy { it.note.trim() }
        .mapValues { it.value.total() to it.value.size }.entries.sortedByDescending { it.value.first }.take(n)
        .joinToString { "${it.key} ${r(it.value.first)} (${it.value.second}x)" }

    appendLine("Currency: Indian rupees. Today: $today (${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}), day ${today.dayOfMonth} of ${ym.lengthOfMonth()}.")
    if (s.budget > 0) appendLine("Monthly budget: ${r(s.budget.toDouble())}.")
    appendLine("This month so far: ${r(mon.total())} across ${mon.spends().size} spends. Same days last month: ${r(prevSame.total())}. Last month full: ${r(prevFull.total())}.")
    appendLine("This month by category: ${cats(mon)}.")
    appendLine("Last month same days by category: ${cats(prevSame)}.")

    if (scope == AiScope.DAY) {
        val day = all.filter { it.date == today }.spends()
        appendLine()
        appendLine("TODAY's spends (${r(day.total())}):")
        if (day.isEmpty()) appendLine("- none yet")
        day.forEach { appendLine("- ${r(it.amount)} ${it.category}${if (it.note.isNotBlank()) " at ${it.note}" else ""} via ${it.mode}${if (it.autopay) " (auto pay)" else ""}") }
        val last7 = (1..7).map { today.minusDays(it.toLong()) }
        appendLine("Previous 7 days totals: " + last7.joinToString { d -> "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${r(all.filter { it.date == d }.total())}" })
        appendLine("Average per day this month: ${r(mon.total() / today.dayOfMonth)}.")
    } else {
        val sp = mon.spends()
        appendLine()
        appendLine("Top payees this month: ${payees(mon, 10)}.")
        appendLine("By payment mode: " + sp.groupBy { it.mode }.mapValues { it.value.total() }.entries.joinToString { "${it.key} ${r(it.value)}" } + ".")
        appendLine("Auto pay total: ${r(sp.filter { it.autopay }.total())}. Credit card total: ${r(sp.filter { it.mode == CREDIT }.total())}.")
        val wk = sp.groupBy { it.date.dayOfWeek.value >= 6 }
        appendLine("Weekend spend: ${r(wk[true].orEmpty().total())}, weekday spend: ${r(wk[false].orEmpty().total())}.")
        appendLine("Small spends under ₹200: ${sp.count { it.amount < 200 }} adding up to ${r(sp.filter { it.amount < 200 }.sumOf { it.amount })}.")
        appendLine("Saved/invested this month (not spending): ${r(mon.filter { it.category == "Investment" }.sumOf { it.amount })}.")
    }
}

private const val SYSTEM = """You are a friendly, practical money coach inside an Indian expense-tracking app called SmartSpend.
Read the spending summary and reply in simple English, under 180 words, using this format:
A one-line verdict.
**What stood out** – 2 or 3 short bullets with real numbers from the data.
**Try this** – 2 or 3 specific, doable suggestions with a rupee amount they could save.
Never invent numbers that are not in the data. Don't lecture. No investment product recommendations."""

/** Asks OpenAI for an analysis. Returns the text, or throws with a readable message. */
suspend fun askAi(ctx: Context, s: SpendState, scope: AiScope): String = withContext(Dispatchers.IO) {
    val key = AiSettings.key(ctx)
    require(key.isNotBlank()) { "Add your OpenAI API key in Settings first." }
    val ask = if (scope == AiScope.DAY) "Analyse my spending TODAY and suggest how to do better tomorrow." else "Analyse my spending THIS MONTH and suggest improvements for the rest of the month."
    val body = JSONObject()
        .put("model", AiSettings.model(ctx))
        .put("messages", JSONArray()
            .put(JSONObject().put("role", "system").put("content", SYSTEM))
            .put(JSONObject().put("role", "user").put("content", ask + "\n\n" + aiSummary(s, scope))))
    val con = (URL("https://api.openai.com/v1/chat/completions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; doOutput = true; connectTimeout = 20000; readTimeout = 60000
        setRequestProperty("Authorization", "Bearer $key")
        setRequestProperty("Content-Type", "application/json")
    }
    try {
        con.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = con.responseCode
        val text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull()
            error(when (code) {
                401 -> "OpenAI rejected the API key. Check it in Settings."
                429 -> "OpenAI says the limit or credit is used up. ${msg ?: ""}".trim()
                else -> "OpenAI error $code. ${msg ?: ""}".trim()
            })
        }
        JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
    } catch (e: java.io.IOException) {
        error("Couldn't reach OpenAI. Check your internet connection.")
    } finally {
        con.disconnect()
    }
}
