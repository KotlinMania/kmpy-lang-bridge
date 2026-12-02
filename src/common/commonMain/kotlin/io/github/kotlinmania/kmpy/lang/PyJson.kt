package io.github.kotlinmania.kmpy.lang

public object PyJson {
    public fun detectEncoding(data: ByteArray): String {
        val len = data.size
        if (len >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte()) {
            return "utf-8-sig"
        }
        val b0 = if (len > 0) data[0].toInt() and 0xFF else -1
        val b1 = if (len > 1) data[1].toInt() and 0xFF else -1
        val b2 = if (len > 2) data[2].toInt() and 0xFF else -1
        val b3 = if (len > 3) data[3].toInt() and 0xFF else -1
        if (len >= 4) {
            if (b0 == 0x00 && b1 == 0x00 && b2 == 0xFE && b3 == 0xFF) return "utf-32"
            if (b0 == 0xFF && b1 == 0xFE && b2 == 0x00 && b3 == 0x00) return "utf-32"
        }
        if (len >= 2) {
            if ((b0 == 0xFE && b1 == 0xFF) || (b0 == 0xFF && b1 == 0xFE)) return "utf-16"
        }
        if (len >= 4) {
            if (b0 == 0 && b1 == 0 && b2 == 0 && b3 != 0) return "utf-32-be"
            if (b0 == 0 && b1 != 0 && b2 == 0 && b3 != 0) return "utf-16-be"
            if (b0 != 0 && b1 == 0 && b2 == 0 && b3 == 0) return "utf-32-le"
            if (b0 != 0 && b1 == 0 && b2 != 0 && b3 == 0) return "utf-16-le"
        } else if (len == 2) {
            if (b0 == 0 && b1 != 0) return "utf-16-be"
            if (b0 != 0 && b1 == 0) return "utf-16-le"
        }
        return "utf-8"
    }

    public fun loads(
        input: Any?,
        parseInt: ((String) -> Any?)? = null,
    ): Any? =
        when (input) {
            is String -> pyJsonLoads(input, parseInt)
            is ByteArray -> pyJsonLoads(pyBytesDecode(input, detectEncoding(input)), parseInt)
            else -> throw PyJsonDecodeError("Expected JSON String or ByteArray", 0)
        }

    public fun dumps(
        value: Any?,
        sortKeys: Boolean = false,
        compact: Boolean = true,
        separators: Pair<String, String>? = null,
    ): String =
        buildString {
            appendJsonValue(this, value, sortKeys, compact, separators)
        }

    private fun appendJsonValue(
        out: StringBuilder,
        value: Any?,
        sortKeys: Boolean,
        compact: Boolean,
        separators: Pair<String, String>?,
    ) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte -> out.append(value.toString())
            is Double -> {
                when {
                    value.isNaN() -> out.append("NaN")
                    value == Double.POSITIVE_INFINITY -> out.append("Infinity")
                    value == Double.NEGATIVE_INFINITY -> out.append("-Infinity")
                    else -> out.append(value.toString())
                }
            }
            is Float -> {
                when {
                    value.isNaN() -> out.append("NaN")
                    value == Float.POSITIVE_INFINITY -> out.append("Infinity")
                    value == Float.NEGATIVE_INFINITY -> out.append("-Infinity")
                    else -> out.append(value.toString())
                }
            }
            is String -> appendJsonString(out, value)
            is PyValueEnum<*> -> appendJsonValue(out, value.value, sortKeys, compact, separators)
            is PyModelDumpable -> {
                appendJsonValue(
                    out,
                    value.modelDump(byAlias = true, excludeNone = true),
                    sortKeys,
                    compact,
                    separators,
                )
            }
            is Map<*, *> -> {
                val sep = separators?.first ?: if (compact) "," else ", "
                val colon = separators?.second ?: if (compact) ":" else ": "
                val rawEntries =
                    value.entries.map { (k, v) ->
                        k.toString() to v
                    }
                val ordered = if (sortKeys) rawEntries.sortedBy { it.first } else rawEntries
                out.append('{')
                ordered.forEachIndexed { idx, (k, v) ->
                    if (idx > 0) out.append(sep)
                    appendJsonString(out, k)
                    out.append(colon)
                    appendJsonValue(out, v, sortKeys, compact, separators)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                val sep = separators?.first ?: if (compact) "," else ", "
                out.append('[')
                var first = true
                for (item in value) {
                    if (!first) out.append(sep)
                    first = false
                    appendJsonValue(out, item, sortKeys, compact, separators)
                }
                out.append(']')
            }
            is Array<*> -> {
                val sep = separators?.first ?: if (compact) "," else ", "
                out.append('[')
                value.forEachIndexed { idx, item ->
                    if (idx > 0) out.append(sep)
                    appendJsonValue(out, item, sortKeys, compact, separators)
                }
                out.append(']')
            }
            else -> throw IllegalArgumentException("Object of type ${value::class.simpleName} is not JSON serializable")
        }
    }

    private fun appendJsonString(
        out: StringBuilder,
        text: String,
    ) {
        out.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else ->
                    if (ch.code < 0x20) {
                        val hex = ch.code.toString(16).padStart(4, '0')
                        out.append("\\u").append(hex)
                    } else {
                        out.append(ch)
                    }
            }
        }
        out.append('"')
    }
}
