package io.github.kotlinmania.kmpy.lang

public object PyBisect {
    public fun bisectLeft(
        a: List<Int>,
        x: Int,
        lo: Int = 0,
        hi: Int? = null,
    ): Int {
        require(lo >= 0) { "lo must be non-negative" }
        var low = lo
        var high = hi ?: a.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (a[mid] < x) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low
    }

    public fun bisectLeft(
        a: List<Long>,
        x: Long,
        lo: Int = 0,
        hi: Int? = null,
    ): Int {
        require(lo >= 0) { "lo must be non-negative" }
        var low = lo
        var high = hi ?: a.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (a[mid] < x) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low
    }

    public fun bisectLeft(
        a: IntArray,
        x: Int,
        lo: Int = 0,
        hi: Int? = null,
    ): Int {
        require(lo >= 0) { "lo must be non-negative" }
        var low = lo
        var high = hi ?: a.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (a[mid] < x) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low
    }

    public fun bisectRight(
        a: List<Int>,
        x: Int,
        lo: Int = 0,
        hi: Int? = null,
    ): Int {
        require(lo >= 0) { "lo must be non-negative" }
        var low = lo
        var high = hi ?: a.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (x < a[mid]) {
                high = mid
            } else {
                low = mid + 1
            }
        }
        return low
    }

    public fun bisectRight(
        a: List<Long>,
        x: Long,
        lo: Int = 0,
        hi: Int? = null,
    ): Int {
        require(lo >= 0) { "lo must be non-negative" }
        var low = lo
        var high = hi ?: a.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (x < a[mid]) {
                high = mid
            } else {
                low = mid + 1
            }
        }
        return low
    }

    public fun bisectRight(
        a: IntArray,
        x: Int,
        lo: Int = 0,
        hi: Int? = null,
    ): Int {
        require(lo >= 0) { "lo must be non-negative" }
        var low = lo
        var high = hi ?: a.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (x < a[mid]) {
                high = mid
            } else {
                low = mid + 1
            }
        }
        return low
    }
}
