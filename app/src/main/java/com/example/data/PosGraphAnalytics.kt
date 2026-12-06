package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MonthlyCardBucket(
    val monthKey: String,
    val shortLabel: String,
    val fullLabel: String,
    val logs: List<RationCardBill>
) {
    val cardsCount: Int get() = logs.size
    val grossAmount: Double get() = logs.sumOf { it.totalAmount }
    val feeBaseAmount: Double get() = logs.sumOf { PosGraphAnalytics.cardFeeBaseAmount(it) }
    val serviceFeeTotal: Double get() = logs.sumOf { it.feeDeduction.coerceAtLeast(0.0) }
    fun govtFeeCut(feeRatePercent: Double): Double =
        PosGraphAnalytics.roundMoney2((feeBaseAmount * feeRatePercent.coerceIn(0.0, 100.0)) / 100.0)
    fun netAfterFee(feeRatePercent: Double): Double =
        PosGraphAnalytics.roundMoney2((feeBaseAmount - govtFeeCut(feeRatePercent)).coerceAtLeast(0.0))
}

data class DailyCardBucket(
    val dateKey: String,
    val monthKey: String,
    val dayOfMonthLabel: String,
    val shortLabel: String,
    val fullLabel: String,
    val logs: List<RationCardBill>
) {
    val cardsCount: Int get() = logs.size
    val grossAmount: Double get() = logs.sumOf { it.totalAmount }
    val feeBaseAmount: Double get() = logs.sumOf { PosGraphAnalytics.cardFeeBaseAmount(it) }
    val serviceFeeTotal: Double get() = logs.sumOf { it.feeDeduction.coerceAtLeast(0.0) }
    fun govtFeeCut(feeRatePercent: Double): Double =
        PosGraphAnalytics.roundMoney2((feeBaseAmount * feeRatePercent.coerceIn(0.0, 100.0)) / 100.0)
    fun netAfterFee(feeRatePercent: Double): Double =
        PosGraphAnalytics.roundMoney2((feeBaseAmount - govtFeeCut(feeRatePercent)).coerceAtLeast(0.0))
}

object PosGraphAnalytics {

    fun roundMoney2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

    /**
     * Exact card swipe amount subject to POS bank fee (2.32%):
     * - If subsidyUsed > 0, card swipe = subsidyUsed + feeDeduction (excluding extra cash top-up)
     * - Otherwise (e.g. General Card or legacy entry), falls back to totalAmount.
     */
    fun cardFeeBaseAmount(bill: RationCardBill): Double =
        if (bill.subsidyUsed > 0.0) {
            (bill.subsidyUsed + bill.feeDeduction.coerceAtLeast(0.0)).coerceAtLeast(0.0)
        } else {
            bill.totalAmount.coerceAtLeast(0.0)
        }

    fun perCardGovtFeeCut(bill: RationCardBill, feeRatePercent: Double): Double =
        roundMoney2((cardFeeBaseAmount(bill) * feeRatePercent.coerceIn(0.0, 100.0)) / 100.0)

    fun netCardAfterFee(bill: RationCardBill, feeRatePercent: Double): Double =
        roundMoney2((cardFeeBaseAmount(bill) - perCardGovtFeeCut(bill, feeRatePercent)).coerceAtLeast(0.0))

    private val dateKeyFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    private val monthKeyFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM", Locale.US) }
    private val monthShortFmt = ThreadLocal.withInitial { SimpleDateFormat("MMM", Locale.US) }
    private val monthFullFmt = ThreadLocal.withInitial { SimpleDateFormat("MMMM yyyy", Locale.US) }
    private val dayFmt = ThreadLocal.withInitial { SimpleDateFormat("dd", Locale.US) }
    private val dayShortFmt = ThreadLocal.withInitial { SimpleDateFormat("dd/MM", Locale.US) }
    private val dayFullFmt = ThreadLocal.withInitial { SimpleDateFormat("dd MMM yyyy", Locale.US) }
    private val timeAmPmFmt = ThreadLocal.withInitial { SimpleDateFormat("hh:mm a", Locale.US) }
    private val validMonthRegex = Regex("""\d{4}-\d{2}""")

    fun formatDateKey(epochMillis: Long): String =
        requireNotNull(dateKeyFmt.get()).format(Date(epochMillis))

    fun formatMonthKey(epochMillis: Long): String =
        requireNotNull(monthKeyFmt.get()).format(Date(epochMillis))

    fun formatTimeAmPm(epochMillis: Long): String =
        requireNotNull(timeAmPmFmt.get()).format(Date(epochMillis))

    fun billDateKey(bill: RationCardBill, fallbackMonthKey: String): String {
        val ts = bill.createdAt?.toDate()
        if (ts != null) {
            return requireNotNull(dateKeyFmt.get()).format(ts)
        }
        val safeMonth = bill.monthKey.takeIf { validMonthRegex.matches(it) } ?: fallbackMonthKey
        return "$safeMonth-01"
    }

    fun billMonthKey(bill: RationCardBill, fallbackMonthKey: String): String {
        val ts = bill.createdAt?.toDate()
        if (ts != null) {
            return requireNotNull(monthKeyFmt.get()).format(ts)
        }
        return bill.monthKey.takeIf { validMonthRegex.matches(it) } ?: fallbackMonthKey
    }

