@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.kmpy.lang

import io.github.kotlinmania.numbigint.BigInt
import io.github.kotlinmania.numbigint.Sign
import io.github.kotlinmania.numbigint.bigint.bitAnd
import io.github.kotlinmania.numbigint.bigint.bitOr
import io.github.kotlinmania.numbigint.bigint.bitXor
import io.github.kotlinmania.numbigint.bigint.from
import io.github.kotlinmania.numbigint.bigint.fromStrRadix
import io.github.kotlinmania.numbigint.bigint.minus
import io.github.kotlinmania.numbigint.bigint.plus
import io.github.kotlinmania.numbigint.bigint.times
import io.github.kotlinmania.numbigint.shl
import io.github.kotlinmania.numbigint.shr
import io.github.kotlinmania.numbigint.toIntOrNull
import io.github.kotlinmania.numbigint.toLongOrNull

/**
 * Arbitrary-precision signed integer providing Python `int` semantics backed by
 * `num-bigint-kotlin`.
 */
public class PyBigInt internal constructor(
    internal val value: BigInt,
) : Comparable<PyBigInt> {
    public fun isZero(): Boolean = value.isZero()

    public fun isNegative(): Boolean = value.isNegative()

    public fun isPositive(): Boolean = value.isPositive()

    public fun bitLength(): Int {
        val bits = value.bits()
        require(bits <= Int.MAX_VALUE.toULong()) { "BigInt bitLength overflows Int" }
        return bits.toInt()
    }

    public fun abs(): PyBigInt = PyBigInt(value.abs())

    public operator fun unaryPlus(): PyBigInt = this

    public operator fun unaryMinus(): PyBigInt = PyBigInt(-value)

    public fun inv(): PyBigInt = PyBigInt(!value)

    public operator fun plus(other: PyBigInt): PyBigInt = PyBigInt(value + other.value)

    public operator fun plus(other: Int): PyBigInt = PyBigInt(value + from(other))

    public operator fun plus(other: Long): PyBigInt = PyBigInt(value + from(other))

    public operator fun minus(other: PyBigInt): PyBigInt = PyBigInt(value - other.value)

    public operator fun minus(other: Int): PyBigInt = PyBigInt(value - from(other))

    public operator fun minus(other: Long): PyBigInt = PyBigInt(value - from(other))

    public operator fun times(other: PyBigInt): PyBigInt = PyBigInt(value * other.value)

    public operator fun times(other: Int): PyBigInt = PyBigInt(value * from(other))

    public operator fun times(other: Long): PyBigInt = PyBigInt(value * from(other))

    /** Python floor division (`//`). */
    public operator fun div(other: PyBigInt): PyBigInt = PyBigInt(value.divFloor(other.value))

    public operator fun div(other: Int): PyBigInt = PyBigInt(value.divFloor(from(other)))

    public operator fun div(other: Long): PyBigInt = PyBigInt(value.divFloor(from(other)))

    /** Python floor modulo (`%`). */
    public operator fun rem(other: PyBigInt): PyBigInt = PyBigInt(value.modFloor(other.value))

    public operator fun rem(other: Int): PyBigInt = PyBigInt(value.modFloor(from(other)))

    public operator fun rem(other: Long): PyBigInt = PyBigInt(value.modFloor(from(other)))

    public fun divMod(other: PyBigInt): Pair<PyBigInt, PyBigInt> {
        val (q, r) = value.divModFloor(other.value)
        return Pair(PyBigInt(q), PyBigInt(r))
    }

    public infix fun shl(bits: Int): PyBigInt {
        require(bits >= 0) { "negative shift count" }
        return PyBigInt(value shl bits)
    }

    public infix fun shr(bits: Int): PyBigInt {
        require(bits >= 0) { "negative shift count" }
        return PyBigInt(value shr bits)
    }

    public infix fun and(other: PyBigInt): PyBigInt = PyBigInt(value bitAnd other.value)

    public infix fun or(other: PyBigInt): PyBigInt = PyBigInt(value bitOr other.value)

    public infix fun xor(other: PyBigInt): PyBigInt = PyBigInt(value bitXor other.value)

    public fun pow(exponent: Int): PyBigInt {
        require(exponent >= 0) { "Negative exponent requires modular inverse" }
        return PyBigInt(value.pow(exponent.toUInt()))
    }

    public fun pow(exponent: PyBigInt): PyBigInt {
        val expInt =
            exponent.toIntOrNull()
                ?: throw IllegalArgumentException("Unbounded BigInt exponent too large: $exponent")
        return pow(expInt)
    }

    public fun modInverse(modulus: PyBigInt): PyBigInt {
        require(!modulus.isZero()) { "modulus must not be zero" }
        val inv =
            value.modinv(modulus.value)
                ?: throw IllegalArgumentException("base is not invertible for the given modulus")
        return PyBigInt(inv)
    }

    /** Python `pow(base, exp, mod)`. */
    public fun modPow(
        exponent: PyBigInt,
        modulus: PyBigInt,
    ): PyBigInt {
        require(!modulus.isZero()) { "pow() 3rd argument cannot be 0" }
        if (modulus == ONE || modulus == of(-1)) {
            return ZERO
        }
        return if (exponent.isNegative()) {
            val inv = modInverse(modulus)
            PyBigInt(inv.value.modpow((-exponent).value, modulus.value))
        } else {
            PyBigInt(value.modpow(exponent.value, modulus.value))
        }
    }

    public fun gcd(other: PyBigInt): PyBigInt = PyBigInt(value.gcd(other.value))

    public fun lcm(other: PyBigInt): PyBigInt = PyBigInt(value.lcm(other.value))

    public fun toIntOrNull(): Int? = value.toIntOrNull()

    public fun toLongOrNull(): Long? = value.toLongOrNull()

    public fun toInt(): Int =
        value.toIntOrNull() ?: throw IllegalArgumentException("PyBigInt out of Int range: $this")

    public fun toLong(): Long =
        value.toLongOrNull() ?: throw IllegalArgumentException("PyBigInt out of Long range: $this")

    public fun toBytes(
        byteLength: Int,
        bigEndian: Boolean = true,
        signed: Boolean = false,
    ): ByteArray {
        require(byteLength >= 0) { "length argument must be non-negative" }
        if (!signed && isNegative()) {
            throw IllegalArgumentException("can't convert negative int to unsigned")
        }
        val rawBe: ByteArray =
            if (!signed) {
                if (isZero()) {
                    ByteArray(0)
                } else {
                    val (_, ubytes) = value.toBytesBe()
                    ByteArray(ubytes.size) { idx -> ubytes[idx].toByte() }
                }
            } else {
                val ubytes = value.toSignedBytesBe()
                ByteArray(ubytes.size) { idx -> ubytes[idx].toByte() }
            }
        val strippedStart =
            if (!signed) {
                var i = 0
                while (i < rawBe.size && rawBe[i] == 0.toByte()) i++
                i
            } else {
                0
            }
        val minimalLen = rawBe.size - strippedStart
        if (minimalLen > byteLength) {
            if (!signed || !fitsSigned(rawBe, byteLength)) {
                throw IllegalArgumentException("int too big to convert")
            }
        }
        val fillByte: Byte = if (signed && isNegative()) (-1).toByte() else 0.toByte()
        val beOut = ByteArray(byteLength) { fillByte }
        val copyCount = minOf(minimalLen, byteLength)
        val srcStart = rawBe.size - copyCount
        val dstStart = byteLength - copyCount
        rawBe.copyInto(beOut, destinationOffset = dstStart, startIndex = srcStart, endIndex = rawBe.size)
        if (!bigEndian) {
            beOut.reverse()
        }
        return beOut
    }

    private fun fitsSigned(
        rawSignedBe: ByteArray,
        targetLen: Int,
    ): Boolean {
        if (targetLen == 0) {
            return isZero()
        }
        val signByte: Byte = if (isNegative()) (-1).toByte() else 0.toByte()
        val excess = rawSignedBe.size - targetLen
        if (excess <= 0) return true
        for (i in 0 until excess) {
            if (rawSignedBe[i] != signByte) return false
        }
        val signBitSet = (rawSignedBe[excess].toInt() and 0x80) != 0
        return signBitSet == isNegative()
    }

    public fun toSignedBytes(bigEndian: Boolean = true): ByteArray {
        val ubytes =
            if (bigEndian) {
                value.toSignedBytesBe()
            } else {
                value.toSignedBytesLe()
            }
        return ByteArray(ubytes.size) { idx -> ubytes[idx].toByte() }
    }

    public fun toHexString(): String = value.toLowerHexString()

    public fun toString(radix: Int): String {
        require(radix in 2..36) { "radix must be in 2..36" }
        return value.toStrRadix(radix.toUInt())
    }

    override fun toString(): String = value.toString()

    public fun compareToInt(other: Int): Int = value.compareTo(from(other))

    public fun compareToLong(other: Long): Int = value.compareTo(from(other))

    override fun compareTo(other: PyBigInt): Int = value.compareTo(other.value)

    override fun equals(other: Any?): Boolean =
        when (other) {
            is PyBigInt -> value == other.value
            else -> false
        }

    override fun hashCode(): Int = value.hashCode()

    public companion object {
        public val ZERO: PyBigInt = PyBigInt(BigInt.ZERO)
        public val ONE: PyBigInt = PyBigInt(BigInt.one())

        public fun of(value: Int): PyBigInt = PyBigInt(from(value))

        public fun of(value: Long): PyBigInt = PyBigInt(from(value))

        public fun of(
            text: String,
            radix: Int = 10,
        ): PyBigInt {
            require(radix in 2..36) { "radix must be in 2..36" }
            val trimmed = text.trim()
            val cleaned =
                if (radix == 16 && (trimmed.startsWith("0x", ignoreCase = true) || trimmed.startsWith("-0x", ignoreCase = true))) {
                    if (trimmed.startsWith("-")) "-" + trimmed.substring(3) else trimmed.substring(2)
                } else {
                    trimmed
                }
            val parsed = fromStrRadix(cleaned, radix.toUInt())
            val result =
                parsed.value
                    ?: throw IllegalArgumentException("invalid literal for int() with base $radix: '$text'")
            return PyBigInt(result)
        }

        public fun fromDecimal(text: String): PyBigInt = of(text, 10)

        public fun fromHex(text: String): PyBigInt = of(text, 16)

        public fun fromBytes(
            data: ByteArray,
            bigEndian: Boolean = true,
            signed: Boolean = false,
        ): PyBigInt {
            if (data.isEmpty()) return ZERO
            val ubytes = List(data.size) { idx -> data[idx].toUByte() }
            val big =
                if (signed) {
                    if (bigEndian) {
                        BigInt.fromSignedBytesBe(ubytes)
                    } else {
                        BigInt.fromSignedBytesLe(ubytes)
                    }
                } else {
                    if (bigEndian) {
                        BigInt.fromBytesBe(Sign.Plus, ubytes)
                    } else {
                        BigInt.fromBytesLe(Sign.Plus, ubytes)
                    }
                }
            return PyBigInt(big)
        }
    }
}

