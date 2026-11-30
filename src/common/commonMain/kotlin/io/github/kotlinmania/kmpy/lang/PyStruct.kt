package io.github.kotlinmania.kmpy.lang

/** Binary stream projection for the supported Python IO[bytes].read(size) call. */
public fun interface PyBinaryReader {
    public fun read(size: Int): ByteArray
}

/** Runtime error for the supported Python struct operations. */
public class PyStructError(
    message: String,
) : RuntimeException(message)

/**
 * Portable subset of Python struct: unsigned B/H/I/Q and padding x.
 * Multibyte values require an explicit little-endian (<) or big-endian (> or !) layout.
 * Sizes are limited to what a Kotlin ByteArray can index.
 */
public object PyStruct {
    public fun calcsize(format: String): Int = layout(format).size

    /** Returns an immutable value sequence; Q keeps all 64 unsigned bits. */
    public fun unpack(
        format: String,
        bytes: ByteArray,
    ): List<ULong> {
        val layout = layout(format)
        if (bytes.size != layout.size) throw PyStructError("unpack requires a buffer of ${layout.size} bytes")
        return buildList {
            var offset = 0
            for (field in layout.fields) {
                if (field.padding) {
                    offset += field.count
                } else {
                    repeat(field.count) {
                        var value = 0uL
                        for (index in 0 until field.width) {
                            val shift = 8 * if (layout.littleEndian) index else field.width - index - 1
                            value = value or ((bytes[offset + index].toULong() and 0xFFuL) shl shift)
                        }
                        add(value)
                        offset += field.width
                    }
                }
            }
        }
    }

    private data class Field(
        val width: Int,
        val count: Int,
        val padding: Boolean,
    )

    private data class Layout(
        val size: Int,
        val littleEndian: Boolean,
        val fields: List<Field>,
    )

    private fun layout(format: String): Layout {
        val prefix = format.firstOrNull()?.takeIf { it in "@=<>!" }
        val explicitEndian = prefix == '<' || prefix == '>' || prefix == '!'
        var index = if (prefix == null) 0 else 1
        var size = 0
        val fields = mutableListOf<Field>()
        while (index < format.length) {
            if (format[index] in " \t\n\r\u000B\u000C") {
                index++
                continue
            }
            val first = index
            var count = 0
            while (index < format.length && format[index] in '0'..'9') {
                val digit = format[index++].digitToInt()
                if (count > (Int.MAX_VALUE - digit) / 10) throw PyStructError("struct repeat count exceeds Int range")
                count = count * 10 + digit
            }
            if (index == first) count = 1
            val code = format.getOrNull(index++) ?: throw PyStructError("repeat count given without format specifier")
            val width =
                when (code) {
                    'x', 'B' -> 1
                    'H' -> 2
                    'I' -> 4
                    'Q' -> 8
                    else -> throw PyStructError("unsupported struct format code: $code")
                }
            if (!explicitEndian && width > 1) throw PyStructError("multibyte struct fields require explicit byte order")
            if (count > (Int.MAX_VALUE - size) / width) throw PyStructError("struct size exceeds Int range")
            size += count * width
            fields += Field(width, count, code == 'x')
        }
        return Layout(size, prefix == '<', fields)
    }
}
