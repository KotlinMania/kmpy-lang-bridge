package io.github.kotlinmania.kmpy.lang

public object PyCodecs {
    public fun decode(
        text: String,
        encoding: String = "utf-8",
    ): String =
        when (encoding.lowercase().replace('_', '-')) {
            "unicode-escape", "raw-unicode-escape" -> decodeUnicodeEscape(text)
            "utf-8", "utf8", "ascii", "latin-1", "latin1", "iso-8859-1" -> text
            else -> throw IllegalArgumentException("unknown encoding: $encoding")
        }

    private fun decodeUnicodeEscape(text: String): String {
        val out = StringBuilder(text.length)
        var idx = 0
        while (idx < text.length) {
            val ch = text[idx]
            if (ch != '\\' || idx + 1 >= text.length) {
                out.append(ch)
                idx++
                continue
            }
            val next = text[idx + 1]
            when (next) {
                '\\' -> {
                    out.append('\\')
                    idx += 2
                }
                '\'' -> {
                    out.append('\'')
                    idx += 2
                }
                '"' -> {
                    out.append('"')
                    idx += 2
                }
                'a' -> {
                    out.append('\u0007')
                    idx += 2
                }
                'b' -> {
                    out.append('\b')
                    idx += 2
                }
                'f' -> {
                    out.append('\u000C')
                    idx += 2
                }
                'n' -> {
                    out.append('\n')
                    idx += 2
                }
                'r' -> {
                    out.append('\r')
                    idx += 2
                }
                't' -> {
                    out.append('\t')
                    idx += 2
                }
                'v' -> {
                    out.append('\u000B')
                    idx += 2
                }
                '\n' -> {
                    idx += 2
                }
                in '0'..'7' -> {
                    var end = idx + 2
                    while (end < text.length && end < idx + 4 && text[end] in '0'..'7') {
                        end++
                    }
                    val code = text.substring(idx + 1, end).toInt(8)
                    out.append(code.toChar())
                    idx = end
                }
                'x' -> {
                    val hex = text.substringOrThrow(idx + 2, 2, "truncated \\xXX escape")
                    out.append(hex.toInt(16).toChar())
                    idx += 4
                }
                'u' -> {
                    val hex = text.substringOrThrow(idx + 2, 4, "truncated \\uXXXX escape")
                    out.append(hex.toInt(16).toChar())
                    idx += 6
                }
                'U' -> {
                    val hex = text.substringOrThrow(idx + 2, 8, "truncated \\UXXXXXXXX escape")
                    appendCodePoint(out, hex.toInt(16))
                    idx += 10
                }
                else -> {
                    out.append('\\').append(next)
                    idx += 2
                }
            }
        }
        return out.toString()
    }

    private fun String.substringOrThrow(
        start: Int,
        len: Int,
        message: String,
    ): String {
        if (start + len > length) {
            throw IllegalArgumentException(message)
        }
        return substring(start, start + len)
    }

    private fun appendCodePoint(
        out: StringBuilder,
        codePoint: Int,
    ) {
        if (codePoint <= 0xFFFF) {
            out.append(codePoint.toChar())
        } else {
            val offset = codePoint - 0x10000
            out.append(((offset ushr 10) + 0xD800).toChar())
            out.append(((offset and 0x3FF) + 0xDC00).toChar())
        }
    }
}
