package io.github.kotlinmania.kmpy.lang

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.TimeSource

private const val MILLIS_PER_SECOND_DOUBLE: Double = 1_000.0
private const val NANOS_PER_SECOND_DOUBLE: Double = 1_000_000_000.0
private const val MICROS_PER_SECOND_DOUBLE: Double = 1_000_000.0
private const val MICROS_PER_SECOND_LONG: Long = 1_000_000L
private const val SECONDS_PER_MINUTE_LONG: Long = 60L
private const val SECONDS_PER_HOUR_LONG: Long = 3_600L
private const val SECONDS_PER_DAY_LONG: Long = 86_400L
private const val SECONDS_PER_MINUTE_DOUBLE: Double = 60.0
private const val SECONDS_PER_HOUR_DOUBLE: Double = 3_600.0
private const val SECONDS_PER_DAY_DOUBLE: Double = 86_400.0
private const val SECONDS_PER_WEEK_DOUBLE: Double = 604_800.0
private const val HASH_MULTIPLIER: Int = 31
private const val DAYS_SHIFT_719468: Long = 719_468L
private const val DAYS_PER_ERA: Long = 146_097L
private const val DAYS_PER_ERA_MINUS_ONE: Long = 146_096L
private const val DAYS_1460: Long = 1_460L
private const val DAYS_36524: Long = 36_524L
private const val DAYS_PER_YEAR: Long = 365L
private const val YEARS_PER_ERA: Long = 400L
private const val DAYS_153: Long = 153L
private const val MONTH_CUTOFF_10: Long = 10L
private const val MIN_MONTH: Int = 1
private const val MAX_MONTH: Int = 12
private const val FEB_MONTH: Int = 2
private const val FEB_DAYS: Int = 28
private const val FEB_LEAP_DAYS: Int = 29
private const val SHORT_MONTH_DAYS: Int = 30
private const val LONG_MONTH_DAYS: Int = 31
private const val MAX_HOUR: Int = 23
private const val MAX_MINUTE_OR_SECOND: Int = 59
private const val FRACTION_PAD_LENGTH: Int = 6
private const val OFFSET_HHMM_LEN: Int = 4
private const val OFFSET_HH_COLON_MM_LEN: Int = 5
private const val OFFSET_HH_COLON_MM_COLON_SS_LEN: Int = 8
private const val YEAR_DIGITS: Int = 4
private const val LEAP_FOUR: Int = 4
private const val LEAP_HUNDRED: Int = 100
private const val LEAP_FOUR_HUNDRED: Int = 400
private const val MONTH_APRIL: Int = 4
private const val MONTH_JUNE: Int = 6
private const val MONTH_SEPTEMBER: Int = 9
private const val MONTH_NOVEMBER: Int = 11
private const val RFC_TIME_PARTS_HH_MM_SS: Int = 3
private const val RFC_TIME_PARTS_HH_MM: Int = 2
private const val RFC_MIN_PARTS: Int = 4

public object PyTime {
    private val processStartMark = TimeSource.Monotonic.markNow()
    private var sleepHandler: ((Double) -> Unit)? = null

    public fun time(): Double {
        val millis = Clock.System.now().toEpochMilliseconds()
        return millis.toDouble() / MILLIS_PER_SECOND_DOUBLE
    }

    public fun monotonic(): Double {
        val nanos = processStartMark.elapsedNow().inWholeNanoseconds
        return nanos.toDouble() / NANOS_PER_SECOND_DOUBLE
    }

    public fun perfCounter(): Double = monotonic()

    public fun sleep(seconds: Double) {
        if (seconds < 0.0 || seconds.isNaN()) {
            throw IllegalArgumentException("sleep length must be non-negative")
        }
        val handler = sleepHandler
        if (handler != null) {
            handler(seconds)
            return
        }
        val millis = (seconds * MILLIS_PER_SECOND_DOUBLE).toLong()
        if (millis > 0L) {
            platformSleepMillis(millis)
        }
    }

