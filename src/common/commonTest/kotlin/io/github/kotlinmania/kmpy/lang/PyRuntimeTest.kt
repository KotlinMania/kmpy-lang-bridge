package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PyRuntimeTest {
    @Test
    fun runtimeEnvironMetadataUrlQuoteLoggingAndCallable2Work() {
        PyImportlibMetadata.registerVersion("sample-dist", "1.0.0")
        assertEquals("1.0.0", PyImportlibMetadata.version("sample-dist"))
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

        val vararg =
            object : PyVarargCallable {
                override fun call(
                    args: List<Any?>,
                    kwargs: Map<String, Any?>,
                ): Any? = "v:${args.joinToString(",")}:${kwargs.size}"
            }
        assertTrue(pyIsCallable(vararg))
        assertEquals("v::0", pyCall0(vararg))
        assertEquals("v:one:0", pyCall1(vararg, "one"))
        assertEquals("v:a,b:0", pyCall2(vararg, "a", "b"))
        assertNull(pyAsVarargCallable(null))
        val fn1Callable = pyAsVarargCallable({ x: Any? -> "f1:$x" })
        assertEquals("f1:hi", fn1Callable?.call(listOf("hi")))
        val fn2Callable = pyAsVarargCallable({ a: Any?, b: Any? -> "f2:$a:$b" })
        assertEquals("f2:x:y", fn2Callable?.call(listOf("x", "y")))
        val unitFn = { _: Any? -> Unit }
        assertNull(pyCallVararg(unitFn, listOf("ignored")))
        assertNull(pyAsVarargCallable(unitFn)?.call(listOf("ignored")))

        assertEquals(123, pyToInt(" 123 ".encodeToByteArray()))
        assertEquals(45, pyToInt(PyByteArray("45".encodeToByteArray())))
        assertFailsWith<IllegalArgumentException> { pyToInt("abc".encodeToByteArray()) }

        assertEquals("b'foo bar'", pyRepr("foo bar".encodeToByteArray()))
        assertEquals("b'bar\\rbaz'", pyRepr("bar\rbaz".encodeToByteArray()))
        assertEquals("b'\\x00\\xff'", pyRepr(byteArrayOf(0x00, 0xFF.toByte())))
        assertEquals("b\"it's\"", pyRepr("it's".encodeToByteArray()))
        assertEquals("b'a\"\\'b'", pyRepr("a\"'b".encodeToByteArray()))
        assertEquals("bytearray(b'hi')", pyRepr(PyByteArray("hi".encodeToByteArray())))

        assertEquals("k" to 1, pyUnpackPair("k" to 1))
        assertEquals("k" to 2, pyUnpackPair(listOf("k", 2)))
        assertFailsWith<IllegalArgumentException> { pyUnpackPair(listOf("onlyOne")) }
        assertFailsWith<IllegalArgumentException> { pyUnpackPair("notPair") }

        val set = linkedSetOf("alpha", "beta")
        assertEquals("alpha", set.pyPop())
        assertEquals(linkedSetOf("beta"), set)
        assertEquals("beta", set.pyPop())
        assertFailsWith<NoSuchElementException> { set.pyPop() }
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
