package io.github.kotlinmania.kmpy.lang

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PyWave2BridgePrimitivesTest {
    private fun <T> runSuspendImmediate(block: suspend () -> T): T {
        var outcome: Result<T>? = null
        block.startCoroutine(
            object : Continuation<T> {
                override val context: CoroutineContext = EmptyCoroutineContext

                override fun resumeWith(result: Result<T>) {
                    outcome = result
                }
            },
        )
        return checkNotNull(outcome) { "Suspend block did not complete synchronously" }.getOrThrow()
    }

    @Test
    fun pyFindMatchesPythonSemantics() {
        assertEquals(1, "<script src='a'>".pyFind("script"))
        assertEquals(9, "<script><script>".pyFind("script", start = 2))
        assertEquals(-1, "hello".pyFind("ell", start = 0, end = 3))
        assertEquals(1, "hello".pyFind("ell", start = 0, end = 4))
        assertEquals(2, "hello".pyFind("l", start = -3, end = -1))
        assertEquals(-1, "hello".pyFind("l", start = 4, end = 2))
        assertEquals(5, "hello".pyFind("", start = 10))
        assertEquals(2, "hello".pyFind("", start = 2, end = 4))
    }

    @Test
    fun pyRSplitMatchesPythonSemantics() {
        assertEquals(listOf("a", "b", "c"), "  a  b  c  ".pyRSplit())
        assertEquals(listOf("  a  b  c"), "  a  b  c  ".pyRSplit(maxsplit = 0))
        assertEquals(listOf("  a  b", "c"), "  a  b  c  ".pyRSplit(maxsplit = 1))
        assertEquals(listOf("  a", "b", "c"), "  a  b  c  ".pyRSplit(maxsplit = 2))
        assertEquals(emptyList(), "   ".pyRSplit())
        assertEquals(emptyList(), "".pyRSplit())

        assertEquals(listOf("user", "host", "domain"), "user@host@domain".pyRSplit("@"))
        assertEquals(listOf("user@host", "domain"), "user@host@domain".pyRSplit("@", 1))
        assertEquals(listOf("a::b::"), "a::b::".pyRSplit("::", 0))
        assertEquals(listOf("a::b", ""), "a::b::".pyRSplit("::", 1))
        assertEquals(listOf("a", "b", ""), "a::b::".pyRSplit("::"))
        assertEquals(listOf("", "a"), "::a".pyRSplit("::"))
        assertEquals(listOf("a", ""), "aaa".pyRSplit("aa"))
        assertEquals(listOf(""), "".pyRSplit("::"))
        assertFailsWith<IllegalArgumentException> { "abc".pyRSplit("") }
    }

    @Test
    fun pyAsyncLockAcquireReleaseWaiterAndPyAsyncUse() {
        val lock = PyAsyncLock()
        assertFalse(lock.locked())

        runSuspendImmediate {
            lock.pyAsyncUse {
                assertTrue(lock.locked())
            }
        }
        assertFalse(lock.locked())

        assertFailsWith<IllegalStateException> {
            runSuspendImmediate {
                lock.pyAsyncUse {
                    assertTrue(lock.locked())
                    error("boom")
                }
            }
        }
        assertFalse(lock.locked())

        runSuspendImmediate {
            assertTrue(lock.acquire())
        }
        assertTrue(lock.locked())
        var secondAcquired = false
        val waitingStarter: suspend () -> Unit = {
            lock.acquire()
            secondAcquired = true
        }
        var secondFinished = false
        waitingStarter.startCoroutine(
            object : Continuation<Unit> {
                override val context: CoroutineContext = EmptyCoroutineContext

                override fun resumeWith(result: Result<Unit>) {
                    result.getOrThrow()
                    secondFinished = true
                }
            },
        )
        assertFalse(secondAcquired)
        assertFalse(secondFinished)
        lock.release()
        assertTrue(secondAcquired)
        assertTrue(secondFinished)
        assertTrue(lock.locked())
        lock.release()
        assertFalse(lock.locked())
        assertFailsWith<PyRuntimeError> { lock.release() }
    }

    @Test
    fun pyLockAcquireReleaseAndPyUse() {
        val lock = PyLock()
        assertFalse(lock.locked())
        val out =
            lock.pyUse {
                assertTrue(lock.locked())
                assertFalse(lock.acquire(blocking = false))
                "ok"
            }
        assertEquals("ok", out)
        assertFalse(lock.locked())

        assertFailsWith<IllegalStateException> {
            lock.pyUse {
                assertTrue(lock.locked())
                error("boom")
            }
        }
        assertFalse(lock.locked())
        assertFailsWith<PyRuntimeError> { lock.release() }
    }

    @Test
    fun pyRLockEventAndSemaphoreBasics() {
        val rlock = PyRLock()
        assertFalse(rlock.locked())
        assertTrue(rlock.acquire())
        assertTrue(rlock.acquire())
        assertTrue(rlock.locked())
        rlock.release()
        assertTrue(rlock.locked())
        rlock.release()
        assertFalse(rlock.locked())
        assertFailsWith<PyRuntimeError> { rlock.release() }

        val event = PyEvent()
        assertFalse(event.isSet())
        assertFalse(event.wait(timeout = 0.0))
        event.set()
        assertTrue(event.isSet())
        assertTrue(event.wait(timeout = 1.0))
        event.clear()
        assertFalse(event.isSet())

        val sem = PySemaphore(value = 2)
        assertTrue(sem.acquire(blocking = false))
        assertTrue(sem.acquire(blocking = false))
        assertFalse(sem.acquire(blocking = false))
        sem.release()
        assertTrue(sem.acquire(blocking = false))
        sem.release(n = 2)
        assertFailsWith<IllegalArgumentException> { PySemaphore(value = -1) }
    }

    @Test
    fun pyPopItemRemovesLastOrFirstEntry() {
        val map = linkedMapOf("a" to 1, "b" to 2, "c" to 3)
        assertEquals("c" to 3, map.pyPopItem())
        assertEquals("a" to 1, map.pyPopItem(last = false))
        assertEquals("b" to 2, map.pyPopItem(last = true))
        assertFailsWith<NoSuchElementException> { map.pyPopItem() }
    }
}
