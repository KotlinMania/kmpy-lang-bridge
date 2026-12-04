package io.github.kotlinmania.kmpy.lang

import kotlin.random.Random

public object PyRandom {
    public fun random(): Double = Random.Default.nextDouble()

    public fun uniform(
        a: Double,
        b: Double,
    ): Double = a + (b - a) * Random.Default.nextDouble()
}
