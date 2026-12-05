package io.github.kotlinmania.kmpy.lang

public interface PyContextManager<out T> {
    public fun enter(): T

    public fun exit()

    public fun exit(exception: Throwable?): Boolean {
        exit()
        return false
    }
}

@Suppress("TooGenericExceptionCaught")
public inline fun <T, R> PyContextManager<T>.pyUse(block: (T) -> R): R {
    val resource = enter()
    var exited = false
    return try {
        block(resource)
    } catch (t: Throwable) {
        exited = true
        if (exit(t)) {
            @Suppress("UNCHECKED_CAST")
            null as R
        } else {
            throw t
        }
    } finally {
        if (!exited) {
            exit(null)
        }
    }
}

public enum class PyOtelSpanKind {
    INTERNAL,
    SERVER,
    CLIENT,
    PRODUCER,
    CONSUMER,
}

public enum class PyOtelStatusCode {
    UNSET,
    OK,
    ERROR,
}

public data class PyOtelStatus(
    public val statusCode: PyOtelStatusCode = PyOtelStatusCode.UNSET,
    public val description: String? = null,
)

public interface PyOtelSpan {
    public fun setAttribute(
        key: String,
        value: Any?,
    )

    public fun recordException(exception: Throwable)

    public fun setStatus(status: PyOtelStatus)

    public fun end()
}

public open class PyOtelNoopSpan : PyOtelSpan {
    override fun setAttribute(
        key: String,
        value: Any?,
    ) {}

    override fun recordException(exception: Throwable) {}

    override fun setStatus(status: PyOtelStatus) {}

    override fun end() {}
}

public interface PyOtelTracer {
    public fun startAsCurrentSpan(
        name: String,
        attributes: Map<String, Any?>? = null,
        kind: PyOtelSpanKind = PyOtelSpanKind.INTERNAL,
        recordException: Boolean = true,
        setStatusOnException: Boolean = true,
    ): PyContextManager<PyOtelSpan>
}

public open class PyOtelNoopTracer : PyOtelTracer {
    override fun startAsCurrentSpan(
        name: String,
        attributes: Map<String, Any?>?,
        kind: PyOtelSpanKind,
        recordException: Boolean,
        setStatusOnException: Boolean,
    ): PyContextManager<PyOtelSpan> =
        object : PyContextManager<PyOtelSpan> {
            private val span = PyOtelNoopSpan()

            override fun enter(): PyOtelSpan = span

            override fun exit() {
                span.end()
            }
        }
}

public interface PyOtelTracerProvider {
    public fun getTracer(
        instrumentingModuleName: String,
        instrumentingLibraryVersion: String? = null,
    ): PyOtelTracer
}

public object PyOtelNoopTracerProvider : PyOtelTracerProvider {
    private val noopTracer = PyOtelNoopTracer()

    override fun getTracer(
        instrumentingModuleName: String,
        instrumentingLibraryVersion: String?,
    ): PyOtelTracer = noopTracer
}

public object PyOtelTrace {
    public var tracerProvider: PyOtelTracerProvider = PyOtelNoopTracerProvider

    public fun getTracer(
        instrumentingModuleName: String,
        instrumentingLibraryVersion: String? = null,
    ): PyOtelTracer = tracerProvider.getTracer(instrumentingModuleName, instrumentingLibraryVersion)

    public fun <R> withTracerProvider(
        provider: PyOtelTracerProvider,
        block: () -> R,
    ): R {
        val previous = tracerProvider
        tracerProvider = provider
        return try {
            block()
        } finally {
            tracerProvider = previous
        }
    }

    public suspend fun <R> withTracerProviderSuspend(
        provider: PyOtelTracerProvider,
        block: suspend () -> R,
    ): R {
        val previous = tracerProvider
        tracerProvider = provider
        return try {
            block()
        } finally {
            tracerProvider = previous
        }
    }
}

public interface PyOtelCounter {
    public fun add(
        amount: Long,
        attributes: Map<String, Any?>? = null,
    )

    public fun add(
        amount: Int,
        attributes: Map<String, Any?>? = null,
    ) {
        add(amount.toLong(), attributes)
    }
}

public open class PyOtelNoopCounter : PyOtelCounter {
    override fun add(
        amount: Long,
        attributes: Map<String, Any?>?,
    ) {}
}

public interface PyOtelHistogram {
    public fun record(
        amount: Double,
        attributes: Map<String, Any?>? = null,
    )

    public fun record(
        amount: Long,
        attributes: Map<String, Any?>? = null,
    ) {
        record(amount.toDouble(), attributes)
    }

