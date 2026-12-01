package io.github.kotlinmania.kmpy.lang

public data class PyLogRecord(
    public val name: String,
    public val levelName: String,
    public var msg: Any?,
    public val excInfo: Throwable? = null,
) {
    public fun getMessage(): String = msg?.toString().orEmpty()
}

public open class PyLogFilter {
    public open fun filter(record: PyLogRecord): Boolean = true
}

public open class PyLogFormatter {
    public open fun format(record: PyLogRecord): String = record.getMessage()

    public open fun formatException(excInfo: Throwable?): String = excInfo?.stackTraceToString().orEmpty()
}

public open class PyLogger(
    public val name: String,
    initialLevel: Int = 30,
) {
    public var level: Int = initialLevel
        private set

    public open fun setLevel(level: Int) {
        this.level = level
    }

    public open fun debug(msg: Any?) {
        // Logging level filtering can be observed via subclasses or log sinks.
        if (level <= 10 && msg == null) Unit
    }

    public open fun info(msg: Any?) {
        if (level <= 20 && msg == null) Unit
    }

    public open fun warning(msg: Any?) {
        if (level <= 30 && msg == null) Unit
    }

    public open fun error(msg: Any?) {
        if (level <= 40 && msg == null) Unit
    }
}

public object PyLogging {
    private val loggers: MutableMap<String, PyLogger> = LinkedHashMap()

    public fun getLogger(name: String): PyLogger = loggers.getOrPut(name) { PyLogger(name) }
}

public fun pyJsonDumps(
    value: Any?,
    indent: Int? = null,
): String = formatJsonValue(value, indent, depth = 0)

private fun formatJsonValue(
    value: Any?,
    indent: Int?,
    depth: Int,
): String =
    when (value) {
        null -> "null"
        is Boolean -> value.toString()
        is Number -> value.toString()
        is String -> quoteJsonString(value)
        is Map<*, *> -> formatJsonObject(value, indent, depth)
        is Iterable<*> -> formatJsonArray(value.toList(), indent, depth)
        is Array<*> -> formatJsonArray(value.toList(), indent, depth)
        else -> quoteJsonString(value.toString())
    }

private fun formatJsonObject(
    map: Map<*, *>,
    indent: Int?,
    depth: Int,
): String {
    if (map.isEmpty()) return "{}"
    val separator = if (indent != null) ",\n" + " ".repeat(indent * (depth + 1)) else ", "
    val prefix = if (indent != null) "{\n" + " ".repeat(indent * (depth + 1)) else "{"
    val suffix = if (indent != null) "\n" + " ".repeat(indent * depth) + "}" else "}"
    return map.entries.joinToString(separator = separator, prefix = prefix, postfix = suffix) { (k, v) ->
        val key = quoteJsonString(k?.toString().orEmpty())
        val rendered = formatJsonValue(v, indent, depth + 1)
        "$key: $rendered"
    }
}

private fun formatJsonArray(
    items: List<*>,
    indent: Int?,
    depth: Int,
): String {
    if (items.isEmpty()) return "[]"
    val separator = if (indent != null) ",\n" + " ".repeat(indent * (depth + 1)) else ", "
    val prefix = if (indent != null) "[\n" + " ".repeat(indent * (depth + 1)) else "["
    val suffix = if (indent != null) "\n" + " ".repeat(indent * depth) + "]" else "]"
    return items.joinToString(separator = separator, prefix = prefix, postfix = suffix) { item ->
        formatJsonValue(item, indent, depth + 1)
    }
}

private fun quoteJsonString(text: String): String =
    buildString {
        append('"')
        for (ch in text) {
            when {
                ch == '"' -> append("\\\"")
                ch == '\\' -> append("\\\\")
                ch == '\b' -> append("\\b")
                ch == '\n' -> append("\\n")
                ch == '\r' -> append("\\r")
                ch == '\t' -> append("\\t")
                ch.code < 0x20 -> {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                }
                else -> append(ch)
            }
        }
        append('"')
    }
