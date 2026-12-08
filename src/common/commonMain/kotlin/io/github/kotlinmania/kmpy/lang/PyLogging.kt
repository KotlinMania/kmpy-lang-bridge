package io.github.kotlinmania.kmpy.lang

public data class PyLogRecord(
    public val name: String,
    public var levelName: String = "",
    public var msg: Any? = null,
    public val excInfo: Throwable? = null,
    public val level: Int = PyLogging.INFO,
    public val pathname: String = "",
    public val lineno: Int = 0,
    public val args: Any? = null,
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

    public var onRecord: ((PyLogRecord) -> Unit)? = null

    public open fun setLevel(level: Int) {
        this.level = level
    }

    public open fun isEnabledFor(level: Int): Boolean = level >= this.level

    public open fun debug(msg: Any?) {
        logIfEnabled(PyLogging.DEBUG, msg)
    }

    public open fun debug(
        msg: Any?,
        excInfo: Throwable?,
    ) {
        logIfEnabled(PyLogging.DEBUG, msg, excInfo)
    }

    public open fun debug(
        msg: Any?,
        arg1: Any?,
    ) {
        logIfEnabled(PyLogging.DEBUG, msg, arg1)
    }

    public open fun debug(
        msg: Any?,
        arg1: Any?,
        arg2: Any?,
    ) {
        logIfEnabled(PyLogging.DEBUG, msg, arg1, arg2)
    }

    public open fun info(msg: Any?) {
        logIfEnabled(PyLogging.INFO, msg)
    }

    public open fun info(
        msg: Any?,
        excInfo: Throwable?,
    ) {
        logIfEnabled(PyLogging.INFO, msg, excInfo)
    }

    public open fun info(
        msg: Any?,
        arg1: Any?,
    ) {
        logIfEnabled(PyLogging.INFO, msg, arg1)
    }

    public open fun info(
        msg: Any?,
        arg1: Any?,
        arg2: Any?,
    ) {
        logIfEnabled(PyLogging.INFO, msg, arg1, arg2)
    }

    public open fun warning(msg: Any?) {
        logIfEnabled(PyLogging.WARNING, msg)
    }

    public open fun warning(
        msg: Any?,
        excInfo: Throwable?,
    ) {
        logIfEnabled(PyLogging.WARNING, msg, excInfo)
    }

    public open fun warning(
        msg: Any?,
        arg1: Any?,
    ) {
        logIfEnabled(PyLogging.WARNING, msg, arg1)
    }

    public open fun warning(
        msg: Any?,
        arg1: Any?,
        arg2: Any?,
    ) {
        logIfEnabled(PyLogging.WARNING, msg, arg1, arg2)
    }

    public open fun error(msg: Any?) {
        logIfEnabled(PyLogging.ERROR, msg)
    }

    public open fun error(
        msg: Any?,
        excInfo: Throwable?,
    ) {
        logIfEnabled(PyLogging.ERROR, msg, excInfo)
    }

    public open fun error(
        msg: Any?,
        arg1: Any?,
    ) {
        logIfEnabled(PyLogging.ERROR, msg, arg1)
    }

    public open fun error(
        msg: Any?,
        arg1: Any?,
        arg2: Any?,
    ) {
        logIfEnabled(PyLogging.ERROR, msg, arg1, arg2)
    }

    public open fun error(
        msg: Any?,
        arg1: Any?,
        arg2: Any?,
        arg3: Any?,
    ) {
        logIfEnabled(PyLogging.ERROR, msg, arg1, arg2, arg3)
    }

    private fun logIfEnabled(
        threshold: Int,
        msg: Any?,
        arg1: Any? = null,
        arg2: Any? = null,
        arg3: Any? = null,
    ) {
        if (level <= threshold) {
            onRecord?.invoke(
                PyLogRecord(
                    name = name,
                    levelName = PyLogging.getLevelName(threshold),
                    msg = msg,
                    excInfo = arg1 as? Throwable,
                    level = threshold,
                    args = listOfNotNull(arg1, arg2, arg3).takeIf { it.isNotEmpty() },
                ),
            )
        }
    }
}

public object PyLogging {
    public const val DEBUG: Int = 10
    public const val INFO: Int = 20
    public const val WARNING: Int = 30
    public const val ERROR: Int = 40
    public const val CRITICAL: Int = 50

    private val loggers: MutableMap<String, PyLogger> = LinkedHashMap()

    public fun getLogger(name: String): PyLogger = loggers.getOrPut(name) { PyLogger(name) }

    public fun getLevelName(level: Int): String =
        when (level) {
            DEBUG -> "DEBUG"
            INFO -> "INFO"
            WARNING -> "WARNING"
            ERROR -> "ERROR"
            CRITICAL -> "CRITICAL"
            else -> "Level $level"
        }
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