    public fun record(
        amount: Int,
        attributes: Map<String, Any?>? = null,
    ) {
        record(amount.toDouble(), attributes)
    }
}

public open class PyOtelNoopHistogram : PyOtelHistogram {
    override fun record(
        amount: Double,
        attributes: Map<String, Any?>?,
    ) {}
}

public interface PyOtelMeter {
    public fun createCounter(
        name: String,
        unit: String = "",
        description: String = "",
    ): PyOtelCounter

    public fun createHistogram(
        name: String,
        unit: String = "",
        description: String = "",
    ): PyOtelHistogram = PyOtelNoopHistogram()
}

public open class PyOtelNoopMeter : PyOtelMeter {
    private val noopCounter = PyOtelNoopCounter()
    private val noopHistogram = PyOtelNoopHistogram()

    override fun createCounter(
        name: String,
        unit: String,
        description: String,
    ): PyOtelCounter = noopCounter

    override fun createHistogram(
        name: String,
        unit: String,
        description: String,
    ): PyOtelHistogram = noopHistogram
}

public interface PyOtelMeterProvider {
    public fun getMeter(
        name: String,
        version: String? = null,
    ): PyOtelMeter

    public fun shutdown() {}
}

public object PyOtelNoopMeterProvider : PyOtelMeterProvider {
    private val noopMeter = PyOtelNoopMeter()

    override fun getMeter(
        name: String,
        version: String?,
    ): PyOtelMeter = noopMeter
}

public object PyOtelMetrics {
    public var meterProvider: PyOtelMeterProvider = PyOtelNoopMeterProvider

    public fun getMeter(
        name: String,
        version: String? = null,
    ): PyOtelMeter = meterProvider.getMeter(name, version)

    public fun <R> withMeterProvider(
        provider: PyOtelMeterProvider,
        block: () -> R,
    ): R {
        val previous = meterProvider
        meterProvider = provider
        return try {
            block()
        } finally {
            meterProvider = previous
        }
    }

    public suspend fun <R> withMeterProviderSuspend(
        provider: PyOtelMeterProvider,
        block: suspend () -> R,
    ): R {
        val previous = meterProvider
        meterProvider = provider
        return try {
            block()
        } finally {
            meterProvider = previous
        }
    }
}

public data class PyOtelMetricDataPoint(
    public val value: Long,
    public val attributes: Map<String, Any?>,
)

public data class PyOtelHistogramDataPoint(
    public val sum: Double,
    public val count: Long,
    public val min: Double,
    public val max: Double,
    public val attributes: Map<String, Any?>,
)

public data class PyOtelRecordedMetric(
    public val name: String,
    public val dataPoints: List<PyOtelMetricDataPoint> = emptyList(),
    public val histogramDataPoints: List<PyOtelHistogramDataPoint> = emptyList(),
)

public data class PyOtelScopeMetrics(
    public val scopeName: String,
    public val scopeVersion: String?,
    public val metrics: List<PyOtelRecordedMetric>,
)

public data class PyOtelResourceMetrics(
    public val scopeMetrics: List<PyOtelScopeMetrics>,
)

public data class PyOtelMetricsData(
    public val resourceMetrics: List<PyOtelResourceMetrics>,
)

public class PyOtelInMemoryMetricReader {
    internal val counters: MutableList<PyOtelInMemoryCounter> = mutableListOf()
    internal val histograms: MutableList<PyOtelInMemoryHistogram> = mutableListOf()
    private val countersByKey: MutableMap<Triple<String, String?, String>, PyOtelInMemoryCounter> = LinkedHashMap()
    private val histogramsByKey: MutableMap<Triple<String, String?, String>, PyOtelInMemoryHistogram> = LinkedHashMap()

    internal fun getOrCreateCounter(
        scopeName: String,
        scopeVersion: String?,
        name: String,
    ): PyOtelInMemoryCounter {
        val key = Triple(scopeName, scopeVersion, name)
        return countersByKey.getOrPut(key) {
            PyOtelInMemoryCounter(scopeName = scopeName, scopeVersion = scopeVersion, name = name).also {
                counters.add(it)
            }
        }
    }

    internal fun getOrCreateHistogram(
        scopeName: String,
        scopeVersion: String?,
        name: String,
    ): PyOtelInMemoryHistogram {
        val key = Triple(scopeName, scopeVersion, name)
        return histogramsByKey.getOrPut(key) {
            PyOtelInMemoryHistogram(scopeName = scopeName, scopeVersion = scopeVersion, name = name).also {
                histograms.add(it)
            }
        }
    }

