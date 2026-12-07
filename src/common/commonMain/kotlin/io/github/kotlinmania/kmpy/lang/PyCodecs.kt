package io.github.kotlinmania.kmpy.lang

public open class PyUnicodeError(
    message: String? = null,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)

public open class PyUnicodeDecodeError(
    message: String? = null,
    cause: Throwable? = null,
) : PyUnicodeError(message, cause)

public open class PyUnicodeEncodeError(
    message: String? = null,
    cause: Throwable? = null,
) : PyUnicodeError(message, cause)

public open class PyCodec {
    public open fun encode(
        data: String,
        errors: String = "strict",
    ): Pair<ByteArray, Int> {
        val bytes = pyStrEncode(data, encoding = "utf-8", errors = errors)
        return Pair(bytes, pyStrLen(data))
    }

    public open fun decode(
        data: ByteArray,
        errors: String = "strict",
    ): Pair<String, Int> {
        val decoded = pyBytesDecode(data, encoding = "utf-8", errors = errors)
        return Pair(decoded, data.size)
    }
}

public open class PyBufferedIncrementalEncoder(
    public val errors: String = "strict",
) {
    public var buffer: String = ""

    public open fun bufferEncode(
        data: String,
        errors: String,
        final: Boolean,
    ): Pair<ByteArray, Int> {
        val encoded = pyStrEncode(data, encoding = "utf-8", errors = errors)
        return Pair(encoded, pyStrLen(data))
    }

    public open fun encode(
        input: String,
        final: Boolean = false,
    ): ByteArray {
        val data = buffer + input
        val (result, consumed) = bufferEncode(data, errors, final)
        val totalLen = pyStrLen(data)
        buffer = if (consumed >= totalLen) "" else pyStrSlice(data, start = consumed)
        return result
    }

    public open fun reset() {
        buffer = ""
    }

    public open fun getstate(): Any = Pair(buffer.encodeToByteArray(), 0)

    public open fun setstate(state: Any?) {
        when (state) {
            is Pair<*, *> -> {
                val raw = state.first
                buffer = if (raw is ByteArray) raw.decodeToString() else ""
            }
            else -> reset()
        }
    }
}

public open class PyBufferedIncrementalDecoder(
    public val errors: String = "strict",
) {
    public var buffer: ByteArray = ByteArray(0)

    public open fun bufferDecode(
        data: Any?,
        errors: String,
        final: Boolean,
    ): Pair<String, Int> {
        val bytes =
            when (data) {
                is ByteArray -> data
                is PyByteArray -> data.toByteArray()
                is String -> data.encodeToByteArray()
                else -> throw PyUnicodeDecodeError("Expected bytes or string for incremental decode")
            }
        val decoded = pyBytesDecode(bytes, encoding = "utf-8", errors = errors)
        return Pair(decoded, bytes.size)
    }

    public open fun decode(
        input: ByteArray,
        final: Boolean = false,
    ): String {
        val data =
            if (buffer.isEmpty()) {
                input
            } else {
                ByteArray(buffer.size + input.size).also { combined ->
                    buffer.copyInto(combined, destinationOffset = 0)
                    input.copyInto(combined, destinationOffset = buffer.size)
                }
            }
        val (result, consumed) = bufferDecode(data, errors, final)
        buffer = if (consumed >= data.size) ByteArray(0) else data.copyOfRange(consumed, data.size)
        return result
    }

    public open fun reset() {
        buffer = ByteArray(0)
    }

    public open fun getstate(): Pair<ByteArray, Int> = Pair(buffer, 0)

    public open fun setstate(state: Pair<ByteArray, Int>) {
        buffer = state.first
    }
}

public interface PyStreamWriter

public interface PyStreamReader

public class PyCodecInfo(
    public val name: String,
    public val encode: (String, String) -> Pair<Any?, Any?>,
    public val decode: (ByteArray, String) -> Pair<Any?, Any?>,
    public val incrementalencoder: ((String) -> PyBufferedIncrementalEncoder)? = null,
    public val incrementaldecoder: ((String) -> PyBufferedIncrementalDecoder)? = null,
    public val streamwriter: (() -> PyStreamWriter)? = null,
    public val streamreader: (() -> PyStreamReader)? = null,
)

public object PyCodecs {
    private val searchFunctions: MutableList<(String) -> PyCodecInfo?> = mutableListOf()

    public fun register(searchFunction: (String) -> PyCodecInfo?) {
        searchFunctions.add(searchFunction)
    }

    public fun lookup(encoding: String): PyCodecInfo? {
        val candidates =
            linkedSetOf(
                encoding,
                encoding.lowercase(),
                encoding.lowercase().replace('-', '_'),
                encoding.lowercase().replace('_', '-'),
            )
        for (candidate in candidates) {
            for (fn in searchFunctions) {
                val info = fn(candidate)
                if (info != null) {
                    return info
                }
            }
        }
        return null
    }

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