    public fun <R> withSleepHandler(
        handler: ((Double) -> Unit)?,
        block: () -> R,
    ): R {
        val previous = sleepHandler
        sleepHandler = handler
        return try {
            block()
        } finally {
            sleepHandler = previous
        }
    }
}

public object PyCalendar {
    public fun timegm(epochSeconds: Long): Long = epochSeconds

    public fun timegm(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
    ): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val doy = (153L * (month + if (month > 2) -3 else 9) + 2L) / 5L + day - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        val daysSinceEpoch = era * 146097L + doe - 719468L
        return daysSinceEpoch * 86400L + hour * 3600L + minute * 60L + second
    }
}

public class PyTimezone(
    public val utcOffsetSeconds: Long = 0L,
    public val name: String? = null,
) {
    public constructor(
        offset: PyTimedelta,
        name: String? = null,
    ) : this(offset.totalSeconds().toLong(), name)

    public fun tzname(): String? = name

    // Python's datetime.timezone compares only UTC offset, ignoring tzname.
    override fun equals(other: Any?): Boolean =
        other is PyTimezone && utcOffsetSeconds == other.utcOffsetSeconds

    override fun hashCode(): Int = utcOffsetSeconds.hashCode()

    public companion object {
        public val UTC: PyTimezone = PyTimezone(0L, "UTC")
    }
}

public class PyTimedelta(
    days: Double = 0.0,
    seconds: Double = 0.0,
    microseconds: Double = 0.0,
    milliseconds: Double = 0.0,
    minutes: Double = 0.0,
    hours: Double = 0.0,
    weeks: Double = 0.0,
) {
    public val seconds: Double =
        seconds +
            microseconds / MICROS_PER_SECOND_DOUBLE +
            milliseconds / MILLIS_PER_SECOND_DOUBLE +
            minutes * SECONDS_PER_MINUTE_DOUBLE +
            hours * SECONDS_PER_HOUR_DOUBLE +
            days * SECONDS_PER_DAY_DOUBLE +
            weeks * SECONDS_PER_WEEK_DOUBLE

    public fun totalSeconds(): Double = seconds

    public operator fun unaryMinus(): PyTimedelta = PyTimedelta(seconds = -seconds)

    public operator fun plus(other: PyTimedelta): PyTimedelta = PyTimedelta(seconds = seconds + other.seconds)

    public operator fun minus(other: PyTimedelta): PyTimedelta = PyTimedelta(seconds = seconds - other.seconds)

    override fun equals(other: Any?): Boolean = other is PyTimedelta && seconds == other.seconds

    override fun hashCode(): Int = seconds.hashCode()
}

