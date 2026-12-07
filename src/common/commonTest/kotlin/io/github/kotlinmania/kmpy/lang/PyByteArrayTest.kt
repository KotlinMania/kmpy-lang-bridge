package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PyByteArrayTest {
    @Test
    fun constructExtendSliceAndDeletePrefix() {
        val buf = PyByteArray()
        assertEquals(0, buf.size)
        assertTrue(buf.isEmpty())

        buf.extend("hello\r\nworld\r\n".encodeToByteArray())
        assertEquals(14, buf.size)
        assertEquals('h'.code, buf[0])
        assertEquals('\n'.code, buf[-1])

        val idx = buf.find("\r\n".encodeToByteArray())
        assertEquals(5, idx)

        val head = buf.slice(end = idx)
        assertContentEquals("hello".encodeToByteArray(), head.toByteArray())

        buf.delSlice(end = idx + 2)
        assertContentEquals("world\r\n".encodeToByteArray(), buf.toByteArray())
        assertTrue(buf.endsWith("\r\n".encodeToByteArray()))
        assertFalse(buf.endsWith("nope".encodeToByteArray()))
    }

    @Test
    fun compactAfterManyPrefixDeletionsAndSplitDelItem() {
        val buf = PyByteArray()
        repeat(100) {
            buf.extend("ab".encodeToByteArray())
            buf.delSlice(end = 1)
        }
        assertEquals(100, buf.size)

        val lines = PyByteArray("a\r\nb\r\n\r\n".encodeToByteArray()).split("\n".encodeToByteArray())
        assertEquals(4, lines.size)
        assertTrue(lines[0].endsWith("\r".encodeToByteArray()))
        lines[0].delItem(-1)
        assertContentEquals("a".encodeToByteArray(), lines[0].toByteArray())
        assertEquals(PyByteArray("b".encodeToByteArray()), PyByteArray("b".encodeToByteArray()))
    }

    @Test
    fun pyBytesByteArrayPyFindPyEndsWithAndPyBytesRegexSearchPos() {
        val raw = "GET /index.html HTTP/1.1".encodeToByteArray()
        assertEquals(4, raw.pyFind("/index".encodeToByteArray()))
        assertEquals(16, raw.pyFind("HTTP".encodeToByteArray(), start = 5))
        assertEquals(-1, raw.pyFind("GET".encodeToByteArray(), start = 1))
        assertTrue(raw.pyEndsWith("1.1".encodeToByteArray()))
        assertFalse(raw.pyEndsWith("1.0".encodeToByteArray()))

        val ba = PyByteArray(raw)
        assertContentEquals(raw, pyBytes(ba))
        assertContentEquals(raw, pyBytes(raw))
        assertFailsWith<IllegalArgumentException> { pyBytes("abc") }

        val regex = PyBytesRegex("\n\r?\n".encodeToByteArray())
        val haystack = PyByteArray("Host: x\r\n\r\nBody".encodeToByteArray())
        assertNull(regex.search(haystack, pos = 10))
        val matched = regex.search(haystack, pos = 7)
        assertNotNull(matched)
        assertEquals(11, matched.end())
        assertEquals(listOf(8, 11), matched.span())

        val namedRe = PyBytesRegex("(?P<method>[A-Z]+)(?: (?P<reason>[A-Za-z]+))?".encodeToByteArray())
        val full = namedRe.fullmatch("GET".encodeToByteArray())
        assertNotNull(full)
        assertNull(namedRe.fullmatch("GET /".encodeToByteArray()))
        val gd = full.groupdict()
        assertContentEquals("GET".encodeToByteArray(), gd["method"])
        assertNull(gd["reason"])

        assertContentEquals("content-length".encodeToByteArray(), pyBytesLower("Content-Length".encodeToByteArray()))
        assertContentEquals("CONTENT-LENGTH".encodeToByteArray(), pyBytesUpper("Content-Length".encodeToByteArray()))
        assertContentEquals("Content-Length".encodeToByteArray(), pyBytesTitle("content-length".encodeToByteArray()))
        assertContentEquals("abc".encodeToByteArray(), pyBytesStrip(" \t\r\nabc \n".encodeToByteArray()))
        assertContentEquals("b".encodeToByteArray(), pyBytesStrip("xybzy".encodeToByteArray(), "xyz".encodeToByteArray()))
        assertTrue(pyBytesCompare("1.0".encodeToByteArray(), "1.1".encodeToByteArray()) < 0)
        assertTrue(pyBytesCompare(byteArrayOf(0xFF.toByte()), byteArrayOf(0x01)) > 0)

        assertContentEquals(
            "Host: example.com\r\n".encodeToByteArray(),
            pyBytesFormat("%s: %s\r\n".encodeToByteArray(), listOf("Host".encodeToByteArray(), "example.com".encodeToByteArray())),
        )
        assertContentEquals("ff\r\n".encodeToByteArray(), pyBytesFormat("%x\r\n".encodeToByteArray(), 255))

        val bset = PyBytesSet(listOf("b".encodeToByteArray(), "a".encodeToByteArray(), "b".encodeToByteArray()))
        assertEquals(2, bset.size)
        assertTrue("a".encodeToByteArray() in bset)
        assertTrue(bset.remove("a".encodeToByteArray()))
        assertEquals(listOf("b".encodeToByteArray()).map { it.decodeToString() }, pyBytesSorted(bset).map { it.decodeToString() })
        assertContentEquals("b".encodeToByteArray(), bset.pop())
        assertTrue(bset.isEmpty())
    }
}
