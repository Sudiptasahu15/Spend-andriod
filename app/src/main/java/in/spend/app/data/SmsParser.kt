package `in`.spend.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** A spend found in a bank or UPI SMS, waiting for the person to confirm it. */
data class SmsTxn(
    val smsId: String,
    val amount: Double,
    val merchant: String,
    val date: LocalDate,
    val millis: Long,
    val mode: String,
    val category: String,
    val body: String,
    /** Ids of duplicate messages about the same payment, skipped together with this one. */
    val dupIds: List<String> = emptyList(),
    /** Card found in the message, e.g. "HDFC ••1234". */
    val card: String? = null,
    val autopay: Boolean = false,
    /** UPI/IMPS reference (UTR/RRN), the same in the bank's and the app's message for one payment. */
    val ref: String? = null,
    val sender: String = "",
    /** When the SMS reached the phone; [millis] is when the payment happened, read from the text when it says. */
    val receivedMillis: Long = millis,
) {
    /** The message arrived more than a day after the payment (a delayed or re-sent alert). */
    val late: Boolean get() = receivedMillis - millis > 24 * 3600_000L
}

/** Dates and times written inside bank messages: "2026-11-13:21:46:02", "13-11-26", "13/11/2026 21:46", "13-Nov-26", "13 Nov 2026". */
object SmsDates {
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private const val TIME = """(?:[\sT:,]+(?:at\s+)?(\d{1,2}):(\d{2})(?::(\d{2}))?\s*([ap]\.?m\.?)?(?![0-9]))?"""
    private val iso = Regex("""(?<![0-9])(\d{4})-(\d{2})-(\d{2})$TIME""", RegexOption.IGNORE_CASE)
    private val dmy = Regex("""(?<![0-9])(\d{1,2})[-/.](\d{1,2}|[A-Za-z]{3,9})[-/.](\d{4}|\d{2})(?![0-9])$TIME""", RegexOption.IGNORE_CASE)
    private val dMonY = Regex("""(?<![0-9])(\d{1,2})(?:st|nd|rd|th)?[ -]?([A-Za-z]{3,9})[ ,'-]*(\d{4}|\d{2})(?![0-9])$TIME""", RegexOption.IGNORE_CASE)

    private fun month(s: String): Int? = s.toIntOrNull() ?: months.indexOf(s.lowercase().take(3)).takeIf { it >= 0 }?.plus(1)

    private fun year(s: String) = s.toInt().let { if (it < 100) 2000 + it else it }

    private fun time(h: String, m: String, sec: String, ampm: String): LocalTime? {
        if (h.isEmpty()) return null
        var hh = h.toInt()
        val p = ampm.lowercase().replace(".", "")
        if (p == "pm" && hh < 12) hh += 12
        if (p == "am" && hh == 12) hh = 0
        return runCatching { LocalTime.of(hh, m.toInt(), sec.ifEmpty { "0" }.toInt()) }.getOrNull()
    }

    /** Every date (with time, when written next to it) found in [text], in order. */
    fun all(text: String): List<Pair<LocalDate, LocalTime?>> {
        val hits = mutableListOf<Triple<Int, LocalDate, LocalTime?>>()
        iso.findAll(text).forEach { m ->
            val g = m.groupValues
            runCatching { LocalDate.of(g[1].toInt(), g[2].toInt(), g[3].toInt()) }.getOrNull()
                ?.let { hits += Triple(m.range.first, it, time(g[4], g[5], g[6], g[7])) }
        }
        for (rx in listOf(dmy, dMonY)) rx.findAll(text).forEach { m ->
            if (hits.any { m.range.first in it.first..(it.first + 9) }) return@forEach
            val g = m.groupValues
            val mo = month(g[2]) ?: return@forEach
            runCatching { LocalDate.of(year(g[3]), mo, g[1].toInt()) }.getOrNull()
                ?.let { hits += Triple(m.range.first, it, time(g[4], g[5], g[6], g[7])) }
        }
        return hits.sortedBy { it.first }.map { it.second to it.third }
    }

