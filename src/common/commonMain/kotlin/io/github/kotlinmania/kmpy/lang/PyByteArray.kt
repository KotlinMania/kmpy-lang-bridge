package io.github.kotlinmania.kmpy.lang

private const val UNSIGNED_BYTE_MASK_BA: Int = 0xFF
private const val INITIAL_BUFFER_CAPACITY: Int = 16
private const val COMPACT_HEAD_THRESHOLD: Int = 64

internal fun isAsciiWhitespace(b: Byte): Boolean {
    val code = b.toInt() and UNSIGNED_BYTE_MASK_BA
    return code == 0x20 || code == 0x09 || code == 0x0A || code == 0x0D || code == 0x0B || code == 0x0C
}

internal fun asciiLowerByte(b: Byte): Byte {
    val code = b.toInt() and UNSIGNED_BYTE_MASK_BA
    return if (code in 'A'.code..'Z'.code) (code + 32).toByte() else b
}

internal fun asciiUpperByte(b: Byte): Byte {
    val code = b.toInt() and UNSIGNED_BYTE_MASK_BA
    return if (code in 'a'.code..'z'.code) (code - 32).toByte() else b
}

private fun toCheckedByte(value: Any?): Byte {
    val code =
        when (value) {
            is Byte -> value.toInt() and UNSIGNED_BYTE_MASK_BA
            is Int -> value
            is Long -> {
                if (value !in 0L..UNSIGNED_BYTE_MASK_BA.toLong()) {
                    throw IllegalArgumentException("byte must be in range(0, 256): $value")
                }
                value.toInt()
            }
            else -> throw IllegalArgumentException("'${value?.let { it::class.simpleName } ?: "null"}' object cannot be interpreted as an integer")
        }
    if (code !in 0..UNSIGNED_BYTE_MASK_BA) {
        throw IllegalArgumentException("byte must be in range(0, 256): $code")
    }
    return code.toByte()
}

private fun coerceBytesFromIterable(iterable: Iterable<*>): ByteArray {
    val collected = ArrayList<Byte>()
    for (item in iterable) {
        collected += toCheckedByte(item)
    }
    val out = ByteArray(collected.size)
    for (idx in collected.indices) {
        out[idx] = collected[idx]
    }
    return out
}

public fun pyBytes(value: Any?): ByteArray =
    when (value) {
        is ByteArray -> value
        is PyByteArray -> value.toByteArray()
        is Int -> {
            require(value >= 0) { "negative count: $value" }
            ByteArray(value)
        }
        is Iterable<*> -> coerceBytesFromIterable(value)
        else -> throw IllegalArgumentException("cannot convert '${value?.let { it::class.simpleName } ?: "null"}' object to bytes")
    }

public fun ByteArray.pyFind(
    sub: ByteArray,
    start: Int = 0,
    end: Int = this.size,
): Int {
    val n = size
    val rawStart = if (start < 0) n + start else start
    val rawEnd = if (end < 0) n + end else end
    val s = rawStart.coerceIn(0, n)
    val e = rawEnd.coerceIn(0, n)
    if (sub.isEmpty()) {
        return if (s <= e) s else -1
    }
    if (sub.size > e - s) return -1
    val limit = e - sub.size
    for (pos in s..limit) {
        var matched = true
        for (k in sub.indices) {
            if (this[pos + k] != sub[k]) {
                matched = false
                break
            }
        }
        if (matched) return pos
    }
    return -1
}

public fun ByteArray.pyEndsWith(suffix: ByteArray): Boolean {
    if (suffix.size > size) return false
    val offset = size - suffix.size
    for (idx in suffix.indices) {
        if (this[offset + idx] != suffix[idx]) return false
    }
    return true
}

public class PyByteArray {
    private var buffer: ByteArray
    private var head: Int = 0
    private var tail: Int = 0

    public constructor() {
        buffer = ByteArray(INITIAL_BUFFER_CAPACITY)
    }

    public constructor(initial: ByteArray) {
        buffer = initial.copyOf()
        tail = initial.size
    }

