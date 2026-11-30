package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PyStructTest {
    @Test
    fun readsBothEndianOrdersAndKeepsAllUnsignedBits() {
        val bytes = byteArrayOf(1, 2, 0, 0, 0, 3, -1, -1, -1, -1, -1, -1, -1, -1)
        assertEquals(listOf(258uL, 3uL, ULong.MAX_VALUE), PyStruct.unpack(">HIQ", bytes))
        assertEquals(listOf(513uL, 50331648uL, ULong.MAX_VALUE), PyStruct.unpack("<HIQ", bytes))
        assertEquals(listOf(258uL, 3uL, ULong.MAX_VALUE), PyStruct.unpack("!HIQ", bytes))
    }

    @Test
    fun standardSizesMatchAllOriginalElfFormats() {
        assertEquals(16, PyStruct.calcsize("16B"))
        for (order in listOf('<', '>')) {
            assertEquals(30, PyStruct.calcsize("${order}HHIIIIIHHH"))
            assertEquals(42, PyStruct.calcsize("${order}HHIQQQIHHH"))
            assertEquals(32, PyStruct.calcsize("${order}IIIIIIII"))
            assertEquals(56, PyStruct.calcsize("${order}IIQQQQQQ"))
        }
    }

    @Test
    fun skipsPaddingAndAcceptsEmptyRecordsAndZeroRepeats() {
        assertEquals(listOf(2uL, 65535uL), PyStruct.unpack(">x B0I H", byteArrayOf(48, 2, -1, -1)))
        assertEquals(emptyList(), PyStruct.unpack("", byteArrayOf()))
        assertEquals(List(16) { 255uL }, PyStruct.unpack("16B", ByteArray(16) { -1 }))
    }

    @Test
    fun rejectsWrongBufferSizesAndUnmappedLayouts() {
        assertEquals(
            "unpack requires a buffer of 2 bytes",
            assertFailsWith<PyStructError> { PyStruct.unpack(">H", byteArrayOf(1)) }.message,
        )
        assertFailsWith<PyStructError> { PyStruct.unpack(">H", byteArrayOf(1, 2, 3)) }
        for (format in listOf("2", "<2 H", "f", "@Q", "I", "<2147483648B", "<2147483647Q")) {
            assertFailsWith<PyStructError> { PyStruct.calcsize(format) }
        }
    }
}
