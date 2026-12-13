package `in`.spend.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object SmsReader {
    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /** Imported entries (not yet flagged) whose SMS is an auto-debit. */
    fun autopaySources(ctx: Context, state: SpendState): Set<String> {
        val want = state.expenses.filter { !it.autopay && it.source != null }.mapNotNull { it.source }.toSet()
        if (want.isEmpty() || !hasPermission(ctx)) return emptySet()
        val out = mutableSetOf<String>()
        try {
            ctx.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("_id", "body"), null, null, "date DESC")?.use { c ->
                var n = 0
                while (c.moveToNext() && n < 8000) {
                    n++
                    val src = "sms:" + c.getLong(0)
                    if (src in want && SmsParser.isAutopay(c.getString(1) ?: "")) out += src
                }
            }
        } catch (e: Exception) {
            return emptySet()
        }
        return out
    }

    /** The original text and time of an imported SMS ("sms:<id>"), or null if it's gone or access is off. */
    fun fetch(ctx: Context, source: String): Pair<String, Long>? {
        if (!hasPermission(ctx) || !source.startsWith("sms:")) return null
        return try {
            ctx.contentResolver.query(
                Uri.parse("content://sms"), arrayOf("body", "date"), "_id = ?", arrayOf(source.removePrefix("sms:")), null,
            )?.use { c -> if (c.moveToFirst()) (c.getString(0) ?: "") to c.getLong(1) else null }
        } catch (e: Exception) {
            null
        }
    }

    /** Result of reading the inbox: new spends to review, and housekeeping for ones already added. */
    data class Scan(
        val found: List<SmsTxn> = emptyList(),
        /** New messages that repeat a payment already added: skip them quietly. */
        val skip: Set<String> = emptySet(),
        /** Added entries that turned out to be a second message for the same payment. */
        val dropExisting: Set<String> = emptySet(),
        /** Added entries whose message is an auto-debit. */
        val autopay: Set<String> = emptySet(),
        /** Added entries whose message turned out not to be a spend (ad, advance notice): remove them. */
        val invalid: Set<String> = emptySet(),
        /** Messages wrongly skipped as duplicates of an invalid entry: offer them again. */
        val unskip: Set<String> = emptySet(),
        /** Added entries dated by a late SMS's arrival: source -> (payment date, payment time). */
        val redate: Map<String, Pair<LocalDate, Long>> = emptyMap(),
        /** Added entries saved without a payee name: source -> payee read from the SMS now. */
        val renote: Map<String, String> = emptyMap(),
        /** Bills, card statements and challans found in the inbox. */
        val bills: List<Bill> = emptyList(),
    )

    /** Reads bank/UPI/card SMS since the start of last month. Runs on a background thread. */
    fun scan(ctx: Context, state: SpendState): Scan {
        if (!hasPermission(ctx)) return Scan()
        val since = LocalDate.now().withDayOfMonth(1).minusMonths(1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val imported = state.expenses.mapNotNull { it.source }.toSet()
        val notAuto = state.expenses.filter { !it.autopay }.mapNotNull { it.source }.toSet()
        val existing = mutableListOf<SmsTxn>()
        val fresh = mutableListOf<SmsTxn>()
        val autopay = mutableSetOf<String>()
        val invalid = mutableSetOf<String>()
        val skippedParsed = mutableListOf<SmsTxn>()
        val redate = mutableMapOf<String, Pair<LocalDate, Long>>()
        val dateOf = state.expenses.filter { it.source != null }.associate { it.source!! to it.date }
        val bills = mutableListOf<Bill>()
        val renote = mutableMapOf<String, String>()
        val blankNote = state.expenses.filter { it.source != null && it.note.isBlank() }.mapNotNull { it.source }.toSet()
        val paidSignals = mutableListOf<BillParser.Paid>()
        try {
            ctx.contentResolver.query(
                Uri.parse("content://sms/inbox"), arrayOf("_id", "address", "body", "date"),
                "date >= ?", arrayOf(since.toString()), "date DESC",
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow("_id"); val iAd = c.getColumnIndexOrThrow("address")
                val iBody = c.getColumnIndexOrThrow("body"); val iDate = c.getColumnIndexOrThrow("date")
                var n = 0
                while (c.moveToNext() && n < 6000) {
                    n++
                    val id = c.getLong(iId).toString()
                    val src = "sms:$id"
                    val body = c.getString(iBody) ?: continue
                    val address = c.getString(iAd)
                    BillParser.parse(id, address, body, c.getLong(iDate))?.let { bills += it }
                    BillParser.paid(address, body, c.getLong(iDate))?.let { paidSignals += it }
                    if (src in state.skippedSms) {
                        SmsParser.parse(id, c.getString(iAd), body, c.getLong(iDate))?.let { skippedParsed += it }
                        continue
                    }
                    if (src in imported) {
                        val t = SmsParser.parse(id, c.getString(iAd), body, c.getLong(iDate))
                        if (t == null) { invalid += src; continue }
                        // Entry was dated by when a late SMS arrived; move it to the payment date written in the text.
                        val arrived = Instant.ofEpochMilli(t.receivedMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                        if (t.date != arrived && dateOf[src] == arrived) redate[src] = t.date to t.millis
                        if (src in blankNote && t.merchant.isNotBlank()) renote[src] = t.merchant
                        if (src in notAuto && SmsParser.isAutopay(body)) autopay += src
                        existing += t
                        continue
                    }
                    SmsParser.parse(id, c.getString(iAd), body, c.getLong(iDate))
                        ?.let { t -> fresh += t.copy(category = classifyPayee(t.merchant, state) ?: t.category) }
                }
            }
        } catch (e: Exception) {
            return Scan()
        }
        // A real payment may have been hidden as a "duplicate" of an entry that is now known to be invalid.
        val unskip = mutableSetOf<String>()
        for (e in state.expenses.filter { it.source in invalid }) {
            skippedParsed.filter { it.amount == e.amount && kotlin.math.abs(it.millis - e.createdAt) < 15 * 60_000 }
                .forEach { t -> if (unskip.add(t.smsId)) fresh += t.copy(category = classifyPayee(t.merchant, state) ?: t.category) }
        }
        val existingIds = existing.map { it.smsId }.toSet()
        val found = mutableListOf<SmsTxn>()
        val skip = mutableSetOf<String>()
        val drop = mutableSetOf<String>()
        for (g in SmsParser.groups(existing + fresh)) {
            val old = g.filter { it.smsId in existingIds }
            if (old.isEmpty()) { found += SmsParser.merge(g); continue }
            // Keep the first entry already added; the rest are repeats of the same payment.
            drop += old.drop(1).map { it.smsId }
            skip += g.filter { it.smsId !in existingIds }.map { it.smsId }
            if (g.any { it.autopay }) autopay += old.first().smsId
        }
        return Scan(
            found.sortedByDescending { it.millis }, skip, drop, autopay - drop, invalid, unskip - skip,
            redate - drop - invalid, renote - drop - invalid, BillParser.settle(bills, paidSignals, state.expenses),
        )
    }
}
