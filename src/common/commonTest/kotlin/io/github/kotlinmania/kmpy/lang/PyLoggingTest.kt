package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PyLoggingTest {
    @Test
    fun logRecordAndJsonDumps() {
        val record = PyLogRecord(name = "teams.test", levelName = "info", msg = "hello")
        assertEquals("hello", record.getMessage())
        assertTrue(PyLogFilter().filter(record))
        assertEquals("hello", PyLogFormatter().format(record))
        assertEquals("DEBUG", PyLogging.getLevelName(PyLogging.DEBUG))
        assertEquals("INFO", PyLogging.getLevelName(PyLogging.INFO))
        assertEquals("WARNING", PyLogging.getLevelName(PyLogging.WARNING))
        assertEquals("ERROR", PyLogging.getLevelName(PyLogging.ERROR))
        assertEquals("CRITICAL", PyLogging.getLevelName(PyLogging.CRITICAL))
        assertEquals("Level 123", PyLogging.getLevelName(123))

        val dumped = pyJsonDumps(mapOf("a" to 1, "b" to listOf("x", true, null)), indent = 2)
        assertEquals(
            "{\n  \"a\": 1,\n  \"b\": [\n    \"x\",\n    true,\n    null\n  ]\n}",
            dumped,
        )
    }
}
