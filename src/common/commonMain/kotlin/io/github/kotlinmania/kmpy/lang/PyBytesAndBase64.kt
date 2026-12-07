package io.github.kotlinmania.kmpy.lang

public class PyBinasciiError(
    message: String,
) : IllegalArgumentException(message)

public object PyBase64 {
    private const val URL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private val DECODE_TABLE =
        IntArray(256) { -1 }.apply {
            for (idx in URL_ALPHABET.indices) {
                this[URL_ALPHABET[idx].code] = idx
            }
            // Python urlsafe_b64decode also accepts standard '+' and '/' before mapping.
            this['+'.code] = 62
            this['/'.code] = 63
        }

    public fun urlsafeB64Encode(input: ByteArray): ByteArray {
        if (input.isEmpty()) return ByteArray(0)
        val out = ByteArray(((input.size + 2) / 3) * 4)
        var i = 0
        var j = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val hasB1 = i + 1 < input.size
            val hasB2 = i + 2 < input.size
            val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out[j++] = URL_ALPHABET[(triple ushr 18) and 0x3F].code.toByte()
            out[j++] = URL_ALPHABET[(triple ushr 12) and 0x3F].code.toByte()
            out[j++] = if (hasB1) URL_ALPHABET[(triple ushr 6) and 0x3F].code.toByte() else '='.code.toByte()
            out[j++] = if (hasB2) URL_ALPHABET[triple and 0x3F].code.toByte() else '='.code.toByte()
            i += 3
        }
        return out
    }

    public fun urlsafeB64Decode(input: ByteArray): ByteArray {
        if (input.isEmpty()) return ByteArray(0)
        if (input.size % 4 != 0) {
            throw PyBinasciiError("Incorrect padding")
        }
        val padCount =
            when {
                input[input.size - 1] == '='.code.toByte() && input[input.size - 2] == '='.code.toByte() -> 2
                input[input.size - 1] == '='.code.toByte() -> 1
                else -> 0
            }
        val limit = input.size - padCount
        for (idx in 0 until limit) {
            val code = input[idx].toInt() and 0xFF
            if (DECODE_TABLE[code] < 0) {
                throw PyBinasciiError("Invalid base64 character")
            }
        }
        val out = ByteArray((input.size / 4) * 3 - padCount)
        var i = 0
        var j = 0
        while (i < input.size) {
            val c0 = DECODE_TABLE[input[i].toInt() and 0xFF]
            val c1 = DECODE_TABLE[input[i + 1].toInt() and 0xFF]
            val b2 = input[i + 2]
            val b3 = input[i + 3]
            val c2 = if (b2 == '='.code.toByte()) 0 else DECODE_TABLE[b2.toInt() and 0xFF]
            val c3 = if (b3 == '='.code.toByte()) 0 else DECODE_TABLE[b3.toInt() and 0xFF]
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out[j++] = ((triple ushr 16) and 0xFF).toByte()
            if (j < out.size) {
                out[j++] = ((triple ushr 8) and 0xFF).toByte()
            }
            if (j < out.size) {
                out[j++] = (triple and 0xFF).toByte()
            }
            i += 4
        }
        return out
    }

    public fun urlsafeB64Decode(input: String): ByteArray = urlsafeB64Decode(input.encodeToByteArray())
}

public object PyBinascii {
    private const val HEX_DIGITS = "0123456789abcdef"

