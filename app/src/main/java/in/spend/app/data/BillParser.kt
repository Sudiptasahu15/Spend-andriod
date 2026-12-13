package `in`.spend.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A bill to pay, found in an SMS: card statement, electricity bill, traffic challan, other dues. */
data class Bill(
    val smsId: String,
    val kind: String,
    val title: String,
    val amount: Double?,
    val minDue: Double? = null,
    val dueDate: LocalDate? = null,
    val receivedMillis: Long,
    val body: String,
    /** Same payee or account across months; only the newest bill per key is kept. */
    val key: String,
    /** Card id like "HDFC ••1336", for card statements. */
    val card: String? = null,
) {
    val received: LocalDate get() = Instant.ofEpochMilli(receivedMillis).atZone(ZoneId.systemDefault()).toLocalDate()
}

object BillParser {
    const val CARD = "Credit card"
    const val POWER = "Electricity"
    const val CHALLAN = "Challan"
    const val OTHER = "Bill"

    private val opt = setOf(RegexOption.IGNORE_CASE)
    private val junk = Regex("""\b(otp|one time password|verification code)\b""", opt)
    private val promo = Regex("""\bpre-?approved|apply now|\boffer\b|cashback|\bvoucher|\bcoupon|congratulations|\bloan of\b|\bwin\b|limit (?:increase|enhance)|upgrade your""", opt)
    private val paidRx = Regex("""payment (?:of .{0,30})?(?:has been |is )?received|received (?:your |a )?payment|thank you for (?:the |your )?payment|(?:has been|was|is) (?:successfully )?paid|payment (?:is |was )?successful|paid successfully|credited to your (?:credit )?card|towards your (?:credit )?card""", opt)
    private val cardRx = Regex("""credit card|\bcard\b.{0,25}(?:x+|\*+|ending|xx)\s*\d{4}|\bcc\b""", opt)
    private val cardDue = Regex("""statement|total (?:amount |amt\.? )?due|\btad\b|min(?:imum)?\.? (?:amount |amt\.? )?due|\bmad\b|payment due|due date|is due|due on|due by""", opt)
    private val powerRx = Regex("""electricity|\bpower\b|\benergy\b|\bkwh\b|units? consumed|bescom|msedcl|mahavitaran|tneb|tangedco|\bbses\b|tata power|adani electricity|wbsedcl|\bcesc\b|tpddl|uppcl|pspcl|jvvnl|avvnl|jdvvnl|apspdcl|tsspdcl|kseb|torrent power|\bdhbvn|\buhbvn|\bmpez|\bcspdcl|\bnbpdcl|\bsbpdcl|\btpcodl|\bdiscom""", opt)
    private val billWord = Regex("""\bbill\b|\bdue\b|payable|amount""", opt)
    private val challanRx = Regex("""challan|traffic (?:violation|offen[cs]e)|echallan|parivahan""", opt)
    private val otherDue = Regex("""(?:\bbill\b|\bemi\b|premium|\bdues?\b).{0,80}(?:due (?:date|on|by)|is due|pay (?:by|before)|last date)|(?:due (?:date|on|by)|is due|pay by|last date).{0,80}(?:\bbill\b|\bemi\b|premium)""", opt)

