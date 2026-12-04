package io.github.kotlinmania.kmpy.lang

public class PyValidationException(
    message: String,
) : IllegalArgumentException(message)

public interface PyValueEnum<T> {
    public val value: T
}

public interface PyModelDumpable {
    public fun modelDump(
        byAlias: Boolean = true,
        excludeNone: Boolean = false,
    ): Map<String, Any?>

    public fun modelDumpJson(
        byAlias: Boolean = true,
        excludeNone: Boolean = false,
    ): String = PyJson.dumps(modelDump(byAlias = byAlias, excludeNone = excludeNone))
}

public fun pyAliasName(rawName: String): String =
    when {
        rawName.startsWith("at_") -> "@${rawName.substring(3)}"
        rawName == "from_" -> "from"
        rawName == "ms_teams" -> "msteams"
        rawName == "choices_data" -> "choices.data"
        else -> pyToCamel(rawName)
    }

public fun pyDumpValue(
    value: Any?,
    byAlias: Boolean,
    excludeNone: Boolean,
): Any? =
    when (value) {
        null -> null
        is PyModelDumpable -> value.modelDump(byAlias = byAlias, excludeNone = excludeNone)
        is PyValueEnum<*> -> value.value
        is List<*> -> value.map { pyDumpValue(it, byAlias, excludeNone) }
        is Map<*, *> -> value.entries.associate { (k, v) -> k to pyDumpValue(v, byAlias, excludeNone) }
        else -> value
    }

public fun pyPutDump(
    target: MutableMap<String, Any?>,
    key: String,
    rawValue: Any?,
    byAlias: Boolean,
    excludeNone: Boolean,
) {
    if (!excludeNone || rawValue != null) {
        target[key] = pyDumpValue(rawValue, byAlias, excludeNone)
    }
}

public data class PyAliasChoices(
    public val choices: List<String>,
)

public fun pyToPascal(name: String): String =
    name
        .split('_')
        .filter { it.isNotEmpty() }
        .joinToString("") { part -> part.replaceFirstChar(Char::uppercaseChar) }

public fun pyLookupField(
    data: Map<String, Any?>,
    rawName: String,
    aliasName: String = pyAliasName(rawName),
): Pair<Boolean, Any?> =
    when {
        aliasName in data -> true to data[aliasName]
        rawName in data -> true to data[rawName]
        else -> false to null
    }

public fun pyLookupFieldAliases(
    data: Map<String, Any?>,
    rawName: String,
    aliases: List<String>,
): Pair<Boolean, Any?> {
    for (alias in aliases) {
        if (alias in data) {
            return true to data[alias]
        }
    }
    if (rawName in data) {
        return true to data[rawName]
    }
    return false to null
}

public fun pyRequireString(
    raw: Any?,
    field: String,
): String =
    raw as? String
        ?: throw PyValidationException("Field '$field' expected String, got ${raw?.let { it::class.simpleName } ?: "null"}")

public fun pyOptionalString(
    raw: Any?,
    field: String,
): String? = if (raw == null) null else pyRequireString(raw, field)

private fun isExactInt32(value: Double): Boolean =
    value.isFinite() &&
        value >= Int.MIN_VALUE.toDouble() &&
        value <= Int.MAX_VALUE.toDouble() &&
        value == value.toInt().toDouble()

public fun pyRequireInt(
    raw: Any?,
    field: String,
): Int =
    when (raw) {
        is Int -> {
            // Kotlin/JS treats floating-point numbers as `Int` in `is Int` checks.
            val asDouble = raw.toDouble()
            if (!isExactInt32(asDouble)) {
                throw PyValidationException("Field '$field' expected Int, got $raw")
            }
            asDouble.toInt()
        }
        is Long -> raw.toInt()
        else -> throw PyValidationException("Field '$field' expected Int, got ${raw?.let { it::class.simpleName } ?: "null"}")
    }

public fun pyOptionalInt(
    raw: Any?,
    field: String,
): Int? = if (raw == null) null else pyRequireInt(raw, field)

