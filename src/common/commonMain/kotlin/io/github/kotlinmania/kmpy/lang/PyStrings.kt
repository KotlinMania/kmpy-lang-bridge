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
