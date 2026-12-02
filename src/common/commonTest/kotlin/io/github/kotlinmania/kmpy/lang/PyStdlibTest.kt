package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PyStdlibTest {
    @Test
    fun jsonDumpsAndLoadsRoundTripWithSortedCompactKeys() {
        val dumped =
            PyJson.dumps(
                mapOf("b" to 2, "a" to listOf("x", true, null)),
                sortKeys = true,
                compact = true,
            )
        assertEquals("""{"a":["x",true,null],"b":2}""", dumped)
        val parsed = PyJson.loads(dumped) as Map<*, *>
        assertEquals(2L, parsed["b"])
        assertEquals(listOf("x", true, null), parsed["a"])

        assertFailsWith<PyJsonDecodeError> {
            PyJson.loads("{not json")
        }
    }

    @Test
    fun base64UrlHexAndIntByteHelpersMatchRfcVectors() {
        val encoded = PyBase64.urlsafeB64Encode("hello?".encodeToByteArray())
        assertContentEquals("aGVsbG8_".encodeToByteArray(), encoded)
        assertContentEquals("hello?".encodeToByteArray(), PyBase64.urlsafeB64Decode(encoded))

        assertFailsWith<PyBinasciiError> {
            PyBase64.urlsafeB64Decode("abc".encodeToByteArray())
        }
        assertFailsWith<PyBinasciiError> {
            PyBase64.urlsafeB64Decode("bad*".encodeToByteArray())
        }

        val hexBytes = PyBinascii.a2bHex("deadbeef")
        assertContentEquals(byteArrayOf(0xde.toByte(), 0xad.toByte(), 0xbe.toByte(), 0xef.toByte()), hexBytes)
        assertContentEquals("deadbeef".encodeToByteArray(), PyBinascii.b2aHex(hexBytes))

        val joined = pyBytesJoin(".".encodeToByteArray(), listOf("a".encodeToByteArray(), "b".encodeToByteArray()))
        assertContentEquals("a.b".encodeToByteArray(), joined)
        assertContentEquals("===".encodeToByteArray(), pyBytesRepeat("=".encodeToByteArray(), 3))
        assertContentEquals("a_c".encodeToByteArray(), pyBytesReplace("abc".encodeToByteArray(), "b".encodeToByteArray(), "_".encodeToByteArray()))

        assertContentEquals(byteArrayOf(0x01, 0x00), pyIntToBytes(256L, 2))
        assertEquals(256L, pyIntFromBytes(byteArrayOf(0x01, 0x00)))
        assertEquals(9, pyIntBitLength(256L))
    }

    @Test
    fun hmacSha256AndConstantTimeCompareMatchStandardVector() {
        // RFC 4231 Test Case 2: key = "Jefe", data = "what do ya want for nothing?"
        val key = "Jefe".encodeToByteArray()
        val msg = "what do ya want for nothing?".encodeToByteArray()
        val mac = PyHmac.digest(key, msg, PyDigestAlgorithm.SHA256)
        assertContentEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843".encodeToByteArray(),
            PyBinascii.b2aHex(mac),
        )
        assertTrue(PyHmac.compareDigest(mac, mac.copyOf()))
        assertFalse(PyHmac.compareDigest(mac, ByteArray(mac.size)))
        assertEquals(32, PyHashlib.sha256(msg).size)
        assertEquals(48, PyHashlib.sha384(msg).size)
        assertEquals(64, PyHashlib.sha512(msg).size)
    }

    @Test
    fun timeAndCalendarAndWarningsWork() {
        assertTrue(PyTime.time() > 1_700_000_000.0)
        assertTrue(PyTime.monotonic() >= 0.0)
        assertEquals(1_700_000_000L, PyCalendar.timegm(2023, 11, 14, 22, 13, 20))
        val d = PyDeprecationWarning("old")
        val u = PyUserWarning("warn")
        assertEquals("old", d.message)
        assertEquals("warn", u.message)

        PyWarnings.catchWarnings(record = true) { records ->
            PyWarnings.warn("legacy", ::PyDeprecationWarning, stacklevel = 2)
            assertEquals(1, records.size)
            assertTrue(records[0].warning is PyDeprecationWarning)
            assertEquals("legacy", records[0].message)
        }
    }

    @Test
    fun hashConstructorsJsonSeparatorsBytesRegexAndDynamicAttrsWork() {
        val hashObj = PyHashlib.SHA256("abc".encodeToByteArray())
        assertEquals(32, hashObj.digestSize)
        assertEquals("sha256", hashObj.name)
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hashObj.hexdigest(),
        )
        assertContentEquals(hashObj.digest(), pyDigest(hashObj))
        assertEquals(32, pyHashDigestSize(PyHashlib.SHA256))
        assertEquals("sha256", pyHashName(PyHashlib.SHA256))

        val macObj = PyHmac.new("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray(), PyHashlib.SHA256)
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            macObj.hexdigest(),
        )
        assertEquals("utf-8", PyJson.detectEncoding("""{"a":1}""".encodeToByteArray()))
        assertEquals("utf-8-sig", PyJson.detectEncoding(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), '{'.code.toByte())))
        assertEquals("""{"a": 1}""", PyJson.dumps(mapOf("a" to 1), separators = "," to ": "))
        val parsed = PyJson.loads("""{"a": 123}""".encodeToByteArray(), parseInt = { _ -> 0 }) as Map<*, *>
        assertEquals(0, parsed["a"])

        assertEquals("abc", pyBytesDecode("abc".encodeToByteArray(), "ascii"))
        val splitParts = pyBytesSplit("a.b.c".encodeToByteArray(), ".".encodeToByteArray(), maxsplit = 1)
        assertEquals(2, splitParts.size)
        assertContentEquals("b.c".encodeToByteArray(), splitParts[1])
        val rsplitParts = pyBytesRSplit("a.b.c".encodeToByteArray(), ".".encodeToByteArray(), maxsplit = 1)
        assertEquals(2, rsplitParts.size)
        assertContentEquals("a.b".encodeToByteArray(), rsplitParts[0])

        val bytesMap = PyBytesMap<Int>()
        bytesMap["k".encodeToByteArray()] = 7
        assertTrue(bytesMap.containsKey("k".encodeToByteArray()))
        assertEquals(7, bytesMap["k".encodeToByteArray()])

        val pem = "-----BEGIN PUBLIC KEY-----\nabc\n-----END PUBLIC KEY-----".encodeToByteArray()
        val pemRegex = PyBytesRegex("(?=(----[- ](BEGIN|END) (PUBLIC KEY)[- ]----))".encodeToByteArray())
        val matches = pemRegex.findIter(pem)
        assertEquals(2, matches.size)
        assertContentEquals("BEGIN".encodeToByteArray(), matches[0].group(2))
        assertContentEquals("END".encodeToByteArray(), matches[1].group(2))

        val dyn =
            object : PyDynamicAttrs {
                override fun pyGetAttrOrNull(name: String): Any? = if (name == "hash_alg") PyHashlib.SHA256 else null
            }
        assertEquals(PyHashlib.SHA256, pyGetAttr(dyn, "hash_alg", null))
        assertEquals("fallback", pyGetAttr(dyn, "missing", "fallback"))

        val delta = PyTimedelta(days = 1.0, seconds = 5.0)
        assertEquals(86405.0, delta.totalSeconds())
        assertEquals(-86405.0, (-delta).totalSeconds())
        val dt = PyDatetime(2024, 1, 1, 0, 0, 0, tzinfo = PyTimezone.UTC)
        assertEquals(dt.utctimetuple(), PyCalendar.timegm(dt.utctimetuple()))
        assertEquals(dt.timestamp() + 86405.0, (dt + delta).timestamp())
        assertEquals(dt.timestamp() - 86405.0, (dt - delta).timestamp())
        assertTrue(PyDatetime.now(tz = PyTimezone.UTC).timestamp() > 0.0)
        assertEquals(5.0, pyToDouble(5))
        assertEquals(86405.0, pyToDouble(delta))

        assertFalse(pyTruth(null))
        assertFalse(pyTruth(false))
        assertTrue(pyTruth(true))
        assertFalse(pyTruth(0))
        assertTrue(pyTruth(1))
        assertFalse(pyTruth(0L))
        assertTrue(pyTruth(2L))
        assertFalse(pyTruth(0.0))
        assertTrue(pyTruth(0.5))
        assertFalse(pyTruth(""))
        assertTrue(pyTruth("x"))
        assertFalse(pyTruth(byteArrayOf()))
        assertTrue(pyTruth(byteArrayOf(1)))
        assertFalse(pyTruth(emptyList<Any?>()))
        assertTrue(pyTruth(listOf(1)))
        assertFalse(pyTruth(emptyMap<String, Any?>()))
        assertTrue(pyTruth(mapOf("a" to 1)))
        assertTrue(pyTruth(Any()))
    }
}