public fun pyRequireBool(
    raw: Any?,
    field: String,
): Boolean =
    raw as? Boolean
        ?: throw PyValidationException("Field '$field' expected Boolean, got ${raw?.let { it::class.simpleName } ?: "null"}")

public fun pyOptionalBool(
    raw: Any?,
    field: String,
): Boolean? = if (raw == null) null else pyRequireBool(raw, field)

public fun pyRequireDouble(
    raw: Any?,
    field: String,
): Double =
    when (raw) {
        is Double -> raw
        is Float -> raw.toDouble()
        is Int -> raw.toDouble()
        is Long -> raw.toDouble()
        else -> throw PyValidationException("Field '$field' expected Double, got ${raw?.let { it::class.simpleName } ?: "null"}")
    }

public fun pyOptionalDouble(
    raw: Any?,
    field: String,
): Double? = if (raw == null) null else pyRequireDouble(raw, field)

public fun pyRequireMap(
    raw: Any?,
    field: String,
): Map<String, Any?> {
    val map =
        raw as? Map<*, *>
            ?: throw PyValidationException("Field '$field' expected Map, got ${raw?.let { it::class.simpleName } ?: "null"}")
    val out = LinkedHashMap<String, Any?>()
    for ((k, v) in map) {
        val key =
            k as? String
                ?: throw PyValidationException("Field '$field' expected String map key, got ${k?.let { it::class.simpleName } ?: "null"}")
        out[key] = v
    }
    return out
}

public fun pyOptionalMap(
    raw: Any?,
    field: String,
): Map<String, Any?>? = if (raw == null) null else pyRequireMap(raw, field)

public fun pyTruth(value: Any?): Boolean =
    when (value) {
        null -> false
        is Boolean -> value
        is Int -> value != 0
        is Long -> value != 0L
        is Double -> value != 0.0
        is Float -> value != 0.0f
        is String -> value.isNotEmpty()
        is ByteArray -> value.isNotEmpty()
        is Collection<*> -> value.isNotEmpty()
        is Map<*, *> -> value.isNotEmpty()
        else -> true
    }

private const val UNSIGNED_BYTE_MASK: Int = 0xFF

public fun pyAsIterable(value: Any?): Iterable<Any?> =
    when (value) {
        is Iterable<*> -> value
        is ByteArray -> value.map { it.toInt() and UNSIGNED_BYTE_MASK }
        is String -> value.map { it.toString() }
        is Map<*, *> -> value.keys
        else -> throw IllegalArgumentException("Object is not iterable: $value")
    }

public fun pyRequireList(
    raw: Any?,
    field: String,
): List<Any?> {
    val list =
        raw as? List<*>
            ?: throw PyValidationException("Field '$field' expected List, got ${raw?.let { it::class.simpleName } ?: "null"}")
    return list.toList()
}

public fun pyOptionalList(
    raw: Any?,
    field: String,
): List<Any?>? = if (raw == null) null else pyRequireList(raw, field)

public fun <E : PyValueEnum<*>> pyRequireEnum(
    entries: List<E>,
    raw: Any?,
    field: String,
    typeName: String,
): E {
    for (entry in entries) {
        if (raw == entry || raw == entry.value) {
            return entry
        }
    }
    throw PyValidationException("Field '$field' expected $typeName, got $raw")
}

public fun <E : PyValueEnum<*>> pyOptionalEnum(
    entries: List<E>,
    raw: Any?,
    field: String,
    typeName: String,
): E? = if (raw == null) null else pyRequireEnum(entries, raw, field, typeName)

public fun <E : PyValueEnum<*>> pyRequireEnumOrString(
    entries: List<E>,
    raw: Any?,
    field: String,
    typeName: String,
): Any {
    for (entry in entries) {
        if (raw == entry || raw == entry.value) {
            return entry
        }
    }
    return raw as? String
        ?: throw PyValidationException("Field '$field' expected $typeName or String, got $raw")
}

