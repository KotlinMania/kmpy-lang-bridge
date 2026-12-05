package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PyIpAddressAndRegexSubTest {
    @Test
    fun regexSubHandlesLiteralsBackrefsCountFlagsAndCallable() {
        assertEquals("a-b-c", PyRegex.sub("""\s+""", "-", "a   b\tc"))
        assertEquals("a-b  c", PyRegex.sub("""\s+""", "-", "a   b  c", count = 1))
        assertEquals("BAR=2 BAR=3", PyRegex.sub("foo", "BAR", "Foo=2 foo=3", flags = PyRegex.IGNORECASE))
        assertEquals("b:a", PyRegex.sub("""(\w+)-(\w+)""", """\2:\1""", "a-b"))
        assertEquals("[12]", PyRegex.sub("""(\d+)""", """[\g<1>]""", "12"))

        val pat = PyRegex.compile("""[A-Z]+""")
        assertEquals("hi world", pat.sub("hi", "HELLO world"))
        assertEquals(
            "<a>-<b>",
            pat.sub({ m -> "<${m.group(0)?.lowercase()}>" }, "A-B"),
        )
    }

    @Test
    fun ipAddressValidatesIpv4AndIpv6AndLoopback() {
        val v4Loop = PyIpAddress.ipAddress("127.0.0.1")
        assertEquals(4, v4Loop.version)
        assertEquals("127.0.0.1", v4Loop.compressed)
        assertTrue(v4Loop.isLoopback)
        assertTrue(PyIpAddress.ipAddress("127.255.255.254").isLoopback)
        assertFalse(PyIpAddress.ipAddress("10.0.0.1").isLoopback)
        assertFalse(PyIpAddress.ipAddress("8.8.8.8").isLoopback)

        val v6Loop = PyIpAddress.ipAddress("0:0:0:0:0:0:0:1")
        assertEquals(6, v6Loop.version)
        assertEquals("::1", v6Loop.compressed)
        assertTrue(v6Loop.isLoopback)
        assertTrue(PyIpAddress.ipAddress("::1").isLoopback)
        assertTrue(PyIpAddress.ipAddress("::ffff:127.0.0.1").isLoopback)
        assertFalse(PyIpAddress.ipAddress("2001:db8::1").isLoopback)
        assertFalse(PyIpAddress.ipAddress("::2").isLoopback)

        for (bad in listOf("localhost", "999.0.0.1", "127.01.0.1", "", "127.0.0.1/8", "::1%lo0", "1::2::3")) {
            assertFailsWith<IllegalArgumentException> {
                PyIpAddress.ipAddress(bad)
            }
        }
    }

    @Test
    fun stringPyIsSpaceMatchesPython() {
        assertTrue(" ".pyIsSpace())
        assertTrue(" \t\n\r".pyIsSpace())
        assertFalse("".pyIsSpace())
        assertFalse(" a ".pyIsSpace())
    }
}
