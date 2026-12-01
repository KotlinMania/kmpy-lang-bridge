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