    /** The first date in [text] that fits [ok], with its time if written. */
    fun first(text: String, ok: (LocalDate) -> Boolean): Pair<LocalDate, LocalTime?>? = all(text).firstOrNull { ok(it.first) }

    /**
     * When a payment happened: the date in the message if it has one (no later than when the SMS arrived,
     * no more than 120 days before), else when the SMS arrived.
     */
    fun paidAt(text: String, received: Long, zone: ZoneId): Long {
        val rec = Instant.ofEpochMilli(received).atZone(zone)
        val hit = first(text) { d -> !d.isAfter(rec.toLocalDate()) && !d.isBefore(rec.toLocalDate().minusDays(120)) } ?: return received
        if (hit.first == rec.toLocalDate()) {
            // Same day: trust the written time if it isn't after arrival, else keep the arrival time.
            val t = hit.second ?: return received
            val ms = LocalDateTime.of(hit.first, t).atZone(zone).toInstant().toEpochMilli()
            return if (ms <= received + 5 * 60_000) ms else received
        }
        val t = hit.second ?: rec.toLocalTime()
        return LocalDateTime.of(hit.first, t).atZone(zone).toInstant().toEpochMilli()
    }
}

object SmsParser {
    private val opt = setOf(RegexOption.IGNORE_CASE)
    private val debit = Regex("""\b(debited|debit(?:ed)? by|spent|paid|sent|withdrawn|withdrawal|purchase|txn of|transaction of|debit of|deducted|payment of)""", opt)
    /** "Dr" only counts as a debit next to an account ("A/c XX12 Dr"), never as a title ("Dr. Hasan"). */
    private val drDebit = Regex("""(?:a/?c|acct|account)[^.]{0,40}?\bdr\b(?!\.?\s+[A-Z][a-z])""", opt)
    /** Advance notices of a payment that hasn't happened yet. */
    private val future = Regex("""will be (?:auto[- ]?)?(?:debited|deducted|charged|paid|processed)|to be (?:debited|deducted|charged)|shall be (?:debited|deducted)|\bscheduled\b|pre-?debit|\bupcoming\b|due for|\breminder\b|will be presented""", opt)
    /** Marketing: recharge plans, offers, coupons. */
    private val promo = Regex("""recharge now|\benjoy\b|get up to|apply now|limited period|\bhurry\b|\bexclusive\b|%\s*off|flat \d+%|\bdiscount|\bvoucher|\bcoupon|pre-?approved|congratulations|\bt&c|\btnc\b|download the app|\bplans? (?:start|at)\b|\bott\b|\bott's\b|\bbuy now|\bshop now|\bbook now|\bvalid till\b""", opt)
    private val reject = Regex(
        """\b(otp|one time password|verification code|refund|reversal|reversed|failed|declined|unsuccessful|will be debited|to be debited|is due|due on|due date|due by|requested|collect request|requesting|mandate (?:is |has been )?(?:created|registered|set ?up|request)|create mandate|bill generated|statement|minimum amount|min amt|offer|cashback|win\b|loan|emi of .* is due|unpaid|please pay|pay at|pay now|pay or withdraw|overdue|bit\.ly|tinyurl|click here)""", opt)
    /** Payments that move money rather than spend it. */
    private val cardBill = Regex("""\bcred\b|credit card (bill|payment)|towards (your )?credit card|cc bill|card ?bill payment""", opt)
    private val selfXfer = Regex("""\bto self\b|self[- ]transfer|own account|to your (own )?a/?c\b""", opt)
    /** A spend on a credit card: says so, or reports the remaining credit limit. */
    private val creditCard = Regex("""credit card|\bcc\b|avl\.? ?(?:limit|lmt|bal)|available (?:credit )?limit|credit limit""", opt)
    private val cardDigits = Regex("""(?:card|\bcc\b)[^0-9]{0,30}?(?:x+|\*+|ending (?:with |in )?|no\.? ?|#)\s*(\d{4})\b""", opt)
    private val banks = listOf(
        "HDFC" to "HDFC", "ICICI" to "ICICI", "SBI" to "SBI", "AXIS" to "Axis", "KOTAK" to "Kotak", "KMB" to "Kotak",
        "IDFC" to "IDFC First", "YES" to "Yes Bank", "INDUS" to "IndusInd", "AMEX" to "Amex", "RBL" to "RBL",
        "AUBANK" to "AU", "ONECRD" to "OneCard", "ONECARD" to "OneCard", "HSBC" to "HSBC", "SCB" to "StanChart",
        "STANC" to "StanChart", "BOB" to "BoB", "CITI" to "Citi", "FEDERAL" to "Federal", "FEDBNK" to "Federal",
    )

