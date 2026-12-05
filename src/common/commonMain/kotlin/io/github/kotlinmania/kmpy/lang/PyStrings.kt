package io.github.kotlinmania.kmpy.lang

public fun pyToCamel(text: String): String =
    text
        .split('_')
        .filter { it.isNotEmpty() }
        .mapIndexed { index, part ->
            if (index == 0) {
                part
            } else {
                part.replaceFirstChar(Char::uppercaseChar)
            }
        }.joinToString("")

public fun pySplitWhitespace(text: String): List<String> {
    val result = mutableListOf<String>()
    var start = -1
    for (i in text.indices) {
        val isWs = text[i].isWhitespace()
        if (!isWs && start < 0) {
            start = i
        } else if (isWs && start >= 0) {
            result += text.substring(start, i)
            start = -1
        }
    }
    if (start >= 0) {
        result += text.substring(start)
    }
    return result
}

public fun String.pyIsSpace(): Boolean = isNotEmpty() && all { it.isWhitespace() }

public fun String.pyFind(
    sub: String,
    start: Int = 0,
    end: Int? = null,
): Int {
    val effStart =
        if (start < 0) {
            (length + start).coerceAtLeast(0)
        } else {
            start.coerceAtMost(length)
        }
    val effEnd =
        if (end == null) {
            length
        } else if (end < 0) {
            (length + end).coerceAtLeast(0)
        } else {
            end.coerceAtMost(length)
        }
    if (effStart > effEnd) return -1
    if (sub.isEmpty()) return effStart
    val found = indexOf(sub, effStart)
    return if (found >= 0 && found + sub.length <= effEnd) found else -1
}

public fun String.pyRSplit(
    sep: String? = null,
    maxsplit: Int = -1,
): List<String> {
    if (sep == null) {
        var pos = length - 1
        while (pos >= 0 && this[pos].isWhitespace()) {
            pos--
        }
        if (pos < 0) return emptyList()
        val reversedParts = mutableListOf<String>()
        while (pos >= 0 && (maxsplit < 0 || reversedParts.size < maxsplit)) {
            val tokenEnd = pos + 1
            while (pos >= 0 && !this[pos].isWhitespace()) {
                pos--
            }
            if (pos < 0) {
                reversedParts += substring(0, tokenEnd)
                break
            }
            reversedParts += substring(pos + 1, tokenEnd)
            while (pos >= 0 && this[pos].isWhitespace()) {
                pos--
            }
        }
        if (pos >= 0) {
            reversedParts += substring(0, pos + 1)
        }
        return reversedParts.reversed()
    }
    if (sep.isEmpty()) {
        throw IllegalArgumentException("empty separator")
    }
    if (maxsplit == 0) {
        return listOf(this)
    }
    val reversedParts = mutableListOf<String>()
    var endIdx = length
    while (maxsplit < 0 || reversedParts.size < maxsplit) {
        val searchFrom = endIdx - sep.length
        if (searchFrom < 0) break
        val idx = lastIndexOf(sep, searchFrom)
        if (idx < 0) break
        reversedParts += substring(idx + sep.length, endIdx)
        endIdx = idx
    }
    reversedParts += substring(0, endIdx)
    return reversedParts.reversed()
}