    public fun getMetricsData(): PyOtelMetricsData? {
        val byScope = LinkedHashMap<Pair<String, String?>, MutableList<PyOtelRecordedMetric>>()
        for (counter in counters) {
            val scopeKey = counter.scopeName to counter.scopeVersion
            val points = counter.snapshotDataPoints()
            if (points.isNotEmpty()) {
                byScope.getOrPut(scopeKey) { mutableListOf() }.add(
                    PyOtelRecordedMetric(name = counter.name, dataPoints = points),
                )
            }
        }
        for (histogram in histograms) {
            val scopeKey = histogram.scopeName to histogram.scopeVersion
            val points = histogram.snapshotDataPoints()
            if (points.isNotEmpty()) {
                byScope.getOrPut(scopeKey) { mutableListOf() }.add(
                    PyOtelRecordedMetric(name = histogram.name, histogramDataPoints = points),
                )
            }
        }
        val scopeMetrics =
            byScope.entries.map { (scopeKey, recordedMetrics) ->
                PyOtelScopeMetrics(
                    scopeName = scopeKey.first,
                    scopeVersion = scopeKey.second,
                    metrics = recordedMetrics.toList(),
                )
            }
        return PyOtelMetricsData(
            resourceMetrics = listOf(PyOtelResourceMetrics(scopeMetrics = scopeMetrics)),
        )
    }
}

internal class PyOtelInMemoryCounter(
    val scopeName: String,
    val scopeVersion: String?,
    val name: String,
) : PyOtelCounter {
    private val totals: MutableMap<Map<String, Any?>, Long> = LinkedHashMap()

    override fun add(
        amount: Long,
        attributes: Map<String, Any?>?,
    ) {
        val key = attributes?.toMap().orEmpty()
        totals[key] = (totals[key] ?: 0L) + amount
    }

    fun snapshotDataPoints(): List<PyOtelMetricDataPoint> =
        totals.entries.map { (attrs, total) ->
            PyOtelMetricDataPoint(value = total, attributes = attrs)
        }
}

internal class PyOtelInMemoryHistogram(
    val scopeName: String,
    val scopeVersion: String?,
    val name: String,
) : PyOtelHistogram {
    private data class Bucket(
        var sum: Double = 0.0,
        var count: Long = 0L,
        var min: Double = Double.POSITIVE_INFINITY,
        var max: Double = Double.NEGATIVE_INFINITY,
    )

    private val buckets: MutableMap<Map<String, Any?>, Bucket> = LinkedHashMap()

    override fun record(
        amount: Double,
        attributes: Map<String, Any?>?,
    ) {
        val key = attributes?.toMap().orEmpty()
        val bucket = buckets.getOrPut(key) { Bucket() }
        bucket.sum += amount
        bucket.count += 1L
        if (amount < bucket.min) bucket.min = amount
        if (amount > bucket.max) bucket.max = amount
    }

    fun snapshotDataPoints(): List<PyOtelHistogramDataPoint> =
        buckets.entries.map { (attrs, bucket) ->
            PyOtelHistogramDataPoint(
                sum = bucket.sum,
                count = bucket.count,
                min = bucket.min,
                max = bucket.max,
                attributes = attrs,
            )
        }
}

private class PyOtelInMemoryMeter(
    private val reader: PyOtelInMemoryMetricReader,
    private val scopeName: String,
    private val scopeVersion: String?,
) : PyOtelMeter {
    override fun createCounter(
        name: String,
        unit: String,
        description: String,
    ): PyOtelCounter = reader.getOrCreateCounter(scopeName = scopeName, scopeVersion = scopeVersion, name = name)

    override fun createHistogram(
        name: String,
        unit: String,
        description: String,
    ): PyOtelHistogram = reader.getOrCreateHistogram(scopeName = scopeName, scopeVersion = scopeVersion, name = name)
}

public class PyOtelInMemoryMeterProvider(
    public val metricReaders: List<PyOtelInMemoryMetricReader>,
) : PyOtelMeterProvider {
    private var isShutdown: Boolean = false

    override fun getMeter(
        name: String,
        version: String?,
    ): PyOtelMeter {
        val primaryReader = metricReaders.firstOrNull() ?: return PyOtelNoopMeter()
        return PyOtelInMemoryMeter(primaryReader, scopeName = name, scopeVersion = version)
    }

    override fun shutdown() {
        isShutdown = true
    }

    public fun isShutdown(): Boolean = isShutdown
}
