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
        default: ((Any?) -> Any?)? = null,
    ): String {
        val active = mutableListOf<Any>()
        return buildString {
            appendJsonValue(this, value, sortKeys, compact, separators, default, active)
        }
    }

    private fun enterActive(
        active: MutableList<Any>,
        container: Any,
    ) {
        if (active.any { it === container }) {
            throw IllegalArgumentException("Circular reference detected")
        }
        active.add(container)
    }

    private fun appendJsonValue(
        out: StringBuilder,
        value: Any?,
        sortKeys: Boolean,
        compact: Boolean,
        separators: Pair<String, String>?,
        default: ((Any?) -> Any?)?,
        active: MutableList<Any>,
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
            is PyValueEnum<*> -> appendJsonValue(out, value.value, sortKeys, compact, separators, default, active)
            is PyStringMutableMapping -> {
                enterActive(active, value)
                try {
                    appendJsonValue(out, value.toMap(), sortKeys, compact, separators, default, active)
                } finally {
                    active.removeAt(active.lastIndex)
                }
            }
            is Map<*, *> -> {
                enterActive(active, value)
                try {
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
                        appendJsonValue(out, v, sortKeys, compact, separators, default, active)
                    }
                    out.append('}')
                } finally {
                    active.removeAt(active.lastIndex)
                }
            }
            is Iterable<*> -> {
                enterActive(active, value)
                try {
                    val sep = separators?.first ?: if (compact) "," else ", "
                    out.append('[')
                    var first = true
                    for (item in value) {
                        if (!first) out.append(sep)
                        first = false
                        appendJsonValue(out, item, sortKeys, compact, separators, default, active)
                    }
                    out.append(']')
                } finally {
                    active.removeAt(active.lastIndex)
                }
            }
            is Array<*> -> {
                enterActive(active, value)
                try {
                    val sep = separators?.first ?: if (compact) "," else ", "
                    out.append('[')
                    value.forEachIndexed { idx, item ->
                        if (idx > 0) out.append(sep)
                        appendJsonValue(out, item, sortKeys, compact, separators, default, active)
                    }
                    out.append(']')
                } finally {
                    active.removeAt(active.lastIndex)
                }
            }
            else -> {
                if (default != null) {
                    val converted = default(value)
                    if (converted === value) {
                        throw IllegalArgumentException("Object of type ${value::class.simpleName} is not JSON serializable")
                    }
                    appendJsonValue(out, converted, sortKeys, compact, separators, default, active)
                } else {
                    throw IllegalArgumentException("Object of type ${value::class.simpleName} is not JSON serializable")
                }
            }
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

public class PyJsonDecodeError(
    message: String,
    public val pos: Int,
) : IllegalArgumentException(message)

public fun pyJsonLoads(
    text: String,
    parseInt: ((String) -> Any?)? = null,
): Any? = JsonDecoder(text, parseInt).parseRoot()

