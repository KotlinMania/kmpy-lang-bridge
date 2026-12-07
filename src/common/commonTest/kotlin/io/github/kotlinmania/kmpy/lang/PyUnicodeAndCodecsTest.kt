package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PyUnicodeAndCodecsTest {
    @Test
    fun testPunycodeRoundTripAndErrors() {
        val vectors =
            listOf(
                "" to "",
                "abc" to "abc-",
                "a-b" to "a-b-",
                "bücher" to "bcher-kva",
                "☃" to "n3h",
                "日本語" to "wgv71a119e",
                "München" to "Mnchen-3ya",
                "مثال" to "mgbh0fb",
            )
        for ((unicode, expected) in vectors) {
            val encoded = pyStrEncode(unicode, "punycode")
            assertEquals(expected, encoded.decodeToString(), "encode failed for $unicode")
            val decoded = pyBytesDecode(encoded, "punycode")
            assertEquals(unicode, decoded, "decode failed for $expected")
        }

        assertFailsWith<PyUnicodeDecodeError> {
            pyBytesDecode("bad!digit".encodeToByteArray(), "punycode")
        }
        assertFailsWith<PyUnicodeDecodeError> {
            pyBytesDecode("zzzzzzzz".encodeToByteArray(), "punycode")
        }
    }

    @Test
    fun testStrEncodeDecodeAndCodecRegistry() {
        assertContentEquals(byteArrayOf(0x61, 0x62), pyStrEncode("ab", "ascii"))
        assertFailsWith<PyUnicodeEncodeError> { pyStrEncode("é", "ascii") }
        assertContentEquals(byteArrayOf(0xE9.toByte()), pyStrEncode("é", "latin-1"))
        assertFailsWith<PyUnicodeEncodeError> { pyStrEncode("☃", "latin-1") }
        assertFailsWith<PyUnicodeDecodeError> { pyBytesDecode(byteArrayOf(0x80.toByte()), "ascii") }

        PyCodecs.register { name ->
            if (name == "reverse_test") {
                PyCodecInfo(
                    name = "reverse_test",
                    encode = { text, _ -> Pair(text.reversed().encodeToByteArray(), text.length) },
                    decode = { data, _ -> Pair(data.decodeToString().reversed(), data.size) },
                )
            } else {
                null
            }
        }
        assertNull(PyCodecs.lookup("nonexistent_codec_xyz"))
        val enc = pyStrEncode("hello", "reverse-test")
        assertEquals("olleh", enc.decodeToString())
        assertEquals("hello", pyBytesDecode(enc, "reverse-test"))

        val incEnc = PyBufferedIncrementalEncoder()
        assertEquals("hi", incEnc.encode("hi", final = true).decodeToString())
        incEnc.setstate(incEnc.getstate())
        incEnc.reset()
        assertEquals("", incEnc.buffer)

        val incDec = PyBufferedIncrementalDecoder()
        assertEquals("ok", incDec.decode("ok".encodeToByteArray(), final = true))
        incDec.setstate(incDec.getstate())
        incDec.reset()
        assertEquals(0, incDec.buffer.size)
    }

    @Test
    fun testBisectItertoolsAndSys() {
        val listInt = listOf(10, 20, 20, 30)
        assertEquals(1, PyBisect.bisectLeft(listInt, 20))
        assertEquals(3, PyBisect.bisectRight(listInt, 20))
        assertEquals(0, PyBisect.bisectLeft(emptyList<Int>(), 5))
        assertEquals(2, PyBisect.bisectRight(listOf(10L, 20L, 30L), 20L))
        assertEquals(1, PyBisect.bisectLeft(intArrayOf(10, 20, 30), 20))
        assertEquals(2, PyBisect.bisectRight(intArrayOf(10, 20, 30), 20, lo = 1, hi = 2))

        assertEquals(listOf("a", "b", "c"), PyItertools.chain(listOf("a"), listOf("b", "c")))
        assertTrue(PySys.stdin.isatty())
        val piped = PyTextStream(tty = false, lines = listOf("example.com"))
        assertFalse(piped.isatty())
        assertEquals(listOf("example.com"), piped.toList())
        val exit = assertFailsWith<PySystemExit> { PySys.exit(2) }
        assertEquals(2, exit.code)
    }

    @Test
    fun testUnicodeDataPropertiesAndNormalization() {
        assertEquals(9, PyUnicodeData.combining("\u094D"))
        assertEquals(230, PyUnicodeData.combining("\u0301"))
        assertEquals(0, PyUnicodeData.combining("a"))

        assertEquals("Lu", PyUnicodeData.category("A"))
        assertEquals("Ll", PyUnicodeData.category("z"))
        assertEquals("Mn", PyUnicodeData.category("\u0301"))
        assertEquals("Cn", PyUnicodeData.category("\u0378"))

        assertEquals("L", PyUnicodeData.bidirectional("A"))
        assertEquals("R", PyUnicodeData.bidirectional("\u05D0"))
        assertEquals("AL", PyUnicodeData.bidirectional("\u0627"))
        assertEquals("AN", PyUnicodeData.bidirectional("\u0660"))
        assertEquals("NSM", PyUnicodeData.bidirectional("\u0301"))
        assertEquals("", PyUnicodeData.bidirectional("\u0378"))

        assertTrue(PyUnicodeData.name("A").isNotEmpty())
        assertEquals("fallback", PyUnicodeData.name("\u0378", default = "fallback"))
        assertFailsWith<IllegalArgumentException> { PyUnicodeData.name("\u0378") }

        assertEquals("\u00E9", PyUnicodeData.normalize("NFC", "e\u0301"))
        assertEquals("e\u0301", PyUnicodeData.normalize("NFD", "\u00E9"))
        assertEquals("\uAC01", PyUnicodeData.normalize("NFC", "\u1100\u1161\u11A8"))
        assertEquals("\u1100\u1161\u11A8", PyUnicodeData.normalize("NFD", "\uAC01"))
        assertEquals("\u1ECD\u0308", PyUnicodeData.normalize("NFC", "o\u0308\u0323"))
        assertEquals("\u1ECD\u0308", PyUnicodeData.normalize("NFC", "o\u0323\u0308"))
        assertEquals("\u00C5", PyUnicodeData.normalize("NFC", "\u212B"))
        // Supplementary codepoint: U+1D15E MUSICAL SYMBOL HALF NOTE -> U+1D157 U+1D165
        assertEquals("\uD834\uDD57\uD834\uDD65", PyUnicodeData.normalize("NFD", "\uD834\uDD5E"))
    }

    @Test
    fun testRegexSplitAndArgparseError() {
        val dots = PyRegex.compile("[\u002e\u3002\uff0e\uff61]")
        assertEquals(listOf("example", "com"), dots.split("example.com"))
        assertEquals(listOf("example", "com", ""), dots.split("example\u3002com."))
        assertEquals(listOf(""), dots.split(""))
        assertEquals(listOf("a", "b.c"), dots.split("a.b.c", maxsplit = 1))
        assertEquals(listOf("a", ",", "b"), PyRegex.split("(,)", "a,b"))
        assertEquals(listOf("a", "b"), PyRegex.split(dots, "a\uff0eb"))

        val parser = PyArgumentParser(prog = "idna")
        val err = assertFailsWith<PyArgparseExit> { parser.error("missing domain") }
        assertEquals(2, err.code)
        assertTrue(err.message?.contains("error:") == true)
    }

    @Test
    fun testUnicodeStrAndBytesHelpers() {
        assertEquals("A", pyChr(0x41))
        assertEquals("\uD804\uDD80", pyChr(0x11180))
        assertFailsWith<IllegalArgumentException> { pyChr(-1) }
        assertFailsWith<IllegalArgumentException> { pyChr(0x110000) }

        assertEquals(0x41, pyOrd("A"))
        assertEquals(0x41, pyOrd('A'))
        assertEquals(0x11180, pyOrd("\uD804\uDD80"))
        assertFailsWith<IllegalArgumentException> { pyOrd("") }
        assertFailsWith<IllegalArgumentException> { pyOrd("ab") }

        val astral = "a\uD804\uDD80b"
        assertEquals(3, pyStrLen(astral))
        assertEquals(listOf("a", "\uD804\uDD80", "b"), pyStrCodePoints(astral))
        assertEquals("\uD804\uDD80", pyStrAt(astral, 1))
        assertEquals("b", pyStrAt(astral, -1))
        assertFailsWith<IndexOutOfBoundsException> { pyStrAt(astral, 3) }

        assertEquals("", pyStrSlice("a", start = 2, end = 4))
        assertEquals("ab", pyStrSlice("ab", start = null, end = 4))
        assertEquals("\uD804\uDD80", pyStrSlice(astral, start = 1, end = 2))
        assertEquals("a\uD804\uDD80", pyStrSlice(astral, start = null, end = -1))

        assertEquals("abc", pyStrFromBytes(byteArrayOf(0x61, 0x62, 0x63), "ascii"))
        assertEquals("abc", pyStrFromBytes(PyByteArray(byteArrayOf(0x61, 0x62, 0x63)), "ascii"))
        assertFailsWith<PyUnicodeDecodeError> { pyStrFromBytes(byteArrayOf(0xFF.toByte()), "ascii") }
        assertFailsWith<IllegalArgumentException> { pyStrFromBytes("already str", "ascii") }

        assertTrue(pyBytesIsAscii(byteArrayOf(0x00, 0x7F)))
        assertFalse(pyBytesIsAscii(byteArrayOf(0x80.toByte())))
        assertTrue(PyByteArray(byteArrayOf(0x61)).isascii())

        assertEquals(3, pyLen(astral))
        assertEquals(2, pyLen(byteArrayOf(1, 2)))
        assertEquals(1, pyLen(PyByteArray(byteArrayOf(7))))
        assertEquals(2, pyLen(listOf("x", "y")))
        assertEquals(1, pyLen(mapOf("k" to 1)))
        assertFailsWith<IllegalArgumentException> { pyLen(42) }
    }

    @Test
    fun testRegexCharClassBracketsAnchorsAndIncrementalEncoderCodePoints() {
        val std3 = PyRegex.compile("[\u0000-,/:-@A-Z\\[-`{-\u007F]")
        // Note: Python literal uses unescaped '[' inside character class
        val std3Unescaped = PyRegex.compile("[\u0000-,/:-@A-Z[-`{-\u007F]")
        for (pattern in listOf(std3, std3Unescaped)) {
            assertNotNull(pattern.search("["))
            assertNotNull(pattern.search("\\"))
            assertNotNull(pattern.search("^"))
            assertNotNull(pattern.search("_"))
            assertNotNull(pattern.search("`"))
            assertNotNull(pattern.search("!"))
            assertNotNull(pattern.search("A"))
            assertNull(pattern.search("a0-."))
        }

        val ldh = PyRegex.compile("(?!..--)[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\Z")
        assertNotNull(ldh.match("example"))
        assertNull(ldh.match("example\n"))
        assertNull(ldh.match("ab--cd"))

        val astralMatch = assertNotNull(std3Unescaped.search("\uD804\uDD80!"))
        assertEquals(1, astralMatch.start(0))
        assertEquals(2, astralMatch.end(0))
        assertEquals(listOf(1, 2), astralMatch.span(0))

        val encoder =
            object : PyBufferedIncrementalEncoder("strict") {
                override fun bufferEncode(
                    data: String,
                    errors: String,
                    final: Boolean,
                ): Pair<ByteArray, Int> {
                    if (final || data.contains(".")) {
                        val cut = if (final) pyStrLen(data) else pyStrCodePoints(data).indexOf(".") + 1
                        val prefix = pyStrSlice(data, end = cut)
                        return Pair(prefix.encodeToByteArray(), cut)
                    }
                    return Pair(ByteArray(0), 0)
                }
            }
        val first = encoder.encode("\uD804\uDD80")
        assertEquals(0, first.size)
        val second = encoder.encode(".org")
        assertEquals("\uD804\uDD80.", second.decodeToString())
        assertEquals("org", encoder.buffer)
        val third = encoder.encode("", final = true)
        assertEquals("org", third.decodeToString())
    }
}
