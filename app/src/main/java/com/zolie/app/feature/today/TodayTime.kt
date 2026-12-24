package com.zolie.app.feature.today

/** A plain calendar date. java.time needs API 26, so the few operations the panel needs live here. */
data class CivilDate(val year: Int, val month: Int, val day: Int) : Comparable<CivilDate> {
    val julianDay: Int
        get() {
            val a = (14 - month) / 12
            val y = year + 4800 - a
            val m = month + 12 * a - 3
            return day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
        }

    /** 0 = Sunday … 6 = Saturday */
    val weekday: Int get() = (julianDay + 1) % 7

    fun plusDays(days: Int): CivilDate = fromJulianDay(julianDay + days)

    fun daysUntil(other: CivilDate): Int = other.julianDay - julianDay

    override fun compareTo(other: CivilDate): Int = julianDay.compareTo(other.julianDay)

    override fun toString(): String =
        "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

    companion object {
        fun fromJulianDay(julianDay: Int): CivilDate {
            val a = julianDay + 32044
            val b = (4 * a + 3) / 146097
            val c = a - 146097 * b / 4
            val d = (4 * c + 3) / 1461
            val e = c - 1461 * d / 4
            val m = (5 * e + 2) / 153
            return CivilDate(
                year = 100 * b + d - 4800 + m / 10,
                month = m + 3 - 12 * (m / 10),
                day = e - (153 * m + 2) / 5 + 1
            )
        }

        /** Reads "yyyy-MM-dd"; null for anything that isn't a real date. */
        fun parse(raw: String?): CivilDate? {
            val match = raw?.trim()?.let(DATE::matchEntire) ?: return null
            val (year, month, day) = match.destructured
            if (month.toInt() !in 1..12 || day.toInt() !in 1..31) return null
            val date = CivilDate(year.toInt(), month.toInt(), day.toInt())
            return date.takeIf { fromJulianDay(it.julianDay) == it }
        }

        private val DATE = Regex("""(\d{4})-(\d{2})-(\d{2})""")
    }
}

/** Cambodia is UTC+7 all year. The panel always shows Cambodian time, wherever the phone is. */
object CambodiaTime {
    private const val OFFSET_MS = 7 * 3_600_000L
    private const val DAY_MS = 86_400_000L
    private const val EPOCH_JULIAN_DAY = 2_440_588

    private val INSTANT = Regex("""(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,9}))?)?Z""")

    fun date(epochMs: Long): CivilDate =
        CivilDate.fromJulianDay(Math.floorDiv(epochMs + OFFSET_MS, DAY_MS).toInt() + EPOCH_JULIAN_DAY)

    fun hour(epochMs: Long): Int = (Math.floorMod(epochMs + OFFSET_MS, DAY_MS) / 3_600_000L).toInt()

    fun minute(epochMs: Long): Int = (Math.floorMod(epochMs + OFFSET_MS, 3_600_000L) / 60_000L).toInt()

    /** Epoch milliseconds of an ISO-8601 UTC instant ("…Z"). */
    fun parseInstant(raw: String?): Long? {
        val match = raw?.trim()?.let(INSTANT::matchEntire) ?: return null
        val (day, hour, minute, second, fraction) = match.destructured
        val date = CivilDate.parse(day) ?: return null
        val millis = fraction.padEnd(3, '0').take(3).toLong()
        return (date.julianDay - EPOCH_JULIAN_DAY) * DAY_MS +
            hour.toLong() * 3_600_000L + minute.toLong() * 60_000L + (second.toLongOrNull() ?: 0L) * 1_000L + millis
    }

    fun toInstant(epochMs: Long): String {
        val date = CivilDate.fromJulianDay(Math.floorDiv(epochMs, DAY_MS).toInt() + EPOCH_JULIAN_DAY)
        val seconds = Math.floorMod(epochMs, DAY_MS) / 1_000L
        fun two(value: Long) = value.toString().padStart(2, '0')
        return "${date}T${two(seconds / 3600)}:${two(seconds / 60 % 60)}:${two(seconds % 60)}Z"
    }
}
