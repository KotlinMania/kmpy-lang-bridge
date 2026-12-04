package io.github.kotlinmania.kmpy.lang

public interface PyContextManager<out T> {
    public fun enter(): T

    public fun exit()
}

public inline fun <T, R> PyContextManager<T>.pyUse(block: (T) -> R): R {
    val resource = enter()
    return try {
        block(resource)
    } finally {
        exit()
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

public interface PyOtelMeter {
    public fun createCounter(
        name: String,
        unit: String = "",
        description: String = "",
    ): PyOtelCounter
}

public open class PyOtelNoopMeter : PyOtelMeter {
    private val noopCounter = PyOtelNoopCounter()

    override fun createCounter(
        name: String,
        unit: String,
        description: String,
    ): PyOtelCounter = noopCounter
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

public data class PyOtelRecordedMetric(
    public val name: String,
    public val dataPoints: List<PyOtelMetricDataPoint>,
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

private class PyOtelInMemoryMeter(
    private val reader: PyOtelInMemoryMetricReader,
    private val scopeName: String,
    private val scopeVersion: String?,
) : PyOtelMeter {
    override fun createCounter(
        name: String,
        unit: String,
        description: String,
    ): PyOtelCounter {
        val counter = PyOtelInMemoryCounter(scopeName = scopeName, scopeVersion = scopeVersion, name = name)
        reader.counters.add(counter)
        return counter
    }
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
