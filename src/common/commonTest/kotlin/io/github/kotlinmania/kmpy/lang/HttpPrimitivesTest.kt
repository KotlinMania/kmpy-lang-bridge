package io.github.kotlinmania.kmpy.lang

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HttpPrimitivesTest {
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
    fun urlparseBytesParsesComponents() {
        val parsed = PyUrl.urlparse("https://example.com:8443/items?q=1".encodeToByteArray())
        assertContentEquals("https".encodeToByteArray(), parsed.scheme)
        assertContentEquals("example.com".encodeToByteArray(), parsed.hostname ?: ByteArray(0))
        assertEquals(8443, parsed.port)
        assertContentEquals("/items".encodeToByteArray(), parsed.path)
        assertContentEquals("q=1".encodeToByteArray(), parsed.query)

        val rel = PyUrl.urlparse("/just/path".encodeToByteArray())
        assertContentEquals(ByteArray(0), rel.scheme)
        assertNull(rel.hostname)
        assertContentEquals("/just/path".encodeToByteArray(), rel.path)
    }

    @Test
    fun standardBase64EncodeAndDecode() {
        val raw = "user:pa??wd>>".encodeToByteArray()
        val encoded = PyBase64.b64encode(raw)
        assertEquals("dXNlcjpwYT8/d2Q+Pg==", encoded.decodeToString())
        assertContentEquals(raw, PyBase64.b64decode(encoded))
    }

    @Test
    fun syncAndAsyncContextHelpersWork() {
        var closed = false
        val gen =
            object : PyAsyncGenerator<Int> {
                override suspend fun anext(): Int = 42

                override suspend fun aclose() {
                    closed = true
                }
            }
        PyNullContext("sync").pyUse { value ->
            assertEquals("sync", value)
        }
        runSuspendImmediate {
            pyAclosing(gen).pyAsyncUse { opened ->
                assertEquals(42, opened.anext())
                assertFalse(closed)
            }
            assertTrue(closed)

            pyAsyncNullContext("async").pyAsyncUse { value ->
                assertEquals("async", value)
            }
        }
    }
}