public class PyDatetime(
    public val epochSeconds: Double,
    public val tz: PyTimezone? = null,
) : Comparable<PyDatetime> {
    public val tzinfo: PyTimezone?
        get() = tz

    public constructor(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
        microsecond: Int = 0,
        tzinfo: PyTimezone? = null,
    ) : this(
        epochSeconds =
            PyCalendar.timegm(year, month, day, hour, minute, second).toDouble() +
                microsecond.toDouble() / MICROS_PER_SECOND_DOUBLE -
                (tzinfo?.utcOffsetSeconds?.toDouble() ?: 0.0),
        tz = tzinfo,
    )

    public fun timestamp(): Double = epochSeconds

    public fun tzname(): String? = tz?.tzname()

    public override fun compareTo(other: PyDatetime): Int = epochSeconds.compareTo(other.epochSeconds)

    public fun utctimetuple(): Long = epochSeconds.toLong()

    /** Return a copy with timezone metadata replaced while preserving wall-clock fields. */
    public fun replace(tzinfo: PyTimezone? = this.tz): PyDatetime {
        val oldOffset = tz?.utcOffsetSeconds?.toDouble() ?: 0.0
        val newOffset = tzinfo?.utcOffsetSeconds?.toDouble() ?: 0.0
        return PyDatetime(epochSeconds + oldOffset - newOffset, tzinfo)
    }

    /** Format this datetime in ISO 8601 (`YYYY-MM-DDTHH:MM:SS[.ffffff][±HH:MM]`). */
    public fun isoformat(): String {
        val offsetSeconds = tz?.utcOffsetSeconds ?: 0L
        val localSeconds = epochSeconds + offsetSeconds.toDouble()
        var wholeSeconds = floor(localSeconds).toLong()
        var micros = ((localSeconds - wholeSeconds.toDouble()) * MICROS_PER_SECOND_DOUBLE).roundToLong()
        if (micros >= MICROS_PER_SECOND_LONG) {
            micros -= MICROS_PER_SECOND_LONG
            wholeSeconds += 1L
        }
        val days = wholeSeconds.floorDiv(SECONDS_PER_DAY_LONG)
        val secsOfDay = wholeSeconds.mod(SECONDS_PER_DAY_LONG).toInt()
        val (year, month, day) = civilFromDays(days)
        val hour = secsOfDay / SECONDS_PER_HOUR_LONG.toInt()
        val minute = (secsOfDay % SECONDS_PER_HOUR_LONG.toInt()) / SECONDS_PER_MINUTE_LONG.toInt()
        val second = secsOfDay % SECONDS_PER_MINUTE_LONG.toInt()
        val base =
            buildString {
                append(padInt(year, YEAR_DIGITS))
                append('-')
                append(padInt(month, 2))
                append('-')
                append(padInt(day, 2))
                append('T')
                append(padInt(hour, 2))
                append(':')
                append(padInt(minute, 2))
                append(':')
                append(padInt(second, 2))
                if (micros != 0L) {
                    append('.')
                    append(padInt(micros.toInt(), FRACTION_PAD_LENGTH))
                }
                if (tz != null) {
                    val sign = if (offsetSeconds >= 0L) '+' else '-'
                    val absOffset = abs(offsetSeconds)
                    val offH = (absOffset / SECONDS_PER_HOUR_LONG).toInt()
                    val offM = ((absOffset % SECONDS_PER_HOUR_LONG) / SECONDS_PER_MINUTE_LONG).toInt()
                    append(sign)
                    append(padInt(offH, 2))
                    append(':')
                    append(padInt(offM, 2))
                }
            }
        return base
    }

    public operator fun plus(delta: PyTimedelta): PyDatetime = PyDatetime(epochSeconds + delta.totalSeconds(), tz)

    public operator fun minus(delta: PyTimedelta): PyDatetime = PyDatetime(epochSeconds - delta.totalSeconds(), tz)

    public operator fun minus(other: PyDatetime): PyTimedelta = PyTimedelta(seconds = epochSeconds - other.epochSeconds)

    override fun equals(other: Any?): Boolean =
        other is PyDatetime && epochSeconds == other.epochSeconds && tz == other.tz

    override fun hashCode(): Int = HASH_MULTIPLIER * epochSeconds.hashCode() + (tz?.hashCode() ?: 0)

    public companion object {
        public fun now(tz: PyTimezone? = null): PyDatetime = PyDatetime(PyTime.time(), tz)

        public fun fromtimestamp(
            ts: Double,
            tz: PyTimezone? = null,
        ): PyDatetime = PyDatetime(ts, tz)

        /** Parse an ISO-8601 date or datetime string into a `PyDatetime`. */
        public fun fromisoformat(dateString: String): PyDatetime = parseIsoDatetime(dateString)
    }
}

public object PyEmailUtils {
    private val monthNames: Map<String, Int> =
        mapOf(
            "jan" to 1,
            "feb" to 2,
            "mar" to 3,
            "apr" to 4,
            "may" to 5,
            "jun" to 6,
            "jul" to 7,
            "aug" to 8,
            "sep" to 9,
            "oct" to 10,
            "nov" to 11,
            "dec" to 12,
        )

