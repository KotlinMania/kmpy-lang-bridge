package io.github.kotlinmania.kmpy.lang

public interface PyNamedObject {
    public val pyName: String
    public val pyQualName: String
        get() = pyName
}

public interface PyDynamicAttrs {
    public fun pyGetAttrOrNull(name: String): Any?
}

public interface PyMutableAttrs : PyDynamicAttrs {
    public fun pySetAttr(
        name: String,
        value: Any?,
    )
}

public interface PyDeletableAttrs : PyMutableAttrs {
    public fun pyDelAttr(name: String)

    public fun pyDir(): List<String> = emptyList()
}

public fun pySetAttr(
    obj: Any?,
    name: String,
    value: Any?,
) {
    when (obj) {
        is PyMutableAttrs -> obj.pySetAttr(name, value)
        else ->
            throw IllegalArgumentException(
                "Object does not support setattr('$name'): ${obj?.let { it::class.simpleName } ?: "null"}",
            )
    }
}

public fun pyDelAttr(
    obj: Any?,
    name: String,
) {
    when (obj) {
        is PyDeletableAttrs -> obj.pyDelAttr(name)
        else ->
            throw IllegalArgumentException(
                "Object does not support delattr('$name'): ${obj?.let { it::class.simpleName } ?: "null"}",
            )
    }
}

public fun pyDir(obj: Any?): List<String> =
    when (obj) {
        is PyDeletableAttrs -> obj.pyDir()
        else -> emptyList()
    }

public open class PyTypeObject(
    public override val pyName: String,
    public var init: (Any?, List<Any?>, Map<String, Any?>) -> Unit = { _, _, _ -> },
) : PyNamedObject

public interface PyVarargCallable {
    public fun call(
        args: List<Any?> = emptyList(),
        kwargs: Map<String, Any?> = emptyMap(),
    ): Any?
}

public interface PyAsyncVarargCallable {
    public suspend fun call(
        args: List<Any?> = emptyList(),
        kwargs: Map<String, Any?> = emptyMap(),
    ): Any?
}

public fun pyGetAttr(
    obj: Any?,
    name: String,
    defaultValue: Any? = null,
): Any? =
    when (obj) {
        is PyBoundCallable ->
            when (name) {
                "__self__" -> obj.pySelf
                "__qualname__" -> obj.pyQualName
                "__name__" -> obj.pyName
                else -> defaultValue
            }
        is PyNamedObject ->
            when (name) {
                "__qualname__" -> obj.pyQualName
                "__name__" -> obj.pyName
                else -> defaultValue
            }
        is PyDynamicAttrs -> obj.pyGetAttrOrNull(name) ?: defaultValue
        is PyHashObject ->
            when (name) {
                "digest_size" -> obj.digestSize
                "name" -> obj.name
                else -> defaultValue
            }
        is PyHashConstructor ->
            when (name) {
                "digest_size" -> obj.digestSize
                "name" -> obj.name
                else -> defaultValue
            }
        else -> defaultValue
    }

public fun pyIsType(obj: Any?): Boolean = obj is PyTypeObject

public fun pyIsCoroutineFunction(obj: Any?): Boolean = obj is PyAsyncVarargCallable

@Suppress("UNCHECKED_CAST")
private fun invokeFunctionVararg(
    fn: Function<*>,
    args: List<Any?>,
): Any? {
    val result =
        when {
            args.isEmpty() && fn is Function0<*> -> fn.invoke()
            args.size == 1 && fn is Function1<*, *> -> (fn as (Any?) -> Any?).invoke(args[0])
            args.size == 2 && fn is Function2<*, *, *> -> (fn as (Any?, Any?) -> Any?).invoke(args[0], args[1])
            args.size == 3 && fn is Function3<*, *, *, *> ->
                (fn as (Any?, Any?, Any?) -> Any?).invoke(args[0], args[1], args[2])
            else -> throw IllegalArgumentException("Expected ${args.size}-arg callable for $fn")
        }
    return if (result === Unit) null else result
}

public fun pyCallVararg(
    obj: Any?,
    args: List<Any?> = emptyList(),
    kwargs: Map<String, Any?> = emptyMap(),
): Any? =
    when (obj) {
        is PyVarargCallable -> obj.call(args, kwargs)
        is Function<*> -> invokeFunctionVararg(obj, args)
        else -> throw IllegalArgumentException("Object is not callable: $obj")
    }

