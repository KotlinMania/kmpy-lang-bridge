package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class TestMapping(
    initial: Map<String, Any?> = emptyMap(),
) : PyStringMutableMapping() {
    private val backing = LinkedHashMap<String, Any?>(initial)

    override fun getItem(key: String): Any? {
        if (key !in backing) throw PyKeyError(key)
        return backing[key]
    }

    override fun setItem(
        key: String,
        value: Any?,
    ) {
        backing[key] = value
    }

    override fun delItem(key: String) {
        if (key !in backing) throw PyKeyError(key)
        backing.remove(key)
    }

    override fun iterator(): Iterator<String> = backing.keys.toList().iterator()

    override val size: Int
        get() = backing.size
}

class PyPhase2BridgePrimitivesTest {
    @Test
    fun urlParseAndSplitWork() {
        val parsed = PyUrl.urlparse("HTTPS://User@Example.COM:8443/v1.0/items;p=1?a=2#frag")
        assertEquals("https", parsed.scheme)
        assertEquals("User@Example.COM:8443", parsed.netloc)
        assertEquals("example.com", parsed.hostname)
        assertEquals(8443, parsed.port)
        assertEquals("/v1.0/items", parsed.path)
        assertEquals("p=1", parsed.params)
        assertEquals("a=2", parsed.query)
        assertEquals("frag", parsed.fragment)

        val ipv6 = PyUrl.urlparse("http://[::1]:3000/v3/attachments/abc/views/original")
        assertEquals("http", ipv6.scheme)
        assertEquals("::1", ipv6.hostname)
        assertEquals(3000, ipv6.port)
        assertEquals("/v3/attachments/abc/views/original", ipv6.path)

        val split = PyUrl.urlsplit("https://example.test/a;b?q=1#f")
        assertEquals("/a;b", split.path)
        assertEquals("", split.params)

        assertFailsWith<IllegalArgumentException> {
            PyUrl.urlparse("http://[::1/bad")
        }
        assertFailsWith<IllegalArgumentException> {
            PyUrl.urlparse("http://localhost:notaport/bad")
        }
    }

    @Test
    fun randomMappingRegexAndBytesWork() {
        val value = PyRandom.uniform(1.0, 2.0)
        assertTrue(value >= 1.0 && value <= 2.0)
        val r = PyRandom.random()
        assertTrue(r >= 0.0 && r < 1.0)

        val map = TestMapping(mapOf("a" to 1))
        assertEquals(1, map["a"])
        assertEquals(1, map.getOrDefault("a"))
        assertNull(map.getOrDefault("missing"))
        map["b"] = 2
        assertEquals(2, map.pop("b"))
        assertFalse("b" in map)
        assertEquals(42, map.setdefault("c", 42))
        assertEquals(listOf("a", "c"), map.keys())
        map.clear()
        assertEquals(0, map.size)

        val imgRe = PyRegex.compile("/v3/attachments/([A-Za-z0-9_.-]+)/views/original$", PyRegex.IGNORECASE)
        val matched = imgRe.search("/api/V3/ATTACHMENTS/att-1/views/ORIGINAL")
        assertEquals("att-1", matched?.group(1))
        val typeRe = PyRegex.compile("^image/([A-Za-z0-9_.+-]+)", PyRegex.IGNORECASE)
        assertEquals("PNG", typeRe.match("IMAGE/PNG; charset=utf-8")?.group(1))
        assertEquals(listOf("<b>", "</b>", "<i>", "</i>"), PyRegex.findall("<[^>]+>", "<b>hi</b><i>!</i>"))

        val gif = "GIF89a...".encodeToByteArray()
        assertTrue(gif.pyStartsWithAny(listOf("GIF87a".encodeToByteArray(), "GIF89a".encodeToByteArray())))
        val webp = "RIFF1234WEBP".encodeToByteArray()
        assertTrue(webp.pyStartsWith("WEBP".encodeToByteArray(), 8))
    }