    /** Parse an RFC 2822 / HTTP-date timestamp into a `PyDatetime`. */
    public fun parsedateToDatetime(data: String): PyDatetime {
        val afterDayName = data.trim().substringAfter(',').trim()
        val tokens = afterDayName.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size < RFC_MIN_PARTS) {
            throw IllegalArgumentException("Invalid RFC 2822 date: '$data'")
        }
        val day = tokens[0].toIntOrNull() ?: throw IllegalArgumentException("Invalid day in date: '$data'")
        val month =
            monthNames[tokens[1].lowercase()]
                ?: throw IllegalArgumentException("Invalid month in date: '$data'")
        val year = tokens[2].toIntOrNull() ?: throw IllegalArgumentException("Invalid year in date: '$data'")
        val timeParts = tokens[3].split(':')
        if (timeParts.size != RFC_TIME_PARTS_HH_MM && timeParts.size != RFC_TIME_PARTS_HH_MM_SS) {
            throw IllegalArgumentException("Invalid time in date: '$data'")
        }
        val hour = timeParts[0].toIntOrNull() ?: throw IllegalArgumentException("Invalid hour in date: '$data'")
        val minute = timeParts[1].toIntOrNull() ?: throw IllegalArgumentException("Invalid minute in date: '$data'")
        val second =
            if (timeParts.size == RFC_TIME_PARTS_HH_MM_SS) {
                timeParts[2].toIntOrNull() ?: throw IllegalArgumentException("Invalid second in date: '$data'")
            } else {
                0
            }
        validateCalendarParts(year, month, day, hour, minute, second, data)
        val tzToken = tokens.getOrNull(RFC_MIN_PARTS)
        val tz = parseRfcTimezone(tzToken, data)
        return PyDatetime(year, month, day, hour, minute, second, tzinfo = tz)
    }

    private fun parseRfcTimezone(
        token: String?,
        raw: String,
    ): PyTimezone? {
        if (token == null) return null
        val upper = token.uppercase()
        if (upper in setOf("GMT", "UTC", "UT", "Z", "-0000", "+0000")) {
            return if (upper == "-0000") null else PyTimezone.UTC
        }
        if ((upper.startsWith('+') || upper.startsWith('-')) && upper.length == OFFSET_HH_COLON_MM_LEN) {
            val sign = if (upper[0] == '-') -1L else 1L
            val h =
                upper.substring(1, 3).toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid timezone offset in date: '$raw'")
            val m =
                upper.substring(3, OFFSET_HH_COLON_MM_LEN).toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid timezone offset in date: '$raw'")
            if (h > MAX_HOUR || m > MAX_MINUTE_OR_SECOND) {
                throw IllegalArgumentException("Invalid timezone offset range in date: '$raw'")
            }
            return PyTimezone(sign * (h * SECONDS_PER_HOUR_LONG + m * SECONDS_PER_MINUTE_LONG))
        }
        throw IllegalArgumentException("Unsupported timezone token '$token' in date: '$raw'")
    }
}

private fun padInt(
    value: Int,
    width: Int,
): String {
    val s = value.toString()
    return if (s.length >= width) s else "0".repeat(width - s.length) + s
}

private fun civilFromDays(days: Long): Triple<Int, Int, Int> {
    val z = days + DAYS_SHIFT_719468
    val era = (if (z >= 0L) z else z - DAYS_PER_ERA_MINUS_ONE) / DAYS_PER_ERA
    val doe = z - era * DAYS_PER_ERA
    val yoe = (doe - doe / DAYS_1460 + doe / DAYS_36524 - doe / DAYS_PER_ERA_MINUS_ONE) / DAYS_PER_YEAR
    val yBase = yoe + era * YEARS_PER_ERA
    val doy = doe - (DAYS_PER_YEAR * yoe + yoe / LEAP_FOUR - yoe / LEAP_HUNDRED)
    val mp = (5L * doy + 2L) / DAYS_153
    val d = (doy - (DAYS_153 * mp + 2L) / 5L + 1L).toInt()
    val m = (mp + if (mp < MONTH_CUTOFF_10) 3L else -9L).toInt()
    val y = (yBase + if (m <= FEB_MONTH) 1L else 0L).toInt()
    return Triple(y, m, d)
}

