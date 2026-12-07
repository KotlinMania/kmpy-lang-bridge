package io.github.kotlinmania.kmpy.lang

private const val MAX_CODE_POINT: Int = 0x10FFFF
private const val SUPPLEMENTARY_MIN: Int = 0x10000
private const val ASCII_MASK: Int = 0xFF
private const val ASCII_LIMIT: Int = 0x80

private fun hasSurrogatePairs(text: String): Boolean {
    var i = 0
    val len = text.length
    while (i + 1 < len) {
        if (text[i].isHighSurrogate() && text[i + 1].isLowSurrogate()) {
            return true
        }
        i++
    }
    return false
}

public fun pyChr(codePoint: Int): String {
    if (codePoint !in 0..MAX_CODE_POINT) {
        throw IllegalArgumentException("chr() arg not in range(0x110000)")
    }
    return if (codePoint < SUPPLEMENTARY_MIN) {
        charArrayOf(codePoint.toChar()).concatToString()
    } else {
        val offset = codePoint - SUPPLEMENTARY_MIN
        val high = ((offset ushr 10) + 0xD800).toChar()
        val low = ((offset and 0x3FF) + 0xDC00).toChar()
        charArrayOf(high, low).concatToString()
    }
}

public fun pyOrd(text: String): Int {
    if (text.length == 1) {
        return text[0].code
    }
    if (text.length == 2 && text[0].isHighSurrogate() && text[1].isLowSurrogate()) {
        return SUPPLEMENTARY_MIN + ((text[0].code - 0xD800) shl 10) + (text[1].code - 0xDC00)
    }
    throw IllegalArgumentException("ord() expected a character, but string of length ${pyStrLen(text)} found")
}

public fun pyOrd(ch: Char): Int = ch.code

public fun pyStrCodePoints(text: String): List<String> {
    if (!hasSurrogatePairs(text)) {
        return List(text.length) { idx -> charArrayOf(text[idx]).concatToString() }
    }
    val out = ArrayList<String>(text.length)
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
            out.add(charArrayOf(ch, text[i + 1]).concatToString())
            i += 2
        } else {
            out.add(charArrayOf(ch).concatToString())
            i += 1
        }
    }
    return out
}

public fun pyStrLen(text: String): Int {
    if (!hasSurrogatePairs(text)) {
        return text.length
    }
    var count = 0
    var i = 0
    while (i < text.length) {
        if (text[i].isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
            i += 2
        } else {
            i += 1
        }
        count++
    }
    return count
}

public fun pyStrAt(
    text: String,
    index: Int,
): String {
    if (!hasSurrogatePairs(text)) {
        val len = text.length
        val resolved = if (index < 0) len + index else index
        if (resolved !in 0 until len) {
            throw IndexOutOfBoundsException("string index out of range")
        }
        return charArrayOf(text[resolved]).concatToString()
    }
    val pts = pyStrCodePoints(text)
    val resolved = if (index < 0) pts.size + index else index
    if (resolved !in 0 until pts.size) {
        throw IndexOutOfBoundsException("string index out of range")
    }
    return pts[resolved]
}

public fun pyStrSlice(
    text: String,
    start: Int? = null,
    end: Int? = null,
): String {
    if (!hasSurrogatePairs(text)) {
        val len = text.length
        val rawStart = start ?: 0
        val rawEnd = end ?: len
        val s = (if (rawStart < 0) len + rawStart else rawStart).coerceIn(0, len)
        val e = (if (rawEnd < 0) len + rawEnd else rawEnd).coerceIn(0, len)
        return if (s >= e) "" else text.substring(s, e)
    }
    val pts = pyStrCodePoints(text)
    val len = pts.size
    val rawStart = start ?: 0
    val rawEnd = end ?: len
    val s = (if (rawStart < 0) len + rawStart else rawStart).coerceIn(0, len)
    val e = (if (rawEnd < 0) len + rawEnd else rawEnd).coerceIn(0, len)
    if (s >= e) return ""
    return buildString {
        for (i in s until e) {
            append(pts[i])
        }
    }
}

public fun pyStrFromBytes(
    obj: Any?,
    encoding: String = "utf-8",
    errors: String = "strict",
): String =
    when (obj) {
        is ByteArray -> pyBytesDecode(obj, encoding = encoding, errors = errors)
        is PyByteArray -> pyBytesDecode(obj.toByteArray(), encoding = encoding, errors = errors)
        else -> {
            val typeName =
                when (obj) {
                    null -> "NoneType"
                    is String -> "str"
                    is Int -> "int"
                    is Long -> "int"
                    is Boolean -> "bool"
                    is Double, is Float -> "float"
                    is List<*> -> "list"
                    is Map<*, *> -> "dict"
                    else -> obj::class.simpleName ?: "object"
                }
            throw IllegalArgumentException("decoding to str: need a bytes-like object, $typeName found")
        }
    }

public fun pyBytesIsAscii(bytes: ByteArray): Boolean = bytes.all { (it.toInt() and ASCII_MASK) < ASCII_LIMIT }