    @Test
    fun contextManagerJsonTimeAsyncAndRegexWork() {
        var exitErr: Throwable? = null
        val cm =
            object : PyContextManager<String> {
                override fun enter(): String = "res"

                override fun exit() {}

                override fun exit(exception: Throwable?): Boolean {
                    exitErr = exception
                    return false
                }
            }
        assertEquals("res-ok", cm.pyUse { "$it-ok" })
        assertNull(exitErr)
        assertFailsWith<IllegalStateException> {
            cm.pyUse { throw IllegalStateException("fail") }
        }
        assertEquals("fail", exitErr?.message)

        assertEquals("'a\\nb'", pyRepr("a\nb"))
        assertEquals("None", pyRepr(null))
        assertTrue(pyIsInstanceOfAny(IllegalArgumentException("x"), listOf(IllegalArgumentException::class)))
        assertFalse(pyIsInstanceOfAny(IllegalStateException("x"), listOf(IllegalArgumentException::class)))

        val circular = linkedMapOf<String, Any?>()
        circular["self"] = circular
        assertFailsWith<IllegalArgumentException> {
            PyJson.dumps(circular, sortKeys = true, separators = "," to ":", default = ::pyRepr)
        }
        assertEquals("""{"v":"'hi'"}""", PyJson.dumps(mapOf("v" to "'hi'")))
        assertTrue(PyTime.perfCounter() >= 0.0)

        val event = PyAsyncEvent()
        assertFalse(event.isSet())
        event.set()
        assertTrue(event.isSet())
        runSuspendBlocking {
            event.wait()
        }
        event.clear()
        assertFalse(event.isSet())

        val longTagRe = PyRegex.compile("<img\\b(?:[^<>\\\"']|\\\"[^\\\"]*\\\"|'[^']*')*>", PyRegex.IGNORECASE)
        val longTag = "<img itemtype=\"http://schema.skype.com/AMSImage\" " + "x".repeat(10_000) + " itemid=\"1\">"
        val foundTags = longTagRe.finditer(longTag)
        assertEquals(listOf(longTag), foundTags.map { it.group(0) })
        assertTrue(longTagRe.finditer("<".repeat(10_000)).isEmpty())
    }

    @Test
    fun pyUseCallsExitOnNonLocalReturnAndExceptionPaths() {
        val exits = mutableListOf<Pair<Boolean, String?>>()
        var suppressNext = false
        val cm =
            object : PyContextManager<String> {
                override fun enter(): String = "res"

                override fun exit() {
                    exits += true to null
                }

                override fun exit(exception: Throwable?): Boolean {
                    exits += (exception == null) to exception?.message
                    return exception != null && suppressNext
                }
            }

        fun earlyReturnHelper(): String {
            cm.pyUse { value ->
                return "$value-nonlocal"
            }
        }

        assertEquals("res-normal", cm.pyUse { "$it-normal" })
        assertEquals(listOf<Pair<Boolean, String?>>(true to null), exits.toList())

        exits.clear()
        assertEquals("res-nonlocal", earlyReturnHelper())
        assertEquals(listOf<Pair<Boolean, String?>>(true to null), exits.toList())

        exits.clear()
        val asyncResult =
            runSuspendBlocking {
                pyAwait(
                    pyAsync {
                        cm.pyUse { value ->
                            return@pyAsync "$value-async"
                        }
                    },
                )
            }
        assertEquals("res-async", asyncResult)
        assertEquals(listOf<Pair<Boolean, String?>>(true to null), exits.toList())

        exits.clear()
        assertFailsWith<IllegalStateException> {
            cm.pyUse { throw IllegalStateException("unhandled") }
        }
        assertEquals(listOf<Pair<Boolean, String?>>(false to "unhandled"), exits.toList())

        exits.clear()
        suppressNext = true
        val suppressed: String? =
            cm.pyUse<String, String?> {
                throw IllegalStateException("suppressed")
            }
        assertNull(suppressed)
        assertEquals(listOf<Pair<Boolean, String?>>(false to "suppressed"), exits.toList())
    }
}