private fun isLeapYear(year: Int): Boolean =
    (year % LEAP_FOUR == 0 && year % LEAP_HUNDRED != 0) || (year % LEAP_FOUR_HUNDRED == 0)

private fun daysInMonth(
    year: Int,
    month: Int,
): Int =
    when (month) {
        FEB_MONTH -> if (isLeapYear(year)) FEB_LEAP_DAYS else FEB_DAYS
        MONTH_APRIL, MONTH_JUNE, MONTH_SEPTEMBER, MONTH_NOVEMBER -> SHORT_MONTH_DAYS
        else -> LONG_MONTH_DAYS
    }

private fun validateCalendarParts(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int,
    raw: String,
) {
    if (month !in MIN_MONTH..MAX_MONTH || day < 1 || day > daysInMonth(year, month)) {
        throw IllegalArgumentException("Invalid date value in '$raw'")
    }
    if (hour !in 0..MAX_HOUR || minute !in 0..MAX_MINUTE_OR_SECOND || second !in 0..MAX_MINUTE_OR_SECOND) {
        throw IllegalArgumentException("Invalid time value in '$raw'")
    }
}

private fun parseIsoDatetime(dateString: String): PyDatetime {
    val trimmed = dateString.trim()
    val sepIdx = trimmed.indexOfFirst { it == 'T' || it == 't' || it == ' ' }
    val datePart = if (sepIdx < 0) trimmed else trimmed.substring(0, sepIdx)
    val dateFields = datePart.split('-')
    if (dateFields.size != 3 || dateFields[0].length != YEAR_DIGITS || dateFields[1].length != 2 || dateFields[2].length != 2) {
        throw IllegalArgumentException("Invalid isoformat string: '$dateString'")
    }
    val year = dateFields[0].toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$dateString'")
    val month = dateFields[1].toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$dateString'")
    val day = dateFields[2].toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$dateString'")
    if (sepIdx < 0) {
        validateCalendarParts(year, month, day, 0, 0, 0, dateString)
        return PyDatetime(year, month, day)
    }
    val timeAndTz = trimmed.substring(sepIdx + 1)
    if (timeAndTz.isEmpty()) throw IllegalArgumentException("Invalid isoformat string: '$dateString'")
    val (timeStr, tz) = splitIsoTimeAndTz(timeAndTz, dateString)
    val timeParts = parseIsoTime(timeStr, dateString)
    validateCalendarParts(year, month, day, timeParts.hour, timeParts.minute, timeParts.second, dateString)
    return PyDatetime(year, month, day, timeParts.hour, timeParts.minute, timeParts.second, timeParts.micros, tz)
}

private fun splitIsoTimeAndTz(
    timeAndTz: String,
    raw: String,
): Pair<String, PyTimezone?> {
    if (timeAndTz.endsWith('Z') || timeAndTz.endsWith('z')) {
        return timeAndTz.dropLast(1) to PyTimezone.UTC
    }
    val signIdx = timeAndTz.indexOfLast { it == '+' || it == '-' }
    if (signIdx < 0) return timeAndTz to null
    val timeStr = timeAndTz.substring(0, signIdx)
    val sign = if (timeAndTz[signIdx] == '-') -1L else 1L
    val offBody = timeAndTz.substring(signIdx + 1)
    val offSeconds =
        when (offBody.length) {
            OFFSET_HHMM_LEN -> parseOffsetComponents(offBody.substring(0, 2), offBody.substring(2, OFFSET_HHMM_LEN), "00", raw)
            OFFSET_HH_COLON_MM_LEN -> {
                if (offBody[2] != ':') throw IllegalArgumentException("Invalid isoformat string: '$raw'")
                parseOffsetComponents(offBody.substring(0, 2), offBody.substring(3, OFFSET_HH_COLON_MM_LEN), "00", raw)
            }
            OFFSET_HH_COLON_MM_COLON_SS_LEN -> {
                if (offBody[2] != ':' || offBody[5] != ':') throw IllegalArgumentException("Invalid isoformat string: '$raw'")
                parseOffsetComponents(
                    offBody.substring(0, 2),
                    offBody.substring(3, OFFSET_HH_COLON_MM_LEN),
                    offBody.substring(6, OFFSET_HH_COLON_MM_COLON_SS_LEN),
                    raw,
                )
            }
            else -> throw IllegalArgumentException("Invalid isoformat string: '$raw'")
        }
    return timeStr to PyTimezone(sign * offSeconds)
}

