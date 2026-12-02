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

class PyHttpTest {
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
    fun queryParamsAndUrlResolutionHandleMapsTuplesAndEncoding() {
        val fromMap =
            PyHttpQueryParams.from(
                mapOf("item" to listOf("one", "two"), "count" to 2, "enabled" to true, "missing" to null),
            )
        assertEquals(listOf("one", "two"), fromMap.getList("item"))
        assertEquals(listOf("2"), fromMap.getList("count"))
        assertEquals(listOf("true"), fromMap.getList("enabled"))
        assertEquals(emptyList(), fromMap.getList("missing"))

        val base = PyHttpUrl("https://example.com/v1/")
        val resolved = base.resolve("messages").withParams(listOf("a" to "1 2", "a" to "3"))
        assertEquals("https://example.com/v1/messages?a=1%202&a=3", resolved.toString())
        assertEquals(listOf("1 2", "3"), resolved.params.getList("a"))
    }

    @Test
    fun asyncClientDispatchesHooksStatusErrorsAndMultipart() {
        val events = mutableListOf<String>()
        val client =
            PyHttpAsyncClient(
                baseUrl = "https://example.test",
                headers = mapOf("X-Default" to "one"),
                transport =
                    PyHttpMockTransport { req ->
                        if (req.url.toString().endsWith("/fail")) {
                            PyHttpResponse(statusCode = 403, request = req)
                        } else {
                            PyHttpResponse(statusCode = 200, json = mapOf("method" to req.method), request = req)
                        }
                    },
            )
        val requestHook: suspend (Any) -> Unit = { arg -> events += "req:${(arg as PyHttpRequest).method}" }
        val responseHook: suspend (Any) -> Unit = { arg -> events += "resp:${(arg as PyHttpResponse).statusCode}" }
        client.eventHooks =
            client.eventHooks +
            mapOf(
                "request" to listOf<Any>(requestHook),
                "response" to listOf<Any>(responseHook),
            )

        val ok =
            runSuspendBlocking {
                client.request(
                    "POST",
                    "/upload",
                    data = mapOf("field" to "value"),
                    files = mapOf("upload" to PyHttpFilePart("test.txt", PyBytesIO("payload".encodeToByteArray()), "text/plain")),
                    kwargs = mapOf("timeout" to 2),
                )
            }
        assertEquals(200, ok.statusCode)
        assertEquals(mapOf("method" to "POST"), ok.json())
        assertEquals(listOf("req:POST", "resp:200"), events)
        assertEquals(mapOf("connect" to 2.0, "read" to 2.0, "write" to 2.0, "pool" to 2.0), ok.request?.extensions?.get("timeout"))
        assertTrue(
            ok.request
                ?.content
                ?.decodeToString()
                ?.contains("filename=\"test.txt\"") == true,
        )

        val err =
            assertFailsWith<PyHttpStatusError> {
                runSuspendBlocking {
                    client.request("GET", "/fail").raiseForStatus()
                }
            }
        assertEquals(403, err.response.statusCode)

        val liveClient = PyHttpAsyncClient()
        assertFailsWith<PyHttpTransportNotConfiguredException> {
            runSuspendBlocking { liveClient.request("GET", "https://example.test") }
        }
    }

    @Test
    fun loggerSplitWhitespaceAndAwaitableWork() {
        val logger = PyLogging.getLogger("test.http")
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
