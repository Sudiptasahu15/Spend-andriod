package `in`.spend.app.data

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToLong

val CATEGORIES = listOf(
    "Food" to 0xFFF2994A, "Groceries" to 0xFF27AE60, "Travel" to 0xFF2F80ED, "Fuel" to 0xFFE2A100,
    "Shopping" to 0xFF9B51E0, "Bills" to 0xFF00A3A3, "Rent" to 0xFF8D6E63, "Health" to 0xFFE5484D,
    "Fun" to 0xFFE84393, "Education" to 0xFF5B6CF0, "Family" to 0xFF6BAA2E, "Other" to 0xFF7C8A84,
    "Investment" to 0xFF0E9F6E, "Self transfer" to 0xFF9AA5A0, "Card bill" to 0xFF9AA5A0,
)

/** Saving, not spending: digital gold, SIPs, mutual funds, brokers, NPS/PPF. */
val INVEST_RX = Regex(
    """safe ?gold|digi(?:tal)? ?gold|augmont|mmtc|\bjar\b|mutual fund|\bsip\b|groww|zerodha|kuvera|indmoney|paytm money|\bcoin by|\bnps\b|\bppf\b|bse star|\bcams\b|kfin|upstox|angel one|smallcase|recurring deposit""",
    RegexOption.IGNORE_CASE,
)

/** Money moved or saved, not spent: shown in lists but left out of every total. */
val NOT_SPEND = setOf("Investment", "Self transfer", "Card bill")
fun Expense.counts() = category !in NOT_SPEND
fun List<Expense>.spends() = filter { it.counts() }
val PAY_MODES = listOf("UPI", "Credit card", "Card", "Cash", "Other")
const val CREDIT = "Credit card"
private val FIXED = setOf("Rent", "Bills", "Education", "Health")

fun categoryColor(c: String): Long = CATEGORIES.firstOrNull { it.first == c }?.second ?: 0xFF7C8A84

private val inrFmt: NumberFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply {
    maximumFractionDigits = 0; minimumFractionDigits = 0
}
fun inr(v: Double): String = inrFmt.format(v.roundToLong())

fun List<Expense>.total() = filter { it.counts() }.sumOf { it.amount }
fun List<Expense>.inMonth(ym: YearMonth, upToDay: Int = 31) =
    filter { YearMonth.from(it.date) == ym && it.date.dayOfMonth <= upToDay }
fun List<Expense>.byCategory(): Map<String, Double> =
    filter { it.counts() }.groupBy { it.category }.mapValues { (_, v) -> v.total() }

enum class Tone { WARN, GOOD, INFO }
data class Tip(val tone: Tone, val title: String, val body: String)