private class JsonDecoder(
    private val src: String,
    private val parseInt: ((String) -> Any?)?,
) {
    private var index: Int = 0

    fun parseRoot(): Any? {
        skipWs()
        if (index >= src.length) {
            throw PyJsonDecodeError("Expecting value", 0)
        }
        val value = parseValue()
        skipWs()
        if (index < src.length) {
            throw PyJsonDecodeError("Extra data at position $index", index)
        }
        return value
    }

    private fun skipWs() {
        while (index < src.length) {
            val ch = src[index]
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n') {
                index++
            } else {
                break
            }
        }
    }

    private sealed interface JsonContainer {
        class Arr(
            val items: ArrayList<Any?> = ArrayList(),
        ) : JsonContainer

        class Obj(
            val map: LinkedHashMap<String, Any?> = LinkedHashMap(),
            var pendingKey: String = "",
        ) : JsonContainer
    }

    private fun readObjectKeyAndColon(obj: JsonContainer.Obj) {
        skipWs()
        if (index >= src.length || src[index] != '"') {
            throw PyJsonDecodeError("Expected property name at $index", index)
        }
        obj.pendingKey = parseString()
        skipWs()
        if (index >= src.length || src[index] != ':') {
            throw PyJsonDecodeError("Expected ':' at $index", index)
        }
        index++
    }

    private fun parseValue(): Any? {
        val stack = ArrayList<JsonContainer>()
        while (true) {
            skipWs()
            if (index >= src.length) {
                throw PyJsonDecodeError("Unexpected end of JSON at $index", index)
            }
            var completedValue: Any?
            when (src[index]) {
                '{' -> {
                    index++
                    skipWs()
                    if (index < src.length && src[index] == '}') {
                        index++
                        completedValue = LinkedHashMap<String, Any?>()
                    } else {
                        val obj = JsonContainer.Obj()
                        readObjectKeyAndColon(obj)
                        stack.add(obj)
                        continue
                    }
                }
                '[' -> {
                    index++
                    skipWs()
                    if (index < src.length && src[index] == ']') {
                        index++
                        completedValue = ArrayList<Any?>()
                    } else {
                        stack.add(JsonContainer.Arr())
                        continue
                    }
                }
                '"' -> completedValue = parseString()
                't' -> completedValue = parseLiteral("true", true)
                'f' -> completedValue = parseLiteral("false", false)
                'n' -> completedValue = parseLiteral("null", null)
                'I' -> completedValue = parseLiteral("Infinity", Double.POSITIVE_INFINITY)
                'N' -> completedValue = parseLiteral("NaN", Double.NaN)
                '-' ->
                    completedValue =
                        if (src.startsWith("-Infinity", index)) {
                            parseLiteral("-Infinity", Double.NEGATIVE_INFINITY)
                        } else {
                            parseNumber()
                        }
                else -> completedValue = parseNumber()
            }
            var needNextValue = false
            while (stack.isNotEmpty()) {
                val top = stack.last()
                when (top) {
                    is JsonContainer.Arr -> {
                        top.items += completedValue
                        skipWs()
                        if (index >= src.length) {
                            throw PyJsonDecodeError("Unterminated array at $index", index)
                        }
                        when (src[index]) {
                            ',' -> {
                                index++
                                needNextValue = true
                                break
                            }
                            ']' -> {
                                index++
                                completedValue = top.items
                                stack.removeAt(stack.lastIndex)
                            }
                            else -> throw PyJsonDecodeError("Expected ',' or ']' at $index", index)
                        }
                    }
                    is JsonContainer.Obj -> {
                        top.map[top.pendingKey] = completedValue
                        skipWs()
                        if (index >= src.length) {
                            throw PyJsonDecodeError("Unterminated object at $index", index)
                        }
                        when (src[index]) {
                            ',' -> {
                                index++
                                readObjectKeyAndColon(top)
                                needNextValue = true
                                break
                            }
                            '}' -> {
                                index++
                                completedValue = top.map
                                stack.removeAt(stack.lastIndex)
                            }
                            else -> throw PyJsonDecodeError("Expected ',' or '}' at $index", index)
                        }
                    }
                }
            }
            if (!needNextValue) {
                return completedValue
            }
        }
    }

    private fun parseLiteral(
        literal: String,
        value: Any?,
    ): Any? {
        if (!src.startsWith(literal, index)) {
            throw PyJsonDecodeError("Invalid literal at $index", index)
        }
        index += literal.length
        return value
    }

    private fun parseString(): String {
        index++
        val sb = StringBuilder()
        while (index < src.length) {
            val ch = src[index++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> sb.append(parseEscape())
                else -> {
                    if (ch.code < 0x20) {
                        throw PyJsonDecodeError("Control char in string at ${index - 1}", index - 1)
                    }
                    sb.append(ch)
                }
            }
        }
        throw PyJsonDecodeError("Unterminated string at $index", index)
    }

    private fun parseEscape(): Char {
        if (index >= src.length) {
            throw PyJsonDecodeError("Unterminated escape at $index", index)
        }
        return when (val esc = src[index++]) {
            '"' -> '"'
            '\\' -> '\\'
            '/' -> '/'
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> parseUnicodeEscape()
            else -> throw PyJsonDecodeError("Invalid escape '\\$esc' at ${index - 1}", index - 1)
        }
    }

    private fun parseUnicodeEscape(): Char {
        if (index + 4 > src.length) {
            throw PyJsonDecodeError("Incomplete unicode escape at $index", index)
        }
        val hex = src.substring(index, index + 4)
        index += 4
        return hex.toIntOrNull(16)?.toChar()
            ?: throw PyJsonDecodeError("Invalid unicode escape '\\u$hex' at ${index - 4}", index - 4)
    }

    private fun parseNumber(): Any {
        val start = index
        if (src[index] == '-') index++
        val intStart = index
        while (index < src.length && src[index] in '0'..'9') index++
        if (index == intStart) {
            throw PyJsonDecodeError("Invalid number at $start", start)
        }
        var isFloat = false
        if (index < src.length && src[index] == '.') {
            isFloat = true
            index++
            val fracStart = index
            while (index < src.length && src[index] in '0'..'9') index++
            if (index == fracStart) {
                throw PyJsonDecodeError("Invalid fraction at $start", start)
            }
        }
        if (index < src.length && (src[index] == 'e' || src[index] == 'E')) {
            isFloat = true
            index++
            if (index < src.length && (src[index] == '+' || src[index] == '-')) index++
            val expStart = index
            while (index < src.length && src[index] in '0'..'9') index++
            if (index == expStart) {
                throw PyJsonDecodeError("Invalid exponent at $start", start)
            }
        }
        val raw = src.substring(start, index)
        return if (isFloat) {
            raw.toDoubleOrNull() ?: throw PyJsonDecodeError("Invalid double at $start", start)
        } else if (parseInt != null) {
            parseInt.invoke(raw) ?: 0L
        } else {
            raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: throw PyJsonDecodeError("Invalid integer at $start", start)
        }
    }
}