public fun pyIntFromBytesBig(
    data: ByteArray,
    bigEndian: Boolean = true,
    signed: Boolean = false,
): PyBigInt = PyBigInt.fromBytes(data, bigEndian = bigEndian, signed = signed)

public fun pyIntToBytesBig(
    value: PyBigInt,
    byteLength: Int,
    bigEndian: Boolean = true,
    signed: Boolean = false,
): ByteArray = value.toBytes(byteLength, bigEndian = bigEndian, signed = signed)

public fun pyBitLength(value: PyBigInt): Int = value.bitLength()

public fun pyBitLength(value: Long): Int = pyIntBitLength(value)

public fun pyBitLength(value: Int): Int = pyIntBitLength(value.toLong())

public fun pyDivMod(
    a: PyBigInt,
    b: PyBigInt,
): Pair<PyBigInt, PyBigInt> = a.divMod(b)

public fun pyDivMod(
    a: Long,
    b: Long,
): Pair<Long, Long> {
    require(b != 0L) { "integer division or modulo by zero" }
    val q = a.floorDiv(b)
    val r = a.mod(b)
    return Pair(q, r)
}

public fun pyPow(
    base: PyBigInt,
    exponent: PyBigInt,
): PyBigInt = base.pow(exponent)

public fun pyPow(
    base: PyBigInt,
    exponent: PyBigInt,
    modulus: PyBigInt,
): PyBigInt = base.modPow(exponent, modulus)