public fun pyAsVarargCallable(obj: Any?): PyVarargCallable? =
    when (obj) {
        null -> null
        is PyVarargCallable -> obj
        is Function<*> ->
            object : PyVarargCallable {
                override fun call(
                    args: List<Any?>,
                    kwargs: Map<String, Any?>,
                ): Any? = invokeFunctionVararg(obj, args)
            }
        else -> throw IllegalArgumentException("Object is not convertible to PyVarargCallable: $obj")
    }

public open class PyWarning(
    message: String? = null,
) : RuntimeException(message)

public open class PyFutureWarning(
    message: String? = null,
) : PyWarning(message)

public open class PyDeprecationWarning(
    message: String? = null,
) : PyWarning(message)

public open class PyUserWarning(
    message: String? = null,
) : PyWarning(message)

public open class PyRecursionError(
    message: String? = null,
) : RuntimeException(message)

public fun pyUnsupportedOptionalAny(symbol: String, args: List<Any?> = emptyList()): Any? =
    throw UnsupportedOperationException("Optional dependency '$symbol' is not available (args=${args.size})")

public fun pyUnsupportedOptionalInt(symbol: String, args: List<Any?> = emptyList()): Int =
    throw UnsupportedOperationException("Optional dependency '$symbol' is not available (args=${args.size})")

public class PyWarningRecord(
    public val warning: PyWarning,
) {
    public val message: String
        get() = warning.message.orEmpty()
}

internal data class PyWarningFilterEntry(
    val action: String,
    val messageRegex: Regex?,
    val categoryMatcher: (PyWarning) -> Boolean,
)

public object PyWarnings {
    private val filters: MutableList<PyWarningFilterEntry> = mutableListOf()
    private val recorders: MutableList<MutableList<PyWarningRecord>?> = mutableListOf()

    public fun warn(warning: PyWarning) {
        val text = warning.message.orEmpty()
        for (entry in filters) {
            if (!entry.categoryMatcher(warning)) continue
            val matchesMessage = entry.messageRegex == null || entry.messageRegex.containsMatchIn(text)
            if (matchesMessage && entry.action == "ignore") {
                return
            }
            if (matchesMessage && entry.action == "always") {
                break
            }
        }
        recorders.lastOrNull()?.add(PyWarningRecord(warning))
    }

    public fun warn(
        message: String,
        category: (String) -> PyWarning = { msg -> PyUserWarning(msg) },
        stacklevel: Int = 1,
    ) {
        if (stacklevel < 0) return
        warn(category(message))
    }

    public fun warn(
        message: String,
        category: Any?,
        stacklevel: Int = 1,
    ) {
        if (stacklevel < 0) return
        val warning =
            when (category) {
                is Function1<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    (category as (String) -> PyWarning)(message)
                }
                is PyWarning -> category
                else -> PyUserWarning(message)
            }
        warn(warning)
    }

    public fun simplefilter(action: String) {
        filters.add(0, PyWarningFilterEntry(action = action, messageRegex = null, categoryMatcher = { true }))
    }

    public fun filterwarnings(
        action: String,
        message: String = "",
        categoryMatcher: (PyWarning) -> Boolean = { true },
    ) {
        val regex = if (message.isEmpty()) null else Regex(message)
        filters.add(0, PyWarningFilterEntry(action = action, messageRegex = regex, categoryMatcher = categoryMatcher))
    }

    public inline fun <reified T : PyWarning> filterwarningsFor(
        action: String,
        message: String = "",
    ) {
        filterwarnings(action = action, message = message, categoryMatcher = { w -> w is T })
    }

    public fun <T> catchWarnings(
        record: Boolean = false,
        block: (List<PyWarningRecord>) -> T,
    ): T {
        val previousFilters = filters.toList()
        val recorded = mutableListOf<PyWarningRecord>()
        recorders.add(if (record) recorded else null)
        return try {
            block(recorded)
        } finally {
            recorders.removeAt(recorders.lastIndex)
            filters.clear()
            filters.addAll(previousFilters)
        }
    }

    public suspend fun <T> catchWarningsSuspend(
        record: Boolean = false,
        block: suspend (List<PyWarningRecord>) -> T,
    ): T {
        val previousFilters = filters.toList()
        val recorded = mutableListOf<PyWarningRecord>()
        recorders.add(if (record) recorded else null)
        return try {
            block(recorded)
        } finally {
            recorders.removeAt(recorders.lastIndex)
            filters.clear()
            filters.addAll(previousFilters)
        }
    }
}