    public fun a2bHex(hex: ByteArray): ByteArray {
        if (hex.size % 2 != 0) {
            throw PyBinasciiError("Odd-length string")
        }
        val out = ByteArray(hex.size / 2)
        for (idx in out.indices) {
            val hi = hexDigit(hex[idx * 2])
            val lo = hexDigit(hex[idx * 2 + 1])
            out[idx] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    public fun a2bHex(hex: String): ByteArray = a2bHex(hex.encodeToByteArray())

    public fun b2aHex(data: ByteArray): ByteArray {
        val out = ByteArray(data.size * 2)
        for (idx in data.indices) {
            val v = data[idx].toInt() and 0xFF
            out[idx * 2] = HEX_DIGITS[v ushr 4].code.toByte()
            out[idx * 2 + 1] = HEX_DIGITS[v and 0x0F].code.toByte()
        }
        return out
    }

    private fun hexDigit(b: Byte): Int =
        when (val ch = b.toInt().toChar()) {
            in '0'..'9' -> ch - '0'
            in 'a'..'f' -> ch - 'a' + 10
            in 'A'..'F' -> ch - 'A' + 10
            else -> throw PyBinasciiError("Non-hexadecimal digit found")
        }
}

public fun pyBytesJoin(
    separator: ByteArray,
    parts: List<ByteArray>,
): ByteArray {
    if (parts.isEmpty()) return ByteArray(0)
    val totalSize = parts.sumOf { it.size } + separator.size * (parts.size - 1)
    val out = ByteArray(totalSize)
    var pos = 0
    parts.forEachIndexed { idx, part ->
        if (idx > 0 && separator.isNotEmpty()) {
            separator.copyInto(out, pos)
            pos += separator.size
        }
        if (part.isNotEmpty()) {
            part.copyInto(out, pos)
            pos += part.size
        }
    }
    return out
}

public fun pyBytesReplace(
    input: ByteArray,
    old: ByteArray,
    replacement: ByteArray,
): ByteArray {
    if (old.isEmpty()) {
        if (input.isEmpty()) return replacement.copyOf()
        val out = ByteArray(input.size + replacement.size * (input.size + 1))
        var pos = 0
        for (b in input) {
            replacement.copyInto(out, pos)
            pos += replacement.size
            out[pos++] = b
        }
        replacement.copyInto(out, pos)
        return out
    }
    val chunks = ArrayList<ByteArray>()
    var i = 0
    while (i < input.size) {
        if (i + old.size <= input.size && matchesAt(input, i, old)) {
            chunks += replacement
            i += old.size
        } else {
            chunks += byteArrayOf(input[i])
            i++
        }
    }
    return pyBytesJoin(ByteArray(0), chunks)
}

public fun pyBytesRepeat(
    input: ByteArray,
    count: Int,
): ByteArray {
    if (count <= 0 || input.isEmpty()) return ByteArray(0)
    val out = ByteArray(input.size * count)
    var pos = 0
    repeat(count) {
        input.copyInto(out, pos)
        pos += input.size
    }
    return out
}

public fun pyBytesStartsWith(
    input: ByteArray,
    prefix: ByteArray,
): Boolean {
    if (input.size < prefix.size) return false
    return matchesAt(input, 0, prefix)
}

public fun pyBytesStartsWithAny(
    input: ByteArray,
    prefixes: List<ByteArray>,
): Boolean = prefixes.any { pyBytesStartsWith(input, it) }

public fun pyIntToBytes(
    value: Long,
    byteLength: Int,
    bigEndian: Boolean = true,
    signed: Boolean = false,
): ByteArray {
    if (!signed && value < 0L) {
        throw IllegalArgumentException("can't convert negative int to unsigned")
    }
    val out = ByteArray(byteLength)
    if (bigEndian) {
        var remaining = value
        for (i in byteLength - 1 downTo 0) {
            out[i] = (remaining and 0xFFL).toByte()
            remaining = remaining shr 8
        }
        val expectedRest = if (signed && value < 0L) -1L else 0L
        if (remaining != expectedRest) {
            throw IllegalArgumentException("int too big to convert")
        }
    } else {
        var remaining = value
        for (i in 0 until byteLength) {
            out[i] = (remaining and 0xFFL).toByte()
            remaining = remaining shr 8
        }
        val expectedRest = if (signed && value < 0L) -1L else 0L
        if (remaining != expectedRest) {
            throw IllegalArgumentException("int too big to convert")
        }
    }
    return out
}

public fun pyIntFromBytes(
    data: ByteArray,
    bigEndian: Boolean = true,
): Long {
    var result = 0L
    if (bigEndian) {
        for (b in data) {
            result = (result shl 8) or (b.toLong() and 0xFFL)
        }
    } else {
        for (i in data.size - 1 downTo 0) {
            result = (result shl 8) or (data[i].toLong() and 0xFFL)
        }
    }
    return result
}

public fun pyIntBitLength(value: Long): Int {
    val mag = if (value < 0L) -value else value
    return if (mag == 0L) 0 else 64 - mag.countLeadingZeroBits()
}

private fun matchesAt(
    haystack: ByteArray,
    offset: Int,
    needle: ByteArray,
): Boolean {
    for (k in needle.indices) {
        if (haystack[offset + k] != needle[k]) return false
    }
    return true
}

public fun pyBytesDecode(
    data: ByteArray,
    encoding: String = "utf-8",
    errors: String = "strict",
): String {
    val norm = encoding.lowercase().replace('_', '-')
    return when (norm) {
        "utf-8", "utf8", "utf-8-sig" -> {
            val start =
                if (norm == "utf-8-sig" &&
                    data.size >= 3 &&
                    data[0] == 0xEF.toByte() &&
                    data[1] == 0xBB.toByte() &&
                    data[2] == 0xBF.toByte()
                ) {
                    3
                } else {
                    0
                }
            decodeUtf8Bytes(data, start, errors)
        }
        "ascii", "us-ascii" -> decodeAsciiBytes(data, errors)
        "latin-1", "latin1", "iso-8859-1" -> buildLatin1String(data, 0, data.size)
        "utf-16" -> {
            if (data.size >= 2 && data[0] == 0xFE.toByte() && data[1] == 0xFF.toByte()) {
                decodeUtf16Bytes(data, 2, bigEndian = true)
            } else if (data.size >= 2 && data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte()) {
                decodeUtf16Bytes(data, 2, bigEndian = false)
            } else {
                decodeUtf16Bytes(data, 0, bigEndian = false)
            }
        }
        "utf-16-be", "utf-16be" -> decodeUtf16Bytes(data, 0, bigEndian = true)
        "utf-16-le", "utf-16le" -> decodeUtf16Bytes(data, 0, bigEndian = false)
        "utf-32" -> {
            if (data.size >= 4 && data[0] == 0.toByte() && data[1] == 0.toByte() &&
                data[2] == 0xFE.toByte() && data[3] == 0xFF.toByte()
            ) {
                decodeUtf32Bytes(data, 4, bigEndian = true)
            } else if (data.size >= 4 && data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte() &&
                data[2] == 0.toByte() && data[3] == 0.toByte()
            ) {
                decodeUtf32Bytes(data, 4, bigEndian = false)
            } else {
                decodeUtf32Bytes(data, 0, bigEndian = false)
            }
        }
        "utf-32-be", "utf-32be" -> decodeUtf32Bytes(data, 0, bigEndian = true)
        "utf-32-le", "utf-32le" -> decodeUtf32Bytes(data, 0, bigEndian = false)
        else -> throw IllegalArgumentException("Unsupported encoding: $encoding")
    }
}

private fun decodeAsciiBytes(
    data: ByteArray,
    errors: String,
): String =
    buildString {
        for (b in data) {
            val code = b.toInt() and 0xFF
            if (code <= 0x7F) {
                append(code.toChar())
            } else {
                when (errors) {
                    "ignore" -> Unit
                    "replace" -> append('\uFFFD')
                    else -> throw IllegalArgumentException("UnicodeDecodeError: ascii byte out of range")
                }
            }
        }
    }

private fun decodeUtf8Bytes(
    data: ByteArray,
    startOffset: Int,
    errors: String,
): String {
    if (errors == "replace" && startOffset == 0) {
        return data.decodeToString(throwOnInvalidSequence = false)
    }
    val slice = if (startOffset == 0) data else data.copyOfRange(startOffset, data.size)
    if (errors == "strict") {
        try {
            return slice.decodeToString(throwOnInvalidSequence = true)
        } catch (err: CharacterCodingException) {
            throw IllegalArgumentException("UnicodeDecodeError: invalid utf-8 sequence", err)
        }
    }
    return slice.decodeToString(throwOnInvalidSequence = false)
}

private fun decodeUtf16Bytes(
    data: ByteArray,
    startOffset: Int,
    bigEndian: Boolean,
): String {
    if ((data.size - startOffset) % 2 != 0) {
        throw IllegalArgumentException("UnicodeDecodeError: truncated utf-16 data")
    }
    return buildString {
        var i = startOffset
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = data[i + 1].toInt() and 0xFF
            val code = if (bigEndian) (b0 shl 8) or b1 else (b1 shl 8) or b0
            append(code.toChar())
            i += 2
        }
    }
}

private fun decodeUtf32Bytes(
    data: ByteArray,
    startOffset: Int,
    bigEndian: Boolean,
): String {
    if ((data.size - startOffset) % 4 != 0) {
        throw IllegalArgumentException("UnicodeDecodeError: truncated utf-32 data")
    }
    return buildString {
        var i = startOffset
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = data[i + 1].toInt() and 0xFF
            val b2 = data[i + 2].toInt() and 0xFF
            val b3 = data[i + 3].toInt() and 0xFF
            val cp =
                if (bigEndian) {
                    (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
                } else {
                    (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
                }
            if (cp in 0..0xFFFF) {
                append(cp.toChar())
            } else if (cp in 0x10000..0x10FFFF) {
                val u = cp - 0x10000
                append((0xD800 + (u ushr 10)).toChar())
                append((0xDC00 + (u and 0x3FF)).toChar())
            } else {
                throw IllegalArgumentException("UnicodeDecodeError: code point out of range: $cp")
            }
            i += 4
        }
    }
}

public fun pyBytesSplit(
    data: ByteArray,
    sep: ByteArray,
    maxsplit: Int = -1,
): List<ByteArray> {
    require(sep.isNotEmpty()) { "empty separator" }
    val parts = ArrayList<ByteArray>()
    var start = 0
    var pos = 0
    var splits = 0
    while (pos + sep.size <= data.size && (maxsplit < 0 || splits < maxsplit)) {
        if (matchesAt(data, pos, sep)) {
            parts += data.copyOfRange(start, pos)
            pos += sep.size
            start = pos
            splits++
        } else {
            pos++
        }
    }
    parts += data.copyOfRange(start, data.size)
    return parts
}

public fun pyBytesRSplit(
    data: ByteArray,
    sep: ByteArray,
    maxsplit: Int = -1,
): List<ByteArray> {
    require(sep.isNotEmpty()) { "empty separator" }
    if (maxsplit < 0) return pyBytesSplit(data, sep, -1)
    val reversedParts = ArrayList<ByteArray>()
    var end = data.size
    var pos = data.size - sep.size
    var splits = 0
    while (pos >= 0 && splits < maxsplit) {
        if (matchesAt(data, pos, sep)) {
            reversedParts += data.copyOfRange(pos + sep.size, end)
            end = pos
            pos -= sep.size
            splits++
        } else {
            pos--
        }
    }
    reversedParts += data.copyOfRange(0, end)
    reversedParts.reverse()
    return reversedParts
}

private class PyByteKey(
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean = other is PyByteKey && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = bytes.contentHashCode()
}

public class PyBytesMap<V> {
    private val backing: LinkedHashMap<PyByteKey, V> = LinkedHashMap()

    public val size: Int
        get() = backing.size

    public fun isEmpty(): Boolean = backing.isEmpty()

    public operator fun get(key: ByteArray): V? = backing[PyByteKey(key)]

    public operator fun set(
        key: ByteArray,
        value: V,
    ) {
        backing[PyByteKey(key.copyOf())] = value
    }

    public fun containsKey(key: ByteArray): Boolean = backing.containsKey(PyByteKey(key))

    public fun remove(key: ByteArray): V? = backing.remove(PyByteKey(key))

    public fun clear() {
        backing.clear()
    }
}

public class PyBytesSet(
    initial: List<ByteArray> = emptyList(),
) : Iterable<ByteArray> {
    public constructor(initial: PyBytesSet) : this(initial.toList())

    private val backing: LinkedHashSet<PyByteKey> = LinkedHashSet()

    init {
        for (item in initial) {
            backing.add(PyByteKey(item.copyOf()))
        }
    }

    public val size: Int
        get() = backing.size

    public fun isEmpty(): Boolean = backing.isEmpty()

    public fun isNotEmpty(): Boolean = backing.isNotEmpty()

    public operator fun contains(element: ByteArray): Boolean = backing.contains(PyByteKey(element))

    public fun add(element: ByteArray): Boolean = backing.add(PyByteKey(element.copyOf()))

    public fun remove(element: ByteArray): Boolean = backing.remove(PyByteKey(element))

    public fun pop(): ByteArray {
        val iter = backing.iterator()
        if (!iter.hasNext()) {
            throw NoSuchElementException("pop from an empty set")
        }
        val key = iter.next()
        iter.remove()
        return key.bytes
    }

    public fun clear() {
        backing.clear()
    }

    override fun iterator(): Iterator<ByteArray> = backing.asSequence().map { it.bytes }.iterator()

    override fun equals(other: Any?): Boolean = other is PyBytesSet && backing == other.backing

    override fun hashCode(): Int = backing.hashCode()
}

public class PyBytesMatch internal constructor(
    private val source: ByteArray,
    private val text: String,
    private val match: MatchResult,
    private val namedGroups: Map<String, Int> = emptyMap(),
) {
    private fun groupRange(index: Int): IntRange {
        if (index == 0) return match.range
        val g =
            match.groups[index]
                ?: throw IndexOutOfBoundsException("no such group: $index")
        val inMatchIdx = if (match.value.isNotEmpty()) match.value.indexOf(g.value) else -1
        val absStart =
            if (inMatchIdx >= 0) {
                match.range.first + inMatchIdx
            } else {
                text.indexOf(g.value, startIndex = match.range.first)
            }
        check(absStart >= 0) { "Group $index substring not found within match" }
        return absStart until (absStart + g.value.length)
    }

    public fun group(index: Int = 0): ByteArray {
        val g =
            match.groups[index]
                ?: throw IndexOutOfBoundsException("no such group: $index")
        if (index == 0) {
            return source.copyOfRange(match.range.first, match.range.last + 1)
        }
        return ByteArray(g.value.length) { i -> g.value[i].code.toByte() }
    }

    public fun group(name: String): ByteArray {
        val idx = namedGroups[name] ?: throw IndexOutOfBoundsException("no such group: $name")
        return group(idx)
    }

    public fun groupdict(): Map<String, ByteArray?> {
        val out = LinkedHashMap<String, ByteArray?>(namedGroups.size)
        for ((name, idx) in namedGroups) {
            val g = match.groups[idx]
            out[name] =
                if (g == null) {
                    null
                } else {
                    val range = groupRange(idx)
                    source.copyOfRange(range.first, range.last + 1)
                }
        }
        return out
    }

    public fun start(index: Int = 0): Int = groupRange(index).first

    public fun end(index: Int = 0): Int = groupRange(index).last + 1

    public fun span(index: Int = 0): List<Int> {
        val range = groupRange(index)
        return listOf(range.first, range.last + 1)
    }
}

public class PyBytesRegex(
    pattern: ByteArray,
    flags: Int = 0,
) {
    private val compiled: PyPattern = PyPattern(buildLatin1String(pattern, 0, pattern.size), flags)
    private val regex: Regex
        get() = compiled.regex
    private val namedGroups: Map<String, Int>
        get() = compiled.namedGroups

    public fun findIter(input: ByteArray): List<PyBytesMatch> {
        val text = buildLatin1String(input, 0, input.size)
        return regex.findAll(text).map { PyBytesMatch(input, text, it, namedGroups) }.toList()
    }

    public fun findIter(input: PyByteArray): List<PyBytesMatch> = findIter(input.toByteArray())

    public fun search(
        input: ByteArray,
        pos: Int = 0,
        endpos: Int = input.size,
    ): PyBytesMatch? {
        val limit = endpos.coerceIn(0, input.size)
        val start = pos.coerceIn(0, limit)
        val text = buildLatin1String(input, 0, limit)
        return regex.find(text, startIndex = start)?.let { PyBytesMatch(input, text, it, namedGroups) }
    }

    public fun search(
        input: PyByteArray,
        pos: Int = 0,
        endpos: Int = input.size,
    ): PyBytesMatch? = search(input.toByteArray(), pos, endpos)

    public fun match(
        input: ByteArray,
        pos: Int = 0,
        endpos: Int = input.size,
    ): PyBytesMatch? {
        val limit = endpos.coerceIn(0, input.size)
        val start = pos.coerceIn(0, limit)
        val text = buildLatin1String(input, 0, limit)
        return regex.matchAt(text, index = start)?.let { PyBytesMatch(input, text, it, namedGroups) }
    }

    public fun match(
        input: PyByteArray,
        pos: Int = 0,
        endpos: Int = input.size,
    ): PyBytesMatch? = match(input.toByteArray(), pos, endpos)

    public fun fullmatch(input: ByteArray): PyBytesMatch? {
        val text = buildLatin1String(input, 0, input.size)
        return regex.matchEntire(text)?.let { PyBytesMatch(input, text, it, namedGroups) }
    }

    public fun fullmatch(input: PyByteArray): PyBytesMatch? = fullmatch(input.toByteArray())
}

private fun buildLatin1String(
    data: ByteArray,
    start: Int,
    end: Int,
): String =
    buildString(end - start) {
        for (i in start until end) {
            append((data[i].toInt() and 0xFF).toChar())
        }
    }

public fun ByteArray.pyStartsWith(
    prefix: ByteArray,
    start: Int = 0,
): Boolean {
    val offset = if (start < 0) (size + start).coerceAtLeast(0) else start
    if (offset > size || offset + prefix.size > size) return false
    for (idx in prefix.indices) {
        if (this[offset + idx] != prefix[idx]) return false
    }
    return true
}

public fun ByteArray.pyStartsWithAny(
    prefixes: List<ByteArray>,
    start: Int = 0,
): Boolean = prefixes.any { pyStartsWith(it, start) }

public fun pyBytesLower(data: ByteArray): ByteArray =
    ByteArray(data.size) { idx -> asciiLowerByte(data[idx]) }

public fun pyBytesUpper(data: ByteArray): ByteArray =
    ByteArray(data.size) { idx -> asciiUpperByte(data[idx]) }

public fun pyBytesTitle(data: ByteArray): ByteArray {
    var previousWasCased = false
    return ByteArray(data.size) { idx ->
        val raw = data[idx]
        val code = raw.toInt() and 0xFF
        val isAsciiLetter = code in 'A'.code..'Z'.code || code in 'a'.code..'z'.code
        if (isAsciiLetter) {
            val out = if (previousWasCased) asciiLowerByte(raw) else asciiUpperByte(raw)
            previousWasCased = true
            out
        } else {
            previousWasCased = false
            raw
        }
    }
}

public fun pyBytesStrip(
    data: ByteArray,
    chars: ByteArray? = null,
): ByteArray {
    var start = 0
    var end = data.size
    if (chars == null) {
        while (start < end && isAsciiWhitespace(data[start])) start++
        while (end > start && isAsciiWhitespace(data[end - 1])) end--
    } else {
        while (start < end && data[start] in chars) start++
        while (end > start && data[end - 1] in chars) end--
    }
    return data.copyOfRange(start, end)
}

public fun pyBytesCompare(
    a: ByteArray,
    b: ByteArray,
): Int {
    val minSize = minOf(a.size, b.size)
    for (idx in 0 until minSize) {
        val cmp = (a[idx].toInt() and 0xFF) - (b[idx].toInt() and 0xFF)
        if (cmp != 0) return cmp
    }
    return a.size - b.size
}

public fun pyBytesSorted(items: List<ByteArray>): List<ByteArray> = items.sortedWith(::pyBytesCompare)

public fun pyBytesSorted(items: PyBytesSet): List<ByteArray> = items.sortedWith(::pyBytesCompare)

public fun pyBytesFormat(
    template: ByteArray,
    args: Any?,
): ByteArray {
    val argList: List<Any?> = if (args is List<*>) args else listOf(args)
    val out = ArrayList<Byte>(template.size)
    var argIdx = 0
    var idx = 0
    while (idx < template.size) {
        val b = template[idx]
        if (b == '%'.code.toByte() && idx + 1 < template.size) {
            val spec = (template[idx + 1].toInt() and 0xFF).toChar()
            if (spec == '%') {
                out.add('%'.code.toByte())
            } else {
                require(argIdx < argList.size) { "not enough arguments for format bytes" }
                val formatted = formatSingleBytesArg(spec, argList[argIdx++])
                for (fb in formatted) {
                    out.add(fb)
                }
            }
            idx += 2
        } else {
            out.add(b)
            idx++
        }
    }
    require(argIdx == argList.size) { "not all arguments converted during bytes formatting" }
    return out.toByteArray()
}

private fun formatSingleBytesArg(
    spec: Char,
    arg: Any?,
): ByteArray =
    when (spec) {
        's', 'b' ->
            when (arg) {
                is ByteArray -> arg
                is PyByteArray -> arg.toByteArray()
                else -> arg.toString().encodeToByteArray()
            }
        'd', 'i', 'u' -> (arg as Number).toLong().toString().encodeToByteArray()
        'x' -> (arg as Number).toLong().toString(16).encodeToByteArray()
        'X' ->
            (arg as Number)
                .toLong()
                .toString(16)
                .uppercase()
                .encodeToByteArray()
        else -> throw IllegalArgumentException("Unsupported bytes format specifier: %$spec")
    }