    private fun bankOf(address: String): String {
        val seg = address.uppercase().split('-').filter { s -> s.count { it.isLetter() } >= 3 }.maxByOrNull { it.length } ?: address.uppercase()
        return banks.firstOrNull { seg.contains(it.first) }?.second ?: seg.take(6)
    }

    private val autopayRx = Regex("""auto ?pay|auto[- ]?debit|e-?mandate|\bmandate\b|standing instruction|\bsi\b|\bnach\b|\becs\b|recurring|\bsubscription\b""", opt)

    private val refRx = Regex("""(?:utr|rrn|ref(?:erence)?|txn|transaction)\s*(?:no\.?|number|id|#)?\s*[:.#-]?\s*([0-9]{9,18})""", opt)
    private val bare12 = Regex("""(?<![0-9])([0-9]{12})(?![0-9])""")

    fun refOf(text: String): String? = (refRx.find(text) ?: bare12.find(text))?.groupValues?.get(1)

    fun isAutopay(body: String) = autopayRx.containsMatchIn(body)

    /** Reads like a completed debit, not a reminder. */
    fun isSpendLike(text: String) = (debit.containsMatchIn(text) || drDebit.containsMatchIn(text)) && !future.containsMatchIn(text) && !Regex("""\bdue\b""", opt).containsMatchIn(text)