    private val amt = """(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private val totalRx = Regex("""(?:total (?:amount |amt\.? )?due|\btad\b|total (?:outstanding|dues?)|bill amount|bill amt|amount (?:payable|due)|amt (?:payable|due)|net payable|challan amount|fine(?: amount)?|penalty)[^0-9₹]{0,20}?$amt|$amt[^.]{0,25}?(?:is due|due (?:on|by|date))""", opt)
    private val minRx = Regex("""(?:min(?:imum)?\.? (?:amount |amt\.? )?due|\bmad\b)[^0-9₹]{0,20}?$amt""", opt)
    private val anyAmt = Regex(amt, opt)
    private val dueAt = Regex("""due (?:date|on|by)|pay (?:by|before|on or before)|last date|payable by|before""", opt)
    private val cardDigits = Regex("""(?:card|\bcc\b)[^0-9]{0,30}?(?:x+|\*+|ending (?:with |in )?|no\.? ?|#)\s*(\d{4})\b""", opt)
    private val vehicle = Regex("""\b([A-Z]{2}[ -]?\d{1,2}[ -]?[A-Z]{0,2}[ -]?[A-Z]{0,3}[ -]?\d{4})\b""")
    private val challanNo = Regex("""challan (?:no\.?|number|#)\s*[:.-]?\s*([A-Z0-9]{8,24})""", opt)
    private val consumerNo = Regex("""(?:consumer|ca|account|a/c|k)\s*(?:no\.?|number|id)?\s*[:.-]?\s*([0-9]{6,15})""", opt)
    private val providers = listOf(
        "bescom" to "BESCOM", "msedcl" to "MSEDCL", "mahavitaran" to "MSEDCL", "tneb" to "TNEB", "tangedco" to "TNEB",
        "bses" to "BSES", "tata power" to "Tata Power", "adani" to "Adani Electricity", "wbsedcl" to "WBSEDCL",
        "cesc" to "CESC", "tpddl" to "Tata Power DDL", "uppcl" to "UPPCL", "pspcl" to "PSPCL", "kseb" to "KSEB",
        "torrent" to "Torrent Power", "tpcodl" to "TPCODL", "apspdcl" to "APSPDCL", "tsspdcl" to "TSSPDCL",
    )
    private val banks = listOf(
        "HDFC" to "HDFC", "ICICI" to "ICICI", "SBI" to "SBI", "AXIS" to "Axis", "KOTAK" to "Kotak", "IDFC" to "IDFC First",
        "INDUS" to "IndusInd", "AMEX" to "Amex", "RBL" to "RBL", "AUBANK" to "AU", "ONECRD" to "OneCard", "ONECARD" to "OneCard",
        "HSBC" to "HSBC", "SCB" to "StanChart", "BOB" to "BoB", "CITI" to "Citi", "FEDERAL" to "Federal", "YES" to "Yes Bank",
    )

    private fun senderName(address: String): String =
        address.uppercase().split('-').filter { s -> s.count { it.isLetter() } >= 3 }.maxByOrNull { it.length } ?: address.uppercase()

    private fun bankOf(address: String): String { val s = senderName(address); return banks.firstOrNull { s.contains(it.first) }?.second ?: s.take(6) }

    private fun money(s: String?) = s?.replace(",", "")?.toDoubleOrNull()?.takeIf { it > 0 && it < 10_000_000 }

    private fun dueDate(text: String, received: LocalDate): LocalDate? {
        val ok = { d: LocalDate -> !d.isBefore(received.minusDays(15)) && !d.isAfter(received.plusDays(120)) }
        dueAt.findAll(text).forEach { m ->
            SmsDates.first(text.substring(m.range.last + 1).take(40), ok)?.let { return it.first }
        }
        // No "due" keyword next to a date: take the latest future-looking date in the message.
        return SmsDates.all(text).map { it.first }.filter { ok(it) && !it.isBefore(received) }.maxOrNull()
    }

    fun parse(id: String, address: String?, body: String, millis: Long): Bill? {
        if (!SmsParser.isBankSender(address)) return null
        val text = body.replace('\n', ' ')
        if (junk.containsMatchIn(text) || promo.containsMatchIn(text) || paidRx.containsMatchIn(text)) return null
        val rec = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        val total = money(totalRx.find(text)?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } })
        val anyAmount = money(anyAmt.find(text)?.groupValues?.get(1))
        val due = dueDate(text, rec)
        val sender = senderName(address!!)
        return when {
            challanRx.containsMatchIn(text) && (anyAmount != null) -> {
                val v = vehicle.find(text)?.groupValues?.get(1)?.replace(Regex("[ -]"), "")
                val no = challanNo.find(text)?.groupValues?.get(1)
                Bill("sms:$id", CHALLAN, "Traffic challan" + (v?.let { " · $it" } ?: ""), total ?: anyAmount, null, due, millis, body,
                    key = "challan:" + (no ?: "$v:${total ?: anyAmount}"))
            }
            cardRx.containsMatchIn(text) && cardDue.containsMatchIn(text) && (total != null || anyAmount != null) -> {
                val card = bankOf(address) + (cardDigits.find(text)?.groupValues?.get(1)?.let { " ••$it" } ?: " card")
                Bill("sms:$id", CARD, "$card bill", total ?: anyAmount, money(minRx.find(text)?.groupValues?.get(1)), due, millis, body,
                    key = "card:$card", card = card)
            }
            powerRx.containsMatchIn(text) && billWord.containsMatchIn(text) && (total ?: anyAmount) != null -> {
                val l = text.lowercase()
                val name = providers.firstOrNull { it.first in l }?.second ?: "Electricity"
                val ca = consumerNo.find(text)?.groupValues?.get(1)
                Bill("sms:$id", POWER, if (name == "Electricity") "Electricity bill" else "$name electricity", total ?: anyAmount, null, due, millis, body,
                    key = "power:${ca ?: name}")
            }
            otherDue.containsMatchIn(text) && due != null && (total ?: anyAmount) != null && !SmsParser.isSpendLike(text) -> {
                val l = text.lowercase()
                val what = when { "emi" in l -> "EMI"; "premium" in l -> "Insurance premium"; else -> "Bill" }
                Bill("sms:$id", OTHER, "${sender.lowercase().replaceFirstChar(Char::uppercase)} · $what", total ?: anyAmount, null, due, millis, body,
                    key = "other:$sender:$what")
            }
            else -> null
        }
    }

    /** A "payment received" message: settles a bill for that card or biller. */
    data class Paid(val card: String?, val sender: String, val amount: Double?, val millis: Long, val challan: Boolean, val power: Boolean)

    fun paid(address: String?, body: String, millis: Long): Paid? {
        if (!SmsParser.isBankSender(address)) return null
        val text = body.replace('\n', ' ')
        if (!paidRx.containsMatchIn(text) || junk.containsMatchIn(text)) return null
        val card = if (cardRx.containsMatchIn(text)) bankOf(address!!) + (cardDigits.find(text)?.groupValues?.get(1)?.let { " ••$it" } ?: " card") else null
        return Paid(card, senderName(address!!), money(anyAmt.find(text)?.groupValues?.get(1)), millis,
            challanRx.containsMatchIn(text), powerRx.containsMatchIn(text))
    }

    /**
     * Keeps the newest bill per card or biller, and drops those already paid: a "payment received" SMS
     * after the bill, or a card-bill / bill payment in the app's entries of about that amount.
     */
    fun settle(bills: List<Bill>, paid: List<Paid>, expenses: List<Expense>): List<Bill> {
        val newest = bills.groupBy { it.key }.values.map { g -> g.maxBy { it.receivedMillis } }
        return newest.filterNot { b ->
            val amount = b.amount
            val byMsg = paid.any { p ->
                p.millis > b.receivedMillis && when (b.kind) {
                    CARD -> p.card != null && (p.card == b.card || (p.card.endsWith(" card") && p.card.substringBefore(" ") == b.card?.substringBefore(" ")))
                    CHALLAN -> p.challan && (amount == null || p.amount == null || p.amount == amount)
                    POWER -> p.power && (amount == null || p.amount == null || kotlin.math.abs(p.amount - amount) < 1)
                    else -> p.sender == b.key.split(':').getOrNull(1)
                }
            }
            val byEntry = amount != null && expenses.any { e ->
                !e.date.isBefore(b.received) && when (b.kind) {
                    CARD -> e.category == "Card bill" && (kotlin.math.abs(e.amount - amount) < 1 || (b.minDue != null && kotlin.math.abs(e.amount - b.minDue) < 1))
                    else -> kotlin.math.abs(e.amount - amount) < 1
                }
            }
            byMsg || byEntry
        }
    }

    /** Bills still to pay, soonest first: not marked paid, and due within the last week or later (or recent, if no due date). */
    fun upcoming(bills: List<Bill>, paidIds: Set<String>, today: LocalDate = LocalDate.now()): List<Bill> =
        bills.filter { it.smsId !in paidIds }
            .filter { b -> b.dueDate?.let { !it.isBefore(today.minusDays(7)) } ?: !b.received.isBefore(today.minusDays(30)) }
            .sortedWith(compareBy<Bill> { it.dueDate ?: it.received.plusDays(30) })
}
