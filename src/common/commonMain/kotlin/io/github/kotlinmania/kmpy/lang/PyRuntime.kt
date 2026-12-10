package io.github.kotlinmania.kmpy.lang

import kotlin.reflect.KClass

public class PyEnviron {
    private val overrides: MutableMap<String, String?> = LinkedHashMap()
    private var platformReader: ((String) -> String?)? = null

    public fun get(
        key: String,
        default: String? = null,
    ): String? {
        if (key in overrides) {
            return overrides[key] ?: default
        }
        return platformReader?.invoke(key) ?: default
    }

    public operator fun set(
        key: String,
        value: String,
    ) {
        overrides[key] = value
    }

    public fun remove(key: String): String? = overrides.remove(key)

    public fun clearOverrides() {
        overrides.clear()
    }

    public fun setPlatformReader(reader: ((String) -> String?)?) {
        platformReader = reader
    }

    public fun <R> withOverride(
        key: String,
        value: String?,
        block: () -> R,
    ): R {
        val hadPrevious = key in overrides
        val previous = overrides[key]
        overrides[key] = value
        return try {
            block()
        } finally {
            if (hadPrevious) {
                overrides[key] = previous
            } else {
                overrides.remove(key)
            }
        }
    }
}

public interface PyFileSystemBackend {
    public fun isFile(path: String): Boolean

    public fun isDir(path: String): Boolean

    public fun listDir(path: String): List<String>
}

public object PyOsPath {
    public fun isfile(path: String): Boolean = PyOs.isFile(path)

    public fun isdir(path: String): Boolean = PyOs.isDir(path)
}

public object PyOs {
    public val environ: PyEnviron = PyEnviron()

    public val path: PyOsPath = PyOsPath

    private var fileSystemBackend: PyFileSystemBackend? = null

    public fun getenv(
        key: String,
        default: String? = null,
    ): String? = environ.get(key, default)

    public fun listdir(path: String): List<String> = fileSystemBackend?.listDir(path).orEmpty()

    internal fun isFile(path: String): Boolean = fileSystemBackend?.isFile(path) ?: false

    internal fun isDir(path: String): Boolean = fileSystemBackend?.isDir(path) ?: false

    public fun registerFileSystemBackend(backend: PyFileSystemBackend?) {
        fileSystemBackend = backend
    }

    public fun <R> withFileSystemBackend(
        backend: PyFileSystemBackend?,
        block: () -> R,
    ): R {
        val previous = fileSystemBackend
        fileSystemBackend = backend
        return try {
            block()
        } finally {
            fileSystemBackend = previous
        }
    }
}

public object PyImportlibMetadata {
    private val versions: MutableMap<String, String> = mutableMapOf()

    public fun version(distributionName: String): String =
        versions[distributionName]
            ?: throw IllegalArgumentException("PackageNotFoundError: No package metadata was found for $distributionName")

    public fun registerVersion(
        distributionName: String,
        version: String,
    ) {
        versions[distributionName] = version
    }
}

public fun pyIsInstanceOfAny(
    error: Throwable,
    types: List<Any>,
): Boolean = types.any { it is KClass<*> && it.isInstance(error) }

public fun pyRepr(value: Any?): String =
    when (value) {
        null -> "None"
        is Boolean -> if (value) "True" else "False"
        is String ->
            buildString {
                append('\'')
                for (ch in value) {
                    when (ch) {
                        '\'' -> append("\\'")
                        '\\' -> append("\\\\")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> append(ch)
                    }
                }
                append('\'')
            }
        is ByteArray -> pyBytesRepr(value)
        is PyByteArray -> "bytearray(${pyBytesRepr(value.toByteArray())})"
        else -> value.toString()
    }

private fun pyBytesRepr(bytes: ByteArray): String {
    val hasSingle = '\''.code.toByte() in bytes
    val hasDouble = '"'.code.toByte() in bytes
    val quote = if (hasSingle && !hasDouble) '"' else '\''
    val hexDigits = "0123456789abcdef"
    return buildString {
        append('b')
        append(quote)
        for (raw in bytes) {
            val b = raw.toInt() and 0xFF
            when {
                b == '\t'.code -> append("\\t")
                b == '\n'.code -> append("\\n")
                b == '\r'.code -> append("\\r")
                b == '\\'.code -> append("\\\\")
                b == quote.code -> {
                    append('\\')
                    append(quote)
                }
                b in 0x20..0x7E -> append(b.toChar())
                else -> {
                    append("\\x")
                    append(hexDigits[b ushr 4])
                    append(hexDigits[b and 0x0F])
                }
            }
        }
        append(quote)
    }
}

public fun <K, V> MutableMap<K, V>.pyPopItem(last: Boolean = true): Pair<K, V> {
    if (isEmpty()) {
        throw NoSuchElementException("dictionary is empty")
    }
    val key = if (last) keys.last() else keys.first()

    @Suppress("UNCHECKED_CAST")
    val value = remove(key) as V
    return key to value
}

