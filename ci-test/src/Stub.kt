package `in`.spend.app.data
import java.time.LocalDate
data class Expense(val id: String = "x", val amount: Double, val category: String, val note: String, val date: LocalDate, val mode: String, val createdAt: Long = 0, val source: String? = null, val tag: String = "", val cardId: String? = null, val autopay: Boolean = false)
