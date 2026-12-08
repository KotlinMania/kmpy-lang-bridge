package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PyBigIntTest {
    @Test
    fun arithmeticAndFloorDivModMatchPython() {
        val a = PyBigInt.of(-7)
        val b = PyBigInt.of(3)
        assertEquals(PyBigInt.of(-3), a / b)
        assertEquals(PyBigInt.of(2), a % b)
        assertEquals(Pair(PyBigInt.of(-3), PyBigInt.of(2)), pyDivMod(a, b))

        val huge = PyBigInt.of("1234567890123456789012345678901234567890")
        assertEquals(huge + PyBigInt.ONE, PyBigInt.of("1234567890123456789012345678901234567891"))
        assertEquals(PyBigInt.ZERO, huge - huge)
        assertEquals(130, pyBitLength(huge))
    }

    @Test
    fun modPowInverseGcdLcm() {
        val e = PyBigInt.of(65537)
        val phi = PyBigInt.of("3120")
        val d = PyBigInt.of(17).modInverse(phi)
        assertEquals(PyBigInt.of(2753), d)
        assertEquals(PyBigInt.of(2753), pyPow(PyBigInt.of(17), PyBigInt.of(-1), phi))

        val base = PyBigInt.of(65)
        val mod = PyBigInt.of(3233)
        val cipher = base.modPow(PyBigInt.of(17), mod)
        assertEquals(PyBigInt.of(2790), cipher)
        assertEquals(base, cipher.modPow(d, mod))

        assertEquals(PyBigInt.of(6), PyMath.gcd(PyBigInt.of(54), PyBigInt.of(24)))
        assertEquals(PyBigInt.of(216), PyMath.lcm(PyBigInt.of(54), PyBigInt.of(24)))
        assertEquals(PyBigInt.of(1), PyMath.gcd(e, phi))
    }

    @Test
    fun bytesRoundTripBigAndLittleEndian() {
        val v = PyBigInt.of("0x010203040506070809", radix = 16)
        val be = pyIntToBytesBig(v, 9, bigEndian = true)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9), be)
        assertEquals(v, pyIntFromBytesBig(be, bigEndian = true))

        val le = pyIntToBytesBig(v, 9, bigEndian = false)
        assertContentEquals(byteArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1), le)
        assertEquals(v, pyIntFromBytesBig(le, bigEndian = false))

        val neg = PyBigInt.of(-257)
        assertFailsWith<IllegalArgumentException> { neg.toBytes(2, signed = false) }
        val signedBe = neg.toBytes(2, bigEndian = true, signed = true)
        assertEquals(neg, PyBigInt.fromBytes(signedBe, bigEndian = true, signed = true))
    }

    @Test
    fun equalityAndSha1Sha224() {
        assertTrue(pyEquals(PyBigInt.of(42), 42))
        assertTrue(pyEquals(42L, PyBigInt.of(42)))
        assertFalse(pyEquals(PyBigInt.of(42), 43))

        val h1 = PyHashlib.SHA1("abc".encodeToByteArray()).hexdigest()
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", h1)

        val h224 = PyHashlib.SHA224("abc".encodeToByteArray()).hexdigest()
        assertEquals("23097d223405d8228642a477bda255b32aadbce4bda0b3f7e36c9da7", h224)

        val rand = PyRandom.randintBig(PyBigInt.of(10), PyBigInt.of(20))
        assertTrue(rand >= PyBigInt.of(10) && rand <= PyBigInt.of(20))
    }
}