public interface PyContextManager<out T> {
    public fun enter(): T

    public fun exit()

    public fun exit(exception: Throwable?): Boolean {
        exit()
        return false
    }
}

@Suppress("TooGenericExceptionCaught")
public inline fun <T, R> PyContextManager<T>.pyUse(block: (T) -> R): R {
    val resource = enter()
    var exited = false
    return try {
        block(resource)
    } catch (t: Throwable) {
        exited = true
        if (exit(t)) {
            @Suppress("UNCHECKED_CAST")
            null as R
        } else {
            throw t
        }
    } finally {
        if (!exited) {
            exit(null)
        }
    }
}

public interface PyValueEnum<T> {
    public val value: T
}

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
        is PyByteArray -> value.isNotEmpty()
        is Collection<*> -> value.isNotEmpty()
        is Map<*, *> -> value.isNotEmpty()
        else -> true
    }

private const val UNSIGNED_BYTE_MASK: Int = 0xFF

public fun pyLen(value: Any?): Int =
    when (value) {
        is String -> pyStrLen(value)
        is ByteArray -> value.size
        is PyByteArray -> value.size
        is Collection<*> -> value.size
        is Map<*, *> -> value.size
        is IntArray -> value.size
        is LongArray -> value.size
        is DoubleArray -> value.size
        else -> {
            val typeName = value?.let { it::class.simpleName } ?: "NoneType"
            throw IllegalArgumentException("object of type '$typeName' has no len()")
        }
    }

public fun pyAsIterable(value: Any?): Iterable<Any?> =
    when (value) {
        is Iterable<*> -> value
        is ByteArray -> value.map { it.toInt() and UNSIGNED_BYTE_MASK }
        is PyByteArray -> value.toByteArray().map { it.toInt() and UNSIGNED_BYTE_MASK }
        is String -> pyStrCodePoints(value)
        is Map<*, *> -> value.keys
        else -> throw IllegalArgumentException("Object is not iterable: $value")
    }

public fun pyAsStringMap(
    raw: Any?,
    name: String,
): Map<String, Any?> {
    val map =
        raw as? Map<*, *>
            ?: throw IllegalArgumentException("Expected mapping for '$name', got ${raw?.let { it::class.simpleName } ?: "null"}")
    val out = LinkedHashMap<String, Any?>()
    for ((k, v) in map) {
        val key =
            k as? String
                ?: throw IllegalArgumentException("Expected String key for '$name', got ${k?.let { it::class.simpleName } ?: "null"}")
        out[key] = v
    }
    return out
}

public fun pyAsList(
    raw: Any?,
    name: String,
): List<Any?> {
    val list =
        raw as? List<*>
            ?: throw IllegalArgumentException("Expected list for '$name', got ${raw?.let { it::class.simpleName } ?: "null"}")
    return list.toList()
}

public fun pyUnpackPair(raw: Any?): Pair<Any?, Any?> =
    when (raw) {
        is Pair<*, *> -> raw
        is List<*> -> {
            require(raw.size == 2) { "Expected 2 values to unpack, got ${raw.size}" }
            raw[0] to raw[1]
        }
        else -> throw IllegalArgumentException("Cannot unpack non-pair/sequence: $raw")
    }

public fun <T> MutableSet<T>.pyPop(): T {
    val iter = iterator()
    if (!iter.hasNext()) {
        throw NoSuchElementException("pop from an empty set")
    }
    val item = iter.next()
    iter.remove()
    return item
}

public fun pyEquals(a: Any?, b: Any?): Boolean =
    when {
        a === b -> true
        a is ByteArray && b is ByteArray -> a.contentEquals(b)
        a is ByteArray && b is PyByteArray -> b.contentEquals(a)
        a is PyByteArray && b is ByteArray -> a.contentEquals(b)
        a is PyByteArray && b is PyByteArray -> a.contentEquals(b)
        a is List<*> && b is List<*> ->
            a.size == b.size && a.indices.all { idx -> pyEquals(a[idx], b[idx]) }
        a is PyBigInt && b is Int -> a.compareToInt(b) == 0
        a is Int && b is PyBigInt -> b.compareToInt(a) == 0
        a is PyBigInt && b is Long -> a.compareToLong(b) == 0
        a is Long && b is PyBigInt -> b.compareToLong(a) == 0
        else -> a == b
    }

public fun <T> pyToList(iter: Iterator<T>): List<T> = iter.asSequence().toList()

public fun <T> pyToList(iter: Iterable<T>): List<T> = iter.toList()

public fun pyRange(stop: Int): List<Int> =
    if (stop <= 0) emptyList() else (0 until stop).toList()

public fun pyRange(start: Int, stop: Int, step: Int = 1): List<Int> {
    require(step != 0) { "range() arg 3 must not be zero" }
    val out = mutableListOf<Int>()
    var cur = start
    if (step > 0) {
        while (cur < stop) {
            out += cur
            cur += step
        }
    } else {
        while (cur > stop) {
            out += cur
            cur += step
        }
    }
    return out
}
