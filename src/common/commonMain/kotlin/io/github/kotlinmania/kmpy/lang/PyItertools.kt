package io.github.kotlinmania.kmpy.lang

public class PyCountIterator(
    private var current: Int = 0,
    private val step: Int = 1,
) : Iterator<Int> {
    override fun hasNext(): Boolean = true

    override fun next(): Int {
        if (!hasNext()) {
            throw NoSuchElementException()
        }
        val value = current
        current += step
        return value
    }
}

public object PyItertools {
    public fun count(
        start: Int = 0,
        step: Int = 1,
    ): Iterator<Int> = PyCountIterator(current = start, step = step)

    public fun <T> chain(vararg iterables: Iterable<T>): List<T> {
        val out = ArrayList<T>()
        for (it in iterables) {
            for (item in it) {
                out.add(item)
            }
        }
        return out
    }
}
