import `in`.spend.app.data.*
import java.time.*
fun ms(s: String) = LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun main() {
    val z = ZoneId.systemDefault()
    val t = SmsParser.parse("1", "AX-HDFCBK-S", "Rs.1382 spent on HDFC Bank Card x1336 at RAZ*SWIGGY on 2026-11-13:21:46:02.Not U? To Block & Reissue Call 18002586161/SMS BLOCK CC 1336 to 7308080808", ms("2026-12-12T04:01:00"))!!
    println("${t.merchant} ${t.date} ${Instant.ofEpochMilli(t.millis).atZone(z)} late=${t.late} cat=${t.category} card=${t.card}")
    val u = SmsParser.parse("2", "VM-SBIUPI", "Dear UPI user A/C X1234 debited by 250.0 on date 12Dec26 trf to ZOMATO Refno 434512345678", ms("2026-12-12T13:05:00"))
    println("${u?.merchant} ${u?.date} ${u?.let{Instant.ofEpochMilli(it.millis).atZone(z)}}")
    val v = SmsParser.parse("3", "AD-ICICIB", "INR 499.00 spent using ICICI Bank Card XX4455 on 10-Dec-26 on AMAZON. Avl Limit: INR 1,20,000.00", ms("2026-12-10T19:00:00"))
    println("${v?.merchant} ${v?.date} ${v?.let{Instant.ofEpochMilli(it.millis).atZone(z)}}")
    val orig = SmsParser.parse("4", "AX-HDFCBK-S", "Rs.1382 spent on HDFC Bank Card x1336 at RAZ*SWIGGY on 2026-11-13:21:46:02.Not U?", ms("2026-11-13T21:46:10"))!!
    println("dup: " + SmsParser.samePayment(orig, t))
    val bills = listOf(
        "VM-HDFCBK" to "Your HDFC Bank Credit Card xx1336 statement is generated. Total Amt Due: Rs.12,345.60, Min Amt Due: Rs.620 Payment Due Date: 02-Jan-2027.",
        "JD-ICICIB" to "ICICI Bank Credit Card XX4455 Statement: Total Amount due INR 8,200.00; Minimum amount due INR 410.00 is due by 05/01/2027.",
        "VK-BESCOM" to "Dear Consumer, your electricity bill for Acct No 1234567890 for Nov-2026 is Rs. 1,840.00. Due date 28-12-2026. Pay online at bescom.co.in",
        "VM-WBSEDC" to "WBSEDCL: Bill amount Rs 2230 for consumer ID 412345678 is due on 30.12.2026.",
        "JM-ECHALN" to "A challan no. DL12345678901234 has been issued for vehicle DL 3C AB 1234 for traffic violation. Challan amount Rs.500. Pay at echallan.parivahan.gov.in",
        "AD-AIRTEL" to "Your Airtel postpaid bill of Rs 599 is due on 20-12-2026. Pay now.",
        "AX-HDFCBK" to "Your OTP for payment is 123456",
        "AX-HDFCBK" to "Payment of Rs.12,345.60 received towards your HDFC Bank Credit Card xx1336. Thank you.",
    )
    val r = ms("2026-12-12T10:00:00")
    val parsed = bills.mapIndexedNotNull { i, (a, b) -> BillParser.parse("b$i", a, b, r + i) }
    parsed.forEach { println("BILL ${it.kind} | ${it.title} | ${it.amount} min=${it.minDue} due=${it.dueDate} key=${it.key}") }
    val paid = bills.mapNotNull { (a, b) -> BillParser.paid(a, b, r + 100) }
    println("paid signals: $paid")
    println("after settle: " + BillParser.settle(parsed, paid, emptyList()).map { it.title })
    println(SmsDates.all("on 13 Nov 2026 at 9:46 pm and 05/01/27"))
}