    public constructor(other: PyByteArray) {
        buffer = other.toByteArray()
        tail = buffer.size
    }

    public constructor(size: Int) {
        require(size >= 0) { "negative count: $size" }
        buffer = ByteArray(size)
        tail = size
    }

    public constructor(source: Any?) {
        val initial =
            when (source) {
                is ByteArray -> source.copyOf()
                is PyByteArray -> source.toByteArray()
                is Int -> {
                    require(source >= 0) { "negative count: $source" }
                    ByteArray(source)
                }
                is Iterable<*> -> coerceBytesFromIterable(source)
                else -> throw IllegalArgumentException(
                    "cannot convert '${source?.let { it::class.simpleName } ?: "null"}' object to bytearray",
                )
            }
        buffer = initial
        tail = initial.size
    }

    public val size: Int
        get() = tail - head

    public fun isEmpty(): Boolean = tail == head

    public fun isNotEmpty(): Boolean = tail > head

    private fun normalizeIndex(index: Int): Int {
        val currentSize = size
        val normalized = if (index < 0) currentSize + index else index
        if (normalized !in 0 until currentSize) {
            throw IndexOutOfBoundsException("bytearray index out of range: $index")
        }
        return normalized
    }

    private fun clampBounds(
        start: Int?,
        end: Int?,
    ): Pair<Int, Int> {
        val n = size
        val rawStart = start ?: 0
        val s = (if (rawStart < 0) n + rawStart else rawStart).coerceIn(0, n)
        val rawEnd = end ?: n
        val e = (if (rawEnd < 0) n + rawEnd else rawEnd).coerceIn(0, n)
        return s to e
    }

    private fun maybeCompact() {
        if (head == tail) {
            head = 0
            tail = 0
            return
        }
        if (head > COMPACT_HEAD_THRESHOLD && head * 2 >= buffer.size) {
            val len = tail - head
            buffer.copyInto(buffer, destinationOffset = 0, startIndex = head, endIndex = tail)
            head = 0
            tail = len
        }
    }

    private fun ensureCapacity(extra: Int) {
        if (extra <= 0) return
        if (tail + extra <= buffer.size) return
        val currentSize = size
        if (currentSize + extra <= buffer.size) {
            if (currentSize > 0) {
                buffer.copyInto(buffer, destinationOffset = 0, startIndex = head, endIndex = tail)
            }
            head = 0
            tail = currentSize
            return
        }
        val doubled = buffer.size * 2
        val targetCap = maxOf(doubled, currentSize + extra, INITIAL_BUFFER_CAPACITY)
        val next = ByteArray(targetCap)
        if (currentSize > 0) {
            buffer.copyInto(next, destinationOffset = 0, startIndex = head, endIndex = tail)
        }
        buffer = next
        head = 0
        tail = currentSize
    }

    public operator fun get(index: Int): Int {
        val normalized = normalizeIndex(index)
        return buffer[head + normalized].toInt() and UNSIGNED_BYTE_MASK_BA
    }

    public operator fun set(
        index: Int,
        value: Int,
    ) {
        val normalized = normalizeIndex(index)
        require(value in 0..UNSIGNED_BYTE_MASK_BA) { "byte must be in range(0, 256): $value" }
        buffer[head + normalized] = value.toByte()
    }

    public fun slice(
        start: Int? = null,
        end: Int? = null,
    ): PyByteArray {
        val (s, e) = clampBounds(start, end)
        if (e <= s) return PyByteArray()
        return PyByteArray(buffer.copyOfRange(head + s, head + e))
    }

    public fun delItem(index: Int) {
        val currentSize = size
        val normalized = normalizeIndex(index)
        when (normalized) {
            0 -> head += 1
            currentSize - 1 -> tail -= 1
            else -> {
                buffer.copyInto(
                    buffer,
                    destinationOffset = head + normalized,
                    startIndex = head + normalized + 1,
                    endIndex = tail,
                )
                tail -= 1
            }
        }
        maybeCompact()
    }