public fun <E : PyValueEnum<*>> pyOptionalEnumOrString(
    entries: List<E>,
    raw: Any?,
    field: String,
    typeName: String,
): Any? = if (raw == null) null else pyRequireEnumOrString(entries, raw, field, typeName)

public inline fun <reified T : Any> pyRequireModel(
    raw: Any?,
    field: String,
    typeName: String,
    validator: (Map<String, Any?>) -> T,
): T {
    if (raw is Map<*, *>) {
        return validator(pyRequireMap(raw, field))
    }
    return raw as? T
        ?: throw PyValidationException("Field '$field' expected $typeName, got ${raw?.let { it::class.simpleName } ?: "null"}")
}

public inline fun <reified T : Any> pyOptionalModel(
    raw: Any?,
    field: String,
    typeName: String,
    validator: (Map<String, Any?>) -> T,
): T? = if (raw == null) null else pyRequireModel(raw, field, typeName, validator)

public fun pyRequireLiteralString(
    raw: Any?,
    field: String,
    allowed: List<String>,
): String {
    val value = pyRequireString(raw, field)
    if (value !in allowed) {
        throw PyValidationException("Field '$field' expected one of $allowed, got '$value'")
    }
    return value
}

public fun pyOptionalLiteralString(
    raw: Any?,
    field: String,
    allowed: List<String>,
): String? = if (raw == null) null else pyRequireLiteralString(raw, field, allowed)

public inline fun <reified A : Any, reified B : Any> pyRequireModelUnion2(
    raw: Any?,
    field: String,
    typeName: String,
    validateA: (Map<String, Any?>) -> A,
    validateB: (Map<String, Any?>) -> B,
): Any {
    if (raw is Map<*, *>) {
        val map = pyRequireMap(raw, field)
        return try {
            validateA(map)
        } catch (firstFailure: PyValidationException) {
            try {
                validateB(map)
            } catch (secondFailure: PyValidationException) {
                throw PyValidationException(
                    "Field '$field' expected $typeName: ${firstFailure.message}; ${secondFailure.message}",
                )
            }
        }
    }
    return when (raw) {
        is A -> raw
        is B -> raw
        else ->
            throw PyValidationException(
                "Field '$field' expected $typeName, got ${raw?.let { it::class.simpleName } ?: "null"}",
            )
    }
}

public inline fun <reified A : Any, reified B : Any> pyOptionalModelUnion2(
    raw: Any?,
    field: String,
    typeName: String,
    validateA: (Map<String, Any?>) -> A,
    validateB: (Map<String, Any?>) -> B,
): Any? = if (raw == null) null else pyRequireModelUnion2(raw, field, typeName, validateA, validateB)

public inline fun <reified M : Any> pyRequireModelOrScalar(
    raw: Any?,
    field: String,
    validator: (Map<String, Any?>) -> M,
): Any {
    if (raw is Map<*, *>) {
        return validator(pyRequireMap(raw, field))
    }
    return raw ?: throw PyValidationException("Field '$field' cannot be null")
}

public inline fun <reified M : Any> pyOptionalModelOrScalar(
    raw: Any?,
    field: String,
    validator: (Map<String, Any?>) -> M,
): Any? = if (raw == null) null else pyRequireModelOrScalar(raw, field, validator)

public inline fun <reified M : Any> pyRequireModelOrMap(
    raw: Any?,
    field: String,
    validator: (Map<String, Any?>) -> M,
): Any {
    if (raw is Map<*, *>) {
        val map = pyRequireMap(raw, field)
        return try {
            validator(map)
        } catch (_: PyValidationException) {
            map
        }
    }
    return raw ?: throw PyValidationException("Field '$field' cannot be null")
}

public inline fun <reified M : Any> pyOptionalModelOrMap(
    raw: Any?,
    field: String,
    validator: (Map<String, Any?>) -> M,
): Any? = if (raw == null) null else pyRequireModelOrMap(raw, field, validator)