    fun buildMonthlyBuckets(
        bills: List<RationCardBill>,
        referenceMillis: Long = System.currentTimeMillis(),
        monthsBack: Int = 12
    ): List<MonthlyCardBucket> {
        val mKeyFmt = requireNotNull(monthKeyFmt.get())
        val shortFmt = requireNotNull(monthShortFmt.get())
        val fullFmt = requireNotNull(monthFullFmt.get())
        val currentMonthKey = mKeyFmt.format(Date(referenceMillis))
        val byMonth = bills.groupBy { billMonthKey(it, currentMonthKey) }
        val count = monthsBack.coerceAtLeast(1)
        return (count - 1 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = referenceMillis
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, -offset)
            }
            val mKey = mKeyFmt.format(cal.time)
            MonthlyCardBucket(
                monthKey = mKey,
                shortLabel = shortFmt.format(cal.time),
                fullLabel = fullFmt.format(cal.time),
                logs = byMonth[mKey].orEmpty().sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
        }
    }

    fun buildDailyBucketsForMonth(
        bills: List<RationCardBill>,
        monthKey: String,
        referenceMillis: Long = System.currentTimeMillis()
    ): List<DailyCardBucket> {
        val dKeyFmt = requireNotNull(dateKeyFmt.get())
        val mKeyFmt = requireNotNull(monthKeyFmt.get())
        val dFmt = requireNotNull(dayFmt.get())
        val sFmt = requireNotNull(dayShortFmt.get())
        val fFmt = requireNotNull(dayFullFmt.get())

        val currentMonthKey = mKeyFmt.format(Date(referenceMillis))
        val targetMonthCal = Calendar.getInstance().apply {
            timeInMillis = referenceMillis
            val parts = monthKey.split("-")
            val parsedYear = parts.getOrNull(0)?.toIntOrNull()
            val parsedMonth = parts.getOrNull(1)?.toIntOrNull()
            if (parsedYear != null && parsedMonth != null && parsedMonth in 1..12) {
                set(Calendar.YEAR, parsedYear)
                set(Calendar.MONTH, parsedMonth - 1)
            }
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val normalizedMonthKey = mKeyFmt.format(targetMonthCal.time)
        val daysInMonth = targetMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val billsByDate = bills
            .groupBy { billDateKey(it, normalizedMonthKey) }
            .mapValues { (_, list) ->
                list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

        val maxBillDayInMonth = billsByDate.keys
            .filter { it.startsWith("$normalizedMonthKey-") }
            .mapNotNull { it.substringAfterLast("-").toIntOrNull() }
            .maxOrNull() ?: 0

        val endDay = if (normalizedMonthKey == currentMonthKey) {
            val todayCal = Calendar.getInstance().apply { timeInMillis = referenceMillis }
            maxOf(todayCal.get(Calendar.DAY_OF_MONTH), maxBillDayInMonth).coerceIn(1, daysInMonth)
        } else {
            daysInMonth
        }

        return (1..endDay).map { day ->
            val dayCal = (targetMonthCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, day)
            }
            val dateKey = dKeyFmt.format(dayCal.time)
            DailyCardBucket(
                dateKey = dateKey,
                monthKey = normalizedMonthKey,
                dayOfMonthLabel = dFmt.format(dayCal.time),
                shortLabel = sFmt.format(dayCal.time),
                fullLabel = fFmt.format(dayCal.time),
                logs = billsByDate[dateKey].orEmpty()
            )
        }
    }

    fun resolveSelectedDateKey(
        dailyBuckets: List<DailyCardBucket>,
        currentSelectedDateKey: String,
        todayDateKey: String
    ): String {
        if (dailyBuckets.isEmpty()) return currentSelectedDateKey
        if (dailyBuckets.any { it.dateKey == currentSelectedDateKey }) return currentSelectedDateKey
        val todayBucket = dailyBuckets.firstOrNull { it.dateKey == todayDateKey }
        if (todayBucket != null && todayBucket.cardsCount > 0) return todayBucket.dateKey
        val latestActive = dailyBuckets.lastOrNull { it.cardsCount > 0 }
        if (latestActive != null) return latestActive.dateKey
        return todayBucket?.dateKey ?: dailyBuckets.last().dateKey
    }

    fun buildFallbackDailyBucket(dateKey: String, bills: List<RationCardBill>): DailyCardBucket {
        val dKeyFmt = requireNotNull(dateKeyFmt.get())
        val mKeyFmt = requireNotNull(monthKeyFmt.get())
        val dFmt = requireNotNull(dayFmt.get())
        val sFmt = requireNotNull(dayShortFmt.get())
        val fFmt = requireNotNull(dayFullFmt.get())
        val parsed = runCatching { dKeyFmt.parse(dateKey) }.getOrNull() ?: Date()
        val normalizedKey = dKeyFmt.format(parsed)
        val mKey = mKeyFmt.format(parsed)
        val matchingLogs = bills
            .filter { billDateKey(it, mKey) == normalizedKey }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        return DailyCardBucket(
            dateKey = normalizedKey,
            monthKey = mKey,
            dayOfMonthLabel = dFmt.format(parsed),
            shortLabel = sFmt.format(parsed),
            fullLabel = fFmt.format(parsed),
            logs = matchingLogs
        )
    }
}