    public fun delSlice(
        start: Int? = null,
        end: Int? = null,
    ) {
        val (s, e) = clampBounds(start, end)
        if (e <= s) return
        val currentSize = size
        when {
            s == 0 && e == currentSize -> {
                head = 0
                tail = 0
                return
            }
            s == 0 -> head += e
            e == currentSize -> tail = head + s
            else -> {
                buffer.copyInto(
                    buffer,
                    destinationOffset = head + s,
                    startIndex = head + e,
                    endIndex = tail,
                )
                tail -= (e - s)
            }
        }
        maybeCompact()
    }

    public fun append(value: Int) {
        require(value in 0..UNSIGNED_BYTE_MASK_BA) { "byte must be in range(0, 256): $value" }
        ensureCapacity(1)
        buffer[tail++] = value.toByte()
    }

    public fun extend(other: ByteArray) {
        if (other.isEmpty()) return
        ensureCapacity(other.size)
        other.copyInto(buffer, destinationOffset = tail)
        tail += other.size
    }

    public fun extend(other: PyByteArray) {
        val otherLen = other.size
        if (otherLen == 0) return
        val src = if (other === this) other.toByteArray() else null
        ensureCapacity(otherLen)
        if (src != null) {
            src.copyInto(buffer, destinationOffset = tail)
        } else {
            other.buffer.copyInto(buffer, destinationOffset = tail, startIndex = other.head, endIndex = other.tail)
        }
        tail += otherLen
    }

    public fun extend(other: Any?) {
        when (other) {
            is ByteArray -> extend(other)
            is PyByteArray -> extend(other)
            is Iterable<*> -> extend(coerceBytesFromIterable(other))
            else -> throw IllegalArgumentException(
                "cannot extend bytearray with '${other?.let { it::class.simpleName } ?: "null"}'",
            )
        }
    }

    public operator fun plus(other: ByteArray): PyByteArray {
        val currentSize = size
        val combined = ByteArray(currentSize + other.size)
        if (currentSize > 0) {
            buffer.copyInto(combined, destinationOffset = 0, startIndex = head, endIndex = tail)
        }
        other.copyInto(combined, destinationOffset = currentSize)
        return PyByteArray(combined)
    }

    public operator fun plus(other: PyByteArray): PyByteArray {
        val currentSize = size
        val otherSize = other.size
        val combined = ByteArray(currentSize + otherSize)
        if (currentSize > 0) {
            buffer.copyInto(combined, destinationOffset = 0, startIndex = head, endIndex = tail)
        }
        if (otherSize > 0) {
            other.buffer.copyInto(combined, destinationOffset = currentSize, startIndex = other.head, endIndex = other.tail)
        }
        return PyByteArray(combined)
    }

    public fun clear() {
        head = 0
        tail = 0
    }

    public fun find(
        sub: ByteArray,
        start: Int = 0,
        end: Int = size,
    ): Int {
        val (s, e) = clampBounds(start, end)
        if (sub.isEmpty()) {
            return if (s <= e) s else -1
        }
        if (sub.size > e - s) return -1
        val limit = e - sub.size
        for (pos in s..limit) {
            var matched = true
            for (k in sub.indices) {
                if (buffer[head + pos + k] != sub[k]) {
                    matched = false
                    break
                }
            }
            if (matched) return pos
        }
        return -1
    }

    public fun find(
        sub: PyByteArray,
        start: Int = 0,
        end: Int = size,
    ): Int = find(sub.toByteArray(), start, end)

    public fun startsWith(
        prefix: ByteArray,
        start: Int = 0,
    ): Boolean {
        val currentSize = size
        val offset = if (start < 0) (currentSize + start).coerceAtLeast(0) else start
        if (offset > currentSize || offset + prefix.size > currentSize) return false
        for (idx in prefix.indices) {
            if (buffer[head + offset + idx] != prefix[idx]) return false
        }
        return true
    }

    public fun startsWith(
        prefix: PyByteArray,
        start: Int = 0,
    ): Boolean = startsWith(prefix.toByteArray(), start)