public fun pyPow(
    base: Long,
    exponent: Long,
): PyBigInt = PyBigInt.of(base).pow(PyBigInt.of(exponent))

public fun pyPow(
    base: Long,
    exponent: Long,
    modulus: Long,
): Long {
    require(modulus != 0L) { "pow() 3rd argument cannot be 0" }
    return PyBigInt.of(base).modPow(PyBigInt.of(exponent), PyBigInt.of(modulus)).toLong()
}

public object PyMath {
    public fun gcd(
        a: PyBigInt,
        b: PyBigInt,
    ): PyBigInt = a.gcd(b)

    public fun gcd(
        a: Long,
        b: Long,
    ): Long = PyBigInt.of(a).gcd(PyBigInt.of(b)).toLong()

    public fun lcm(
        a: PyBigInt,
        b: PyBigInt,
    ): PyBigInt = a.lcm(b)

    public fun lcm(
        a: Long,
        b: Long,
    ): Long = PyBigInt.of(a).lcm(PyBigInt.of(b)).toLong()
}

public operator fun Int.plus(other: PyBigInt): PyBigInt = PyBigInt.of(this) + other

public operator fun Int.minus(other: PyBigInt): PyBigInt = PyBigInt.of(this) - other

public operator fun Int.times(other: PyBigInt): PyBigInt = PyBigInt.of(this) * other

public operator fun Long.plus(other: PyBigInt): PyBigInt = PyBigInt.of(this) + other

public operator fun Long.minus(other: PyBigInt): PyBigInt = PyBigInt.of(this) - other

public operator fun Long.times(other: PyBigInt): PyBigInt = PyBigInt.of(this) * other
