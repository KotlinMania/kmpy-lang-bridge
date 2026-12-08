package io.github.kotlinmania.kmpy.lang

import kotlin.random.Random

public object PyRandom {
    public fun random(): Double = Random.Default.nextDouble()

    public fun uniform(
        a: Double,
        b: Double,
    ): Double = a + (b - a) * Random.Default.nextDouble()

    public fun randint(
        a: Int,
        b: Int,
    ): Int {
        require(a <= b) { "empty range in randint($a, $b)" }
        return if (b == Int.MAX_VALUE) {
            Random.Default.nextLong(a.toLong(), b.toLong() + 1L).toInt()
        } else {
            Random.Default.nextInt(a, b + 1)
        }
    }

    public fun randintBig(
        a: PyBigInt,
        b: PyBigInt,
    ): PyBigInt {
        require(a <= b) { "empty range in randint($a, $b)" }
        val span = (b - a) + PyBigInt.ONE
        val bits = span.bitLength()
        if (bits == 0) return a
        val byteLen = (bits + 7) / 8
        val topBitMask = 0xFF ushr ((8 - (bits % 8)) % 8)
        while (true) {
            val raw = Random.Default.nextBytes(byteLen)
            raw[0] = (raw[0].toInt() and topBitMask).toByte()
            val candidate = PyBigInt.fromBytes(raw, bigEndian = true, signed = false)
            if (candidate < span) {
                return a + candidate
            }
        }
    }
}