    public fun endsWith(suffix: ByteArray): Boolean {
        val currentSize = size
        if (suffix.size > currentSize) return false
        val offset = tail - suffix.size
        for (idx in suffix.indices) {
            if (buffer[offset + idx] != suffix[idx]) return false
        }
        return true
    }

    public fun endsWith(suffix: PyByteArray): Boolean = endsWith(suffix.toByteArray())

    public fun split(
        sep: ByteArray,
        maxsplit: Int = -1,
    ): List<PyByteArray> {
        require(sep.isNotEmpty()) { "empty separator" }
        val parts = ArrayList<PyByteArray>()
        var start = head
        var pos = head
        var splits = 0
        while (pos + sep.size <= tail && (maxsplit < 0 || splits < maxsplit)) {
            var matched = true
            for (k in sep.indices) {
                if (buffer[pos + k] != sep[k]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                parts += PyByteArray(buffer.copyOfRange(start, pos))
                pos += sep.size
                start = pos
                splits++
            } else {
                pos++
            }
        }
        parts += PyByteArray(buffer.copyOfRange(start, tail))
        return parts
    }

    public fun split(
        sep: PyByteArray,
        maxsplit: Int = -1,
    ): List<PyByteArray> = split(sep.toByteArray(), maxsplit)

    public fun split(maxsplit: Int = -1): List<PyByteArray> {
        val parts = ArrayList<PyByteArray>()
        var idx = head
        var splits = 0
        while (idx < tail) {
            while (idx < tail && isAsciiWhitespace(buffer[idx])) idx++
            if (idx >= tail) break
            if (maxsplit in 0..splits) {
                var endIdx = tail
                while (endIdx > idx && isAsciiWhitespace(buffer[endIdx - 1])) endIdx--
                parts += PyByteArray(buffer.copyOfRange(idx, endIdx))
                break
            }
            val start = idx
            while (idx < tail && !isAsciiWhitespace(buffer[idx])) idx++
            parts += PyByteArray(buffer.copyOfRange(start, idx))
            splits++
        }
        return parts
    }

    public fun strip(): PyByteArray {
        var s = head
        var e = tail
        while (s < e && isAsciiWhitespace(buffer[s])) s++
        while (e > s && isAsciiWhitespace(buffer[e - 1])) e--
        return PyByteArray(buffer.copyOfRange(s, e))
    }

    public fun strip(chars: ByteArray): PyByteArray {
        var s = head
        var e = tail
        while (s < e && buffer[s] in chars) s++
        while (e > s && buffer[e - 1] in chars) e--
        return PyByteArray(buffer.copyOfRange(s, e))
    }

    public fun lower(): PyByteArray =
        PyByteArray(
            ByteArray(size) { idx -> asciiLowerByte(buffer[head + idx]) },
        )

    public fun upper(): PyByteArray =
        PyByteArray(
            ByteArray(size) { idx -> asciiUpperByte(buffer[head + idx]) },
        )

    public fun decode(
        encoding: String = "utf-8",
        errors: String = "strict",
    ): String = pyBytesDecode(toByteArray(), encoding, errors)

    public fun isascii(): Boolean = pyBytesIsAscii(toByteArray())

    public fun toByteArray(): ByteArray = buffer.copyOfRange(head, tail)

    public fun contentEquals(other: ByteArray): Boolean {
        if (size != other.size) return false
        for (idx in other.indices) {
            if (buffer[head + idx] != other[idx]) return false
        }
        return true
    }

    public fun contentEquals(other: PyByteArray): Boolean {
        val currentSize = size
        if (currentSize != other.size) return false
        for (idx in 0 until currentSize) {
            if (buffer[head + idx] != other.buffer[other.head + idx]) return false
        }
        return true
    }

    override fun equals(other: Any?): Boolean =
        when (other) {
            is PyByteArray -> contentEquals(other)
            else -> false
        }

    override fun hashCode(): Int {
        var result = 1
        for (idx in head until tail) {
            result = 31 * result + buffer[idx].toInt()
        }
        return result
    }

    override fun toString(): String = "bytearray(${toByteArray().decodeToString(throwOnInvalidSequence = false)})"
}
