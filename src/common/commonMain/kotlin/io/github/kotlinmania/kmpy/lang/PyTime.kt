package io.github.kotlinmania.kmpy.lang

import kotlin.time.Clock
import kotlin.time.TimeSource

private const val MILLIS_PER_SECOND_DOUBLE: Double = 1_000.0
private const val NANOS_PER_SECOND_DOUBLE: Double = 1_000_000_000.0
private const val MICROS_PER_SECOND_DOUBLE: Double = 1_000_000.0
private const val SECONDS_PER_MINUTE_DOUBLE: Double = 60.0
private const val SECONDS_PER_HOUR_DOUBLE: Double = 3_600.0
private const val SECONDS_PER_DAY_DOUBLE: Double = 86_400.0
private const val SECONDS_PER_WEEK_DOUBLE: Double = 604_800.0
private const val HASH_MULTIPLIER: Int = 31

public object PyTime {
    private val processStartMark = TimeSource.Monotonic.markNow()

    public fun time(): Double {
        val millis = Clock.System.now().toEpochMilliseconds()
        return millis.toDouble() / MILLIS_PER_SECOND_DOUBLE
    }

    public fun monotonic(): Double {
        val nanos = processStartMark.elapsedNow().inWholeNanoseconds
        return nanos.toDouble() / NANOS_PER_SECOND_DOUBLE
    }

    public fun perfCounter(): Double = monotonic()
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
) {
    override fun equals(other: Any?): Boolean = other is PyTimezone && utcOffsetSeconds == other.utcOffsetSeconds

    override fun hashCode(): Int = utcOffsetSeconds.hashCode()

    public companion object {
        public val UTC: PyTimezone = PyTimezone(0L)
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
) {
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
                microsecond.toDouble() / MICROS_PER_SECOND_DOUBLE,
        tz = tzinfo,
    )

    public fun timestamp(): Double = epochSeconds

    public fun utctimetuple(): Long = epochSeconds.toLong()

    public operator fun plus(delta: PyTimedelta): PyDatetime = PyDatetime(epochSeconds + delta.totalSeconds(), tz)

    public operator fun minus(delta: PyTimedelta): PyDatetime = PyDatetime(epochSeconds - delta.totalSeconds(), tz)

    override fun equals(other: Any?): Boolean =
        other is PyDatetime && epochSeconds == other.epochSeconds && tz == other.tz

    override fun hashCode(): Int = HASH_MULTIPLIER * epochSeconds.hashCode() + (tz?.hashCode() ?: 0)

    public companion object {
        public fun now(tz: PyTimezone? = null): PyDatetime = PyDatetime(PyTime.time(), tz)

        public fun fromtimestamp(
            ts: Double,
            tz: PyTimezone? = null,
        ): PyDatetime = PyDatetime(ts, tz)
    }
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
        else -> throw IllegalArgumentException("int() argument must be a string or a real number, not $value")
    }
