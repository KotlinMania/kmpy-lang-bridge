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

class PyWave3BridgePrimitivesTest {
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
    fun pyDatetimeIsoformatFromisoformatReplaceAndMinusMatchPython() {
        val dt = PyDatetime.fromisoformat("2024-02-29T12:34:56.789000+00:00")
        assertEquals(PyTimezone.UTC, dt.tzinfo)
        assertEquals("2024-02-29T12:34:56.789000+00:00", dt.isoformat())

        val naive = PyDatetime.fromisoformat("2024-03-01 08:15:30")
        assertNull(naive.tzinfo)
        assertEquals("2024-03-01T08:15:30", naive.isoformat())

        val zonedZ = PyDatetime.fromisoformat("2024-03-01T08:15:30Z")
        assertEquals(PyTimezone.UTC, zonedZ.tzinfo)
        assertEquals("2024-03-01T08:15:30+00:00", zonedZ.isoformat())

        val naiveToUtc = naive.replace(tzinfo = PyTimezone.UTC)
        assertEquals(zonedZ.timestamp(), naiveToUtc.timestamp())
        assertEquals("2024-03-01T08:15:30+00:00", naiveToUtc.isoformat())

        val plusTwo = PyDatetime.fromisoformat("2024-03-01T10:15:30+02:00")
        assertEquals(zonedZ.timestamp(), plusTwo.timestamp())
        assertEquals("2024-03-01T10:15:30+02:00", plusTwo.isoformat())

        val shifted = plusTwo.replace(tzinfo = PyTimezone(3_600L))
        assertEquals("2024-03-01T10:15:30+01:00", shifted.isoformat())

        val delta = plusTwo - shifted
        assertEquals(-3_600.0, delta.totalSeconds())

        assertFailsWith<IllegalArgumentException> { PyDatetime.fromisoformat("not-a-date") }
        assertFailsWith<IllegalArgumentException> { PyDatetime.fromisoformat("2023-02-29T00:00:00Z") }
        assertFailsWith<IllegalArgumentException> { PyDatetime.fromisoformat("2024-13-01T00:00:00Z") }
    }

    @Test
    fun pyEmailUtilsParsedateToDatetimeParsesRfc2822Dates() {
        val gmt = PyEmailUtils.parsedateToDatetime("Wed, 21 Oct 2015 07:28:00 GMT")
        assertEquals(PyTimezone.UTC, gmt.tzinfo)
        assertEquals("2015-10-21T07:28:00+00:00", gmt.isoformat())

        val offset = PyEmailUtils.parsedateToDatetime("21 Oct 2015 00:28:00 -0700")
        assertEquals(gmt.timestamp(), offset.timestamp())
        assertEquals("2015-10-21T00:28:00-07:00", offset.isoformat())

        val naive = PyEmailUtils.parsedateToDatetime("21 Oct 2015 07:28:00 -0000")
        assertNull(naive.tzinfo)

        assertFailsWith<IllegalArgumentException> { PyEmailUtils.parsedateToDatetime("invalid") }
    }

    @Test
    fun pyUrlParseQslUrlencodeAndUrlunsplitMatchPython() {
        assertEquals(
            listOf("a" to "1", "b" to "hello world", "empty" to "", "ignored" to ""),
            PyUrl.parseQsl("a=1&b=hello+world&empty=&ignored", keepBlankValues = true),
        )
        assertEquals(
            listOf("a" to "1"),
            PyUrl.parseQsl("a=1&empty=&ignored", keepBlankValues = false),
        )

        val encoded = PyUrl.urlencode(linkedMapOf("q" to "a b", "negotiateVersion" to "1"))
        assertEquals("q=a+b&negotiateVersion=1", encoded)

        assertEquals(
            "https://example.com/hub/negotiate?negotiateVersion=1#frag",
            PyUrl.urlunsplit("https", "example.com", "/hub/negotiate", "negotiateVersion=1", "frag"),
        )
        assertEquals(
            "https://example.com/hub",
            PyUrl.urlunsplit(listOf("https", "example.com", "/hub", "", "")),
        )
    }

    @Test
    fun pyHttpResponseIsSuccessReflects2xxStatusCodes() {
        assertTrue(PyHttpResponse(statusCode = 200).isSuccess)
        assertTrue(PyHttpResponse(statusCode = 299).isSuccess)
        assertFalse(PyHttpResponse(statusCode = 199).isSuccess)
        assertFalse(PyHttpResponse(statusCode = 302).isSuccess)
        assertFalse(PyHttpResponse(statusCode = 404).isSuccess)
    }

    @Test
    fun pyAsyncWithTimeoutHandlesImmediateAndExpiredDeadlines() {
        val noLimit = runSuspendImmediate { pyAsyncWithTimeout(null) { "ok" } }
        assertEquals("ok", noLimit)

        val withinLimit = runSuspendImmediate { pyAsyncWithTimeout(5.0) { 42 } }
        assertEquals(42, withinLimit)

        assertFailsWith<PyTimeoutError> {
            runSuspendImmediate { pyAsyncWithTimeout(0.0) { "unreachable" } }
        }
        assertFailsWith<PyTimeoutError> {
            runSuspendImmediate { pyAsyncWithTimeout(-1.0) { "unreachable" } }
        }
    }
}
