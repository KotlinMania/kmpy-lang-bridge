package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PyOtelAndRuntimeTest {
    @Test
    fun otelNoopAndInMemoryProvidersWork() {
        val noopTracer = PyOtelTrace.getTracer("Microsoft.Teams.Api", "2.2.1")
        val used =
            noopTracer
                .startAsCurrentSpan(
                    "microsoft.teams.api.client",
                    attributes = mapOf("operation" to "create"),
                    kind = PyOtelSpanKind.CLIENT,
                    recordException = false,
                    setStatusOnException = false,
                ).pyUse { span ->
                    span.setAttribute("activity.id", "act-1")
                    span.recordException(IllegalStateException("boom"))
                    span.setStatus(PyOtelStatus(PyOtelStatusCode.ERROR, "boom"))
                    "ok"
                }
        assertEquals("ok", used)

        val reader = PyOtelInMemoryMetricReader()
        val provider = PyOtelInMemoryMeterProvider(listOf(reader))
        PyOtelMetrics.withMeterProvider(provider) {
            val meter = PyOtelMetrics.getMeter("Microsoft.Teams.Api", version = "2.2.1")
            val calls = meter.createCounter("microsoft.teams.outbound.calls")
            calls.add(1, mapOf("operation" to "create"))
        }
        val metrics =
            reader
                .getMetricsData()!!
                .resourceMetrics
                .single()
                .scopeMetrics
                .single()
                .metrics
        assertEquals(1, metrics.size)
        assertEquals("microsoft.teams.outbound.calls", metrics[0].name)
        assertEquals(1L, metrics[0].dataPoints.single().value)
        assertEquals(mapOf<String, Any?>("operation" to "create"), metrics[0].dataPoints.single().attributes)
        provider.shutdown()
        assertTrue(provider.isShutdown())
    }

    @Test
    fun runtimeEnvironMetadataUrlQuoteLoggingAndCallable2Work() {
        assertEquals("2.2.1", PyImportlibMetadata.version("microsoft-teams-api"))
        assertFailsWith<IllegalArgumentException> {
            PyImportlibMetadata.version("missing-dist")
        }

        assertNull(PyOs.environ.get("KMPY_TEST_ENV_KEY"))
        val inner =
            PyOs.environ.withOverride("KMPY_TEST_ENV_KEY", "https://example.test") {
                assertEquals("https://example.test", PyOs.getenv("KMPY_TEST_ENV_KEY"))
                "inside"
            }
        assertEquals("inside", inner)
        assertNull(PyOs.environ.get("KMPY_TEST_ENV_KEY"))

        assertEquals("a%2Fb%20c%3F%23", pyUrlQuote("a/b c?#", safe = ""))
        assertEquals("a/b%20c", pyUrlQuote("a/b c"))

        val logger = PyLogging.getLogger("test.exc")
        val records = mutableListOf<PyLogRecord>()
        logger.onRecord = { rec -> records += rec }
        try {
            logger.warning("warn", excInfo = IllegalArgumentException("bad"))
        } finally {
            logger.onRecord = null
        }
        assertEquals(1, records.size)
        assertEquals("WARNING", records[0].levelName)
        assertEquals("warn", records[0].getMessage())
        assertTrue(records[0].excInfo is IllegalArgumentException)

        val fn2: (Any?, Any?) -> Any? = { a, b -> "$a:$b" }
        assertTrue(pyIsCallable(fn2))
        assertEquals("s:t", pyCall2(fn2, "s", "t"))

        val c2 =
            object : PyCallable2 {
                override fun invoke(
                    arg1: Any?,
                    arg2: Any?,
                ): Any? = "obj:$arg1:$arg2"
            }
        assertTrue(pyIsCallable(c2))
        assertEquals("obj:x:y", pyCall2(c2, "x", "y"))
    }

    @Test
    fun catchWarningsSuspendRecordsWarnings() {
        val recorded =
            runSuspendBlocking {
                PyWarnings.catchWarningsSuspend(record = true) { w ->
                    PyWarnings.simplefilter("always")
                    PyWarnings.warn(PyDeprecationWarning("deprecated"))
                    w.toList()
                }
            }
        assertEquals(1, recorded.size)
        assertEquals("deprecated", recorded[0].message)
    }
}
