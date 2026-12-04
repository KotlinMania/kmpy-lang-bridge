package io.github.kotlinmania.kmpy.lang

public open class PyKeyError(
    message: String? = null,
) : RuntimeException(message)

/**
 * Python ``collections.abc.MutableMapping[str, Any]`` analog that deliberately does
 * not implement ``kotlin.collections.MutableMap`` so Swift Export bridges it without
 * triggering static-link ``MutableSet`` collisions.
 */
public abstract class PyStringMutableMapping {
    public abstract operator fun get(key: String): Any?

    public abstract operator fun set(
        key: String,
        value: Any?,
    )

    public abstract fun delItem(key: String)

    public abstract operator fun iterator(): Iterator<String>

    public abstract val size: Int

    public open operator fun contains(key: String): Boolean =
        try {
            get(key)
            true
        } catch (_: PyKeyError) {
            false
        } catch (_: NoSuchElementException) {
            false
        }

    public fun getOrDefault(
        key: String,
        default: Any? = null,
    ): Any? =
        try {
            get(key)
        } catch (_: PyKeyError) {
            default
        } catch (_: NoSuchElementException) {
            default
        }

    public fun pop(key: String): Any? {
        val value = get(key)
        delItem(key)
        return value
    }

    public fun pop(
        key: String,
        default: Any?,
    ): Any? =
        try {
            val value = get(key)
            delItem(key)
            value
        } catch (_: PyKeyError) {
            default
        } catch (_: NoSuchElementException) {
            default
        }

    public fun clear() {
        for (key in keys()) {
            delItem(key)
        }
    }

    public fun update(other: Map<String, Any?>) {
        for ((k, v) in other) {
            set(k, v)
        }
    }

    public fun update(other: PyStringMutableMapping) {
        for (k in other.keys()) {
            set(k, other[k])
        }
    }

    public fun setdefault(
        key: String,
        default: Any? = null,
    ): Any? =
        try {
            get(key)
        } catch (_: PyKeyError) {
            set(key, default)
            default
        } catch (_: NoSuchElementException) {
            set(key, default)
            default
        }

    public fun keys(): List<String> {
        val out = mutableListOf<String>()
        val it = iterator()
        while (it.hasNext()) {
            out += it.next()
        }
        return out
    }

    public fun values(): List<Any?> = keys().map { get(it) }

    public fun items(): List<List<Any?>> = keys().map { listOf(it, get(it)) }

    public fun toMap(): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for (k in keys()) {
            out[k] = get(k)
        }
        return out
    }

    override fun equals(other: Any?): Boolean =
        when {
            other === this -> true
            other is PyStringMutableMapping -> toMap() == other.toMap()
            other is Map<*, *> -> toMap() == other
            else -> false
        }

    override fun hashCode(): Int = toMap().hashCode()
}