private fun parseOffsetComponents(
    hStr: String,
    mStr: String,
    sStr: String,
    raw: String,
): Long {
    val h = hStr.toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    val m = mStr.toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    val s = sStr.toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    if (h !in 0..MAX_HOUR || m !in 0..MAX_MINUTE_OR_SECOND || s !in 0..MAX_MINUTE_OR_SECOND) {
        throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    }
    return h * SECONDS_PER_HOUR_LONG + m * SECONDS_PER_MINUTE_LONG + s
}

private data class IsoTimeParts(
    val hour: Int,
    val minute: Int,
    val second: Int,
    val micros: Int,
)

private fun parseIsoTime(
    timeStr: String,
    raw: String,
): IsoTimeParts {
    val dotIdx = timeStr.indexOf('.')
    val mainPart = if (dotIdx < 0) timeStr else timeStr.substring(0, dotIdx)
    val fracStr = if (dotIdx < 0) null else timeStr.substring(dotIdx + 1)
    if (fracStr != null && (fracStr.isEmpty() || !fracStr.all { it in '0'..'9' })) {
        throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    }
    val parts = mainPart.split(':')
    if (parts.size !in 2..RFC_TIME_PARTS_HH_MM_SS || parts.any { it.length != 2 }) {
        throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    }
    val hour = parts[0].toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    val minute = parts[1].toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$raw'")
    val second =
        if (parts.size == RFC_TIME_PARTS_HH_MM_SS) {
            parts[2].toIntOrNull() ?: throw IllegalArgumentException("Invalid isoformat string: '$raw'")
        } else {
            0
        }
    val micros =
        if (fracStr == null) {
            0
        } else {
            val scaled = fracStr.take(FRACTION_PAD_LENGTH).padEnd(FRACTION_PAD_LENGTH, '0')
            scaled.toInt()
        }
    return IsoTimeParts(hour, minute, second, micros)
}

public fun pyToDouble(value: Any?): Double =
    when (value) {
        is Double -> value
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        is Float -> value.toDouble()
        is PyTimedelta -> value.totalSeconds()
        else -> throw IllegalArgumentException("Expected numeric value or timedelta, got $value")
    }

public fun pyToInt(value: Any?): Int =
    when (value) {
        is Double -> {
            if (!value.isFinite()) {
                throw IllegalArgumentException("Cannot convert non-finite float to integer: $value")
            }
            value.toInt()
        }
        is Float -> {
            if (!value.isFinite()) {
                throw IllegalArgumentException("Cannot convert non-finite float to integer: $value")
            }
            value.toInt()
        }
        is Int -> value
        is Long -> {
            if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
                throw IllegalArgumentException("Integer overflow: $value")
            }
            value.toInt()
        }
        is Boolean -> if (value) 1 else 0
        is String -> value.trim().toIntOrNull() ?: throw IllegalArgumentException("Invalid literal for int(): '$value'")
        is ByteArray -> {
            val text = value.decodeToString()
            text.trim().toIntOrNull() ?: throw IllegalArgumentException("Invalid literal for int(): '$text'")
        }
        is PyByteArray -> {
            val text = value.toByteArray().decodeToString()
            text.trim().toIntOrNull() ?: throw IllegalArgumentException("Invalid literal for int(): '$text'")
        }
        else -> throw IllegalArgumentException("int() argument must be a string or a real number, not $value")
    }
