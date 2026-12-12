package `in`.spend.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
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

    /**
     * Debit transactions from bank/UPI SMS since the start of last month that are not
     * already imported or skipped. Runs on a background thread.
     */
    fun findNew(ctx: Context, state: SpendState): List<SmsTxn> {
        if (!hasPermission(ctx)) return emptyList()
        val since = LocalDate.now().withDayOfMonth(1).minusMonths(1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val known = state.expenses.mapNotNull { it.source }.toSet() + state.skippedSms
        val found = mutableListOf<SmsTxn>()
        try {
            ctx.contentResolver.query(
                Uri.parse("content://sms/inbox"), arrayOf("_id", "address", "body", "date"),
                "date >= ?", arrayOf(since.toString()), "date DESC",
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow("_id"); val iAd = c.getColumnIndexOrThrow("address")
                val iBody = c.getColumnIndexOrThrow("body"); val iDate = c.getColumnIndexOrThrow("date")
                var n = 0
                while (c.moveToNext() && n < 5000) {
                    n++
                    val id = c.getLong(iId).toString()
                    if ("sms:$id" in known) continue
                    SmsParser.parse(id, c.getString(iAd), c.getString(iBody) ?: continue, c.getLong(iDate))?.let { t -> found += t.copy(category = classifyPayee(t.merchant, state) ?: t.category) }
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return SmsParser.dedupe(found)
    }
}
