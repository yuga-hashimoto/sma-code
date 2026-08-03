package com.yugahashimoto.andcode.transport

/**
 * Parses an HTTP `Retry-After` header into a delay in milliseconds. Supports both the
 * delta-seconds form (`Retry-After: 120`) and the HTTP-date form (`Retry-After: Fri, 31 Dec
 * 2027 23:59:59 GMT`, RFC 1123). Returns null when the header is absent or unparseable so the
 * caller falls back to exponential backoff; a date in the past yields a zero delay.
 */
internal object RetryAfter {
    private val MONTHS =
        mapOf(
            "Jan" to 1,
            "Feb" to 2,
            "Mar" to 3,
            "Apr" to 4,
            "May" to 5,
            "Jun" to 6,
            "Jul" to 7,
            "Aug" to 8,
            "Sep" to 9,
            "Oct" to 10,
            "Nov" to 11,
            "Dec" to 12,
        )

    fun parseMillis(
        header: String?,
        nowEpochMillis: Long,
    ): Long? {
        val trimmed = header?.trim()
        if (trimmed.isNullOrEmpty()) return null

        trimmed.toLongOrNull()?.let { seconds ->
            return if (seconds >= 0) seconds * 1000 else null
        }

        val dateMillis = parseHttpDateMillis(trimmed) ?: return null
        return (dateMillis - nowEpochMillis).coerceAtLeast(0)
    }

    private fun parseHttpDateMillis(text: String): Long? {
        // RFC 1123: "Sun, 06 Nov 1994 08:49:37 GMT".
        val parts = text.split(' ').filter { it.isNotEmpty() }
        if (parts.size != 6) return null
        if (!parts[0].endsWith(",")) return null

        val day = parts[1].toIntOrNull() ?: return null
        val month = MONTHS[parts[2]] ?: return null
        val year = parts[3].toIntOrNull() ?: return null

        val time = parts[4].split(':')
        if (time.size != 3) return null
        val hour = time[0].toIntOrNull() ?: return null
        val minute = time[1].toIntOrNull() ?: return null
        val second = time[2].toIntOrNull() ?: return null

        if (day !in 1..31 || year < 1970 || hour !in 0..23 || minute !in 0..59 || second !in 0..60) return null

        val days = daysFromCivil(year, month, day)
        return days * 86_400_000L + hour * 3_600_000L + minute * 60_000L + second * 1_000L
    }

    /** Days since the Unix epoch for a proleptic Gregorian civil date (Howard Hinnant's algorithm). */
    private fun daysFromCivil(
        year: Int,
        month: Int,
        day: Int,
    ): Long {
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097L + doe - 719_468L
    }
}