/** Simple, explainable rules over the person's own entries. */
fun buildTips(entries: List<Expense>, budget: Long, today: LocalDate = LocalDate.now()): List<Tip> {
    val all = entries.spends()
    val ym = YearMonth.from(today)
    val day = today.dayOfMonth
    val days = ym.lengthOfMonth()
    val prev = ym.minusMonths(1)
    val mon = all.inMonth(ym, day)
    if (mon.isEmpty()) return listOf(Tip(Tone.INFO, "Add a few expenses first", "Suggestions appear once there is some spending this month."))
    val prevSame = all.inMonth(prev, minOf(day, prev.lengthOfMonth()))
    val prevFull = all.inMonth(prev)
    val spent = mon.total()
    val avg = spent / day
    val proj = avg * days
    val tips = mutableListOf<Tip>()
    val daysLeftIncl = days - day + 1

    if (budget > 0) {
        val expected = budget.toDouble() * day / days
        val left = budget - spent
        when {
            spent > budget -> tips += Tip(Tone.WARN, "Over this month's budget",
                "You've spent ${inr(spent)} against ${inr(budget.toDouble())}. Keep the remaining ${days - day} days to essentials.")
            spent > expected * 1.1 -> tips += Tip(Tone.WARN, "${inr(spent - expected)} ahead of your budget pace",
                "By today you'd ideally have spent about ${inr(expected)}. To finish within ${inr(budget.toDouble())}, keep to ${inr(left / daysLeftIncl)} a day from now.")
            else -> tips += Tip(Tone.GOOD, "On track with your budget",
                "You can spend about ${inr(left / daysLeftIncl)} a day and still finish within ${inr(budget.toDouble())}.")
        }
    } else {
        val pf = prevFull.total()
        tips += Tip(Tone.INFO, "Set a monthly budget",
            if (pf > 0) "Last month you spent ${inr(pf)}. A budget about 10% lower, ${inr(((pf * 0.9) / 500).roundToLong() * 500.0)}, is a realistic first target."
            else "A budget lets the app tell you how much you can spend each day.")
    }
    if (day >= 5) tips += Tip(if (budget in 1 until proj.toLong()) Tone.WARN else Tone.INFO,
        "Month-end estimate: ${inr(proj)}", "At your current average of ${inr(avg)} a day.")

    val bc = mon.byCategory(); val pc = prevSame.byCategory()
    bc.map { (c, v) -> Triple(c, v, pc[c] ?: 0.0) }
        .filter { (_, v, p) -> p > 0 && v > p * 1.25 && v - p >= 500 }
        .sortedByDescending { (_, v, p) -> v - p }.take(2)
        .forEach { (c, v, p) ->
            tips += Tip(Tone.WARN, "$c is up ${((v - p) / p * 100).roundToLong()}%",
                "${inr(v)} so far vs ${inr(p)} by the same day last month, ${inr(v - p)} more.")
        }
    pc.filter { (c, p) -> p >= 500 && (bc[c] ?: 0.0) < p * 0.75 }
        .maxByOrNull { (c, p) -> p - (bc[c] ?: 0.0) }
        ?.let { (c, p) ->
            val now = bc[c] ?: 0.0
            tips += Tip(Tone.GOOD, "Less on $c than last month", "${inr(now)} vs ${inr(p)} by this point. That's ${inr(p - now)} saved.")
        }
    bc.filterKeys { it !in FIXED }.maxByOrNull { it.value }?.let { (c, v) ->
        if (v / spent > 0.3) tips += Tip(Tone.INFO, "$c is your biggest flexible spend",
            "It's ${(v / spent * 100).roundToLong()}% of this month. Cutting it by a fifth would save about ${inr(v / day * days * 0.2)} this month.")
    }
    val small = mon.filter { it.amount < 200 }
    if (small.size >= 8) tips += Tip(Tone.INFO, "${small.size} small spends add up to ${inr(small.total())}",
        "Under ₹200 each: chai, snacks, autos, small orders. Easy to miss, worth watching.")
    val delivery = Regex("swiggy|zomato|domino|kfc|mcdonald|eat ?sure|zepto caf", RegexOption.IGNORE_CASE)
    val fd = mon.filter { delivery.containsMatchIn(it.note) }
    if (fd.size >= 3) tips += Tip(Tone.INFO, "Food delivery: ${fd.size} orders, ${inr(fd.total())}",
        "Cooking even two of these meals a week at home usually saves a few hundred rupees.")

    val perDay = mon.groupBy { it.date }.mapValues { it.value.total() }
    var we = 0.0; var wen = 0; var wd = 0.0; var wdn = 0
    for (d in 1..day) {
        val dt = ym.atDay(d); val v = perDay[dt] ?: 0.0
        if (dt.dayOfWeek == DayOfWeek.SATURDAY || dt.dayOfWeek == DayOfWeek.SUNDAY) { we += v; wen++ } else { wd += v; wdn++ }
    }
    if (wen > 0 && wdn > 0 && we / wen > 1.5 * (wd / wdn) && we / wen - wd / wdn > 300)
        tips += Tip(Tone.INFO, "Weekends cost more", "About ${inr(we / wen)} a day on weekends vs ${inr(wd / wdn)} on weekdays.")
    val noSpend = day - perDay.size
    tips += Tip(if (noSpend >= 3) Tone.GOOD else Tone.INFO,
        "$noSpend no-spend day${if (noSpend == 1) "" else "s"} this month",
        if (noSpend >= 3) "Nice. Each one helps the month total." else "Try one no-spend day a week: plan meals and skip small top-ups.")
    mon.maxByOrNull { it.amount }?.takeIf { it.category != "Rent" }?.let {
        tips += Tip(Tone.INFO, "Biggest expense: ${inr(it.amount)}",
            "${it.category}${if (it.note.isNotBlank()) ", " + it.note else ""} on ${it.date.dayOfMonth} ${it.date.month.name.lowercase().replaceFirstChar(Char::uppercase).take(3)}.")
    }
    return tips
}
