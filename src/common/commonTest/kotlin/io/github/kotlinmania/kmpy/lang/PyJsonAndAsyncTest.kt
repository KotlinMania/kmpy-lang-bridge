package io.github.kotlinmania.kmpy.lang

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal fun <T> runSuspendBlocking(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(
        object : Continuation<T> {
            override val context: CoroutineContext = EmptyCoroutineContext

            override fun resumeWith(result: Result<T>) {
                outcome = result
            }
        },
    )
    return checkNotNull(outcome).getOrThrow()
}

class PyJsonAndAsyncTest {
    @Test
    fun jsonLoadsParsesPrimitivesCollectionsAndTracksErrorOffset() {
        val parsed = pyJsonLoads("""{"ok": true, "n": 42, "items": [1, "a\nb", null]}""")
        assertEquals(
            mapOf(
                "ok" to true,
                "n" to 42L,
                "items" to listOf(1L, "a\nb", null),
            ),
            parsed,
        )

        val emptyErr = assertFailsWith<PyJsonDecodeError> { pyJsonLoads("") }
        assertEquals(0, emptyErr.pos)

        val blankErr = assertFailsWith<PyJsonDecodeError> { pyJsonLoads("   ") }
        assertEquals(0, blankErr.pos)

        val midErr = assertFailsWith<PyJsonDecodeError> { pyJsonLoads("{\"bad\": }") }
        assertTrue(midErr.pos > 0)
    }

    @Test
    fun bytesIoAsStringMapAndAsListWork() {
        val bio = PyIo.BytesIO("hello".encodeToByteArray())
        assertEquals("hello", bio.read().decodeToString())
        assertEquals("", bio.read().decodeToString())
        bio.seek(2)
        assertEquals("llo", bio.read().decodeToString())

        assertEquals(mapOf("a" to 1, "b" to "x"), pyAsStringMap(mapOf("a" to 1, "b" to "x"), "payload"))
        assertFailsWith<IllegalArgumentException> { pyAsStringMap("not-a-map", "payload") }
        assertFailsWith<IllegalArgumentException> { pyAsStringMap(mapOf(1 to "a"), "payload") }

        assertEquals(listOf("x", 2), pyAsList(listOf("x", 2), "items"))
        assertFailsWith<IllegalArgumentException> { pyAsList("not-a-list", "items") }
    }

    @Test
    fun loggerSplitWhitespaceAndAwaitableWork() {
        val logger = PyLogging.getLogger("test.runtime")
        logger.setLevel(10)
        assertEquals(10, logger.level)
        assertEquals(listOf("a", "b", "c"), pySplitWhitespace("  a\tb\n c  "))

        val fn: () -> String = { "ok" }
        assertTrue(pyIsCallable(fn))
        assertFalse(pyIsCallable("nope"))
        assertEquals("ok", pyCall0(fn))

        val awaitable = pyAsync { "async-ok" }
        assertTrue(pyIsAwaitable(awaitable))
        assertFalse(pyIsAwaitable("plain"))
        assertEquals("async-ok", runSuspendBlocking { pyAwait(awaitable) })
        assertNull(runSuspendBlocking { pyAwait(null) })
    }
}