    private val creditOnly = Regex("""\b(credited to your|has been credited|received from|deposited)""", opt)
    private val amountRx = Regex("""(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", opt)
    private val amountRx2 = Regex("""debited (?:by|for)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", opt)
    private val merchantRxs = listOf(
        Regex("""\b(?:to|towards)\s+(?:vpa\s+)?([A-Za-z0-9][A-Za-z0-9 .&'@_\-]{1,40}?)(?=\s+(?:on|via|ref\w*|upi|using|from|for|dated|avl|avbl|txn|\(|-)\b|[.,;:(]|\s*$)""", opt),
        Regex("""\bat\s+([A-Za-z0-9][A-Za-z0-9 .&'_*\-]{1,40}?)(?=\s+(?:on|via|ref\w*|using|from|for|dated|avl|avbl|txn)\b|[.,;:(]|\s*$)""", opt),
        Regex("""[;,.]\s*([A-Za-z][A-Za-z0-9 .&'_\-]{1,30}?)\s+credited\b""", opt),
        Regex("""\binfo:?\s*(?:upi/)?([A-Za-z0-9 .&'@_/\-]{2,40})""", opt),
        Regex("""\bon\s+([A-Za-z][A-Za-z0-9 .&'_*\-]{1,40}?)(?=\.\s|\s+avl|\s+avbl|\.?\s*$)""", opt),
    )
    private val noise = setOf("your", "a/c", "ac", "account", "the", "you", "card", "upi", "mobile", "beneficiary")

    /** Senders like "AX-HDFCBK" or "JM-SBIUPI"; personal numbers are ignored. */
    fun isBankSender(address: String?): Boolean =
        address != null && address.any { it.isLetter() } && address.length in 3..20 &&
            !address.trim().uppercase().endsWith("-P") // "-P" headers are promotional by Indian SMS rules

    fun parse(id: String, address: String?, body: String, millis: Long, zone: ZoneId = ZoneId.systemDefault()): SmsTxn? {
        if (!isBankSender(address)) return null
        val text = body.replace('\n', ' ')
        if (!(debit.containsMatchIn(text) || drDebit.containsMatchIn(text))) return null
        if (reject.containsMatchIn(text) || future.containsMatchIn(text) || promo.containsMatchIn(text)) return null
        if (creditOnly.containsMatchIn(text) && !Regex("""\bdebited\b""", opt).containsMatchIn(text)) return null
        val amt = (amountRx.find(text) ?: amountRx2.find(text))?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: return null
        if (amt <= 0 || amt > 10_000_000) return null
        val lower = text.lowercase()
        val atm = "atm" in lower || "withdrawn" in lower || "withdrawal" in lower
        val merchant = if (atm) "ATM withdrawal" else merchantOf(text)
        val isCredit = !atm && !Regex("""debit card""", opt).containsMatchIn(text) && creditCard.containsMatchIn(text) &&
            ("card" in lower || Regex("""\bcc\b""", opt).containsMatchIn(text))
        val mode = when {
            atm -> "Cash"
            isCredit -> CREDIT
            "upi" in lower || "vpa" in lower || Regex("""^\s*sent (rs|inr|₹)""", opt).containsMatchIn(text) -> "UPI"
            "card" in lower -> "Card"
            else -> "Other"
        }
        val paid = SmsDates.paidAt(text, millis, zone)
        val date = Instant.ofEpochMilli(paid).atZone(zone).toLocalDate()
        val cat = when {
            selfXfer.containsMatchIn(text) -> "Self transfer"
            INVEST_RX.containsMatchIn("$merchant $text") -> "Investment"
            cardBill.containsMatchIn("$merchant $text") -> "Card bill"
            mode == "Cash" -> "Other"
            else -> guessCategory("$merchant $text")
        }
        val card = if (isCredit) bankOf(address!!) + (cardDigits.find(text)?.groupValues?.get(1)?.let { " ••$it" } ?: " card") else null
        return SmsTxn("sms:$id", amt, merchant, date, paid, mode, cat, body, card = card, autopay = isAutopay(text), ref = refOf(text), sender = address!!.uppercase().split('-').filter { s -> s.count { it.isLetter() } >= 3 }.maxByOrNull { it.length } ?: address, receivedMillis = millis)
    }

    fun merchantOf(text: String): String {
        for (rx in merchantRxs) {
            val m = rx.find(text) ?: continue
            var v = m.groupValues[1].trim()
            if (v.contains('@')) v = v.substringBefore('@')
            // Payment-gateway prefixes: "RAZ*SWIGGY", "PYU*ZOMATO" -> the merchant after the star.
            if (v.contains('*')) v = v.split('*').lastOrNull { seg -> seg.count(Char::isLetter) >= 2 } ?: v.replace("*", "")
            if (v.contains('/')) {
                v = v.split('/').map { it.trim() }
                    .filter { seg -> seg.any(Char::isLetter) && seg.lowercase() !in setOf("upi", "dr", "cr", "p2a", "p2m", "imps", "neft") }
                    .maxByOrNull { it.length } ?: ""
            }
            v = v.trim().trim('.', '-', '_')
            if (v.isEmpty() || v.lowercase() in noise || v.lowercase().startsWith("a/c") || v.all { it.isDigit() || it == 'X' || it == 'x' || it == '*' }) continue
            return v.split(' ').filter { it.isNotBlank() }.take(4).joinToString(" ")
                .replace('.', ' ').trim()
                .lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar(Char::uppercase) }
        }
        return ""
    }

