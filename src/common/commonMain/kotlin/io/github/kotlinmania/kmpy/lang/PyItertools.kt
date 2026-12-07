package io.github.kotlinmania.kmpy.lang

public object PyItertools {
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