    private val rules = listOf(
        "Food" to listOf("swiggy", "zomato", "restaurant", "cafe", "dominos", "domino", "pizza", "kfc", "mcdonald", "burger", "biryani", "eatsure", "starbucks", "chaayos", "haldiram", "dhaba", "bakery", "food"),
        "Groceries" to listOf("bigbasket", "blinkit", "zepto", "grofers", "dmart", "d mart", "jiomart", "reliance fresh", "more retail", "spencer", "instamart", "kirana", "supermarket", "grocery", "milk", "dairy", "vegetable"),
        "Travel" to listOf("uber", "ola", "rapido", "irctc", "metro", "redbus", "makemytrip", "goibibo", "indigo", "air india", "akasa", "spicejet", "yatra", "cleartrip", "fastag", "parking", "toll"),
        "Fuel" to listOf("petrol", "fuel", "hpcl", "bpcl", "indian oil", "iocl", "shell", "nayara", "filling station"),
        "Shopping" to listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "tata cliq", "croma", "reliance digital", "decathlon", "lifestyle", "pantaloons", "trends", "ikea"),
        "Bills" to listOf("electricity", "airtel", "jio", "vodafone", " vi ", "recharge", "broadband", "bescom", "tata power", "adani", "msedcl", "tneb", "bses", "gas", "indane", "dth", "tata play", "bill", "postpaid", "act fibernet", "insurance", "lic"),
        "Rent" to listOf("rent", "nobroker", "landlord", "maintenance", "society"),
        "Health" to listOf("pharmacy", "apollo", "medplus", "1mg", "pharmeasy", "netmeds", "hospital", "clinic", "diagnostic", "lab", "chemist", "medical"),
        "Fun" to listOf("netflix", "hotstar", "spotify", "bookmyshow", "pvr", "inox", "prime video", "youtube", "sonyliv", "zee5", "steam", "playstation", "gaming"),
        "Education" to listOf("school", "college", "university", "fees", "udemy", "coursera", "byju", "unacademy", "tuition", "books"),
    )

    fun guessCategory(s: String): String {
        val l = " " + s.lowercase() + " "
        return rules.firstOrNull { (_, keys) -> keys.any { it in l } }?.first ?: "Other"
    }

    /**
     * One payment often produces two messages (bank + UPI app, or bank + AutoPay notice).
     * Same amount and: the same reference number, or within 15 minutes, or the same day from
     * different senders when one of them is an auto-pay.
     */
    fun samePayment(a: SmsTxn, b: SmsTxn): Boolean {
        if (a.amount != b.amount) return false
        if (a.ref != null && b.ref != null) return a.ref == b.ref
        if (kotlin.math.abs(a.millis - b.millis) < 15 * 60_000) return true
        // A late or re-sent alert for a payment already seen: same day, same card or payee.
        if ((a.late || b.late) && a.date == b.date && ((a.card != null && a.card == b.card) || (a.merchant.isNotEmpty() && a.merchant == b.merchant))) return true
        return a.date == b.date && a.sender != b.sender && (a.autopay || b.autopay)
    }

    /** Groups messages about the same payment; each group's first item is the earliest. */
    fun groups(list: List<SmsTxn>): List<List<SmsTxn>> {
        val out = mutableListOf<MutableList<SmsTxn>>()
        for (t in list.sortedBy { it.millis }) {
            val g = out.firstOrNull { grp -> grp.any { samePayment(it, t) } }
            if (g == null) out += mutableListOf(t) else g += t
        }
        return out
    }

    /** Keeps one per payment, carrying the best details from its duplicates. */
    fun dedupe(list: List<SmsTxn>): List<SmsTxn> = groups(list).map { g -> merge(g) }.sortedByDescending { it.millis }

    fun merge(g: List<SmsTxn>): SmsTxn {
        val o = g.first()
        val rest = g.drop(1)
        return o.copy(
            dupIds = o.dupIds + rest.map { it.smsId } + rest.flatMap { it.dupIds },
            merchant = o.merchant.ifEmpty { rest.firstOrNull { it.merchant.isNotEmpty() }?.merchant ?: "" },
            category = if (o.category == "Other") rest.firstOrNull { it.category != "Other" }?.category ?: "Other" else o.category,
            autopay = g.any { it.autopay },
            card = o.card ?: rest.firstNotNullOfOrNull { it.card },
            ref = o.ref ?: rest.firstNotNullOfOrNull { it.ref },
        )
    }
}
