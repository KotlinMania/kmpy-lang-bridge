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
    public abstract fun getItem(key: String): Any?

    public abstract fun setItem(
        key: String,
        value: Any?,
    )

    public operator fun get(key: String): Any? = getItem(key)

    public operator fun set(
        key: String,
        value: Any?,
    ) {
        setItem(key, value)
    }

    public abstract fun delItem(key: String)

    public abstract operator fun iterator(): Iterator<String>

    public abstract val size: Int

    public open operator fun contains(key: String): Boolean =
        try {
            getItem(key)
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
            getItem(key)
        } catch (_: PyKeyError) {
            default
        } catch (_: NoSuchElementException) {
            default
        }

    public fun pop(key: String): Any? {
        val value = getItem(key)
        delItem(key)
        return value
    }

    public fun pop(
        key: String,
        default: Any?,
    ): Any? =
        try {
            val value = getItem(key)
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
            setItem(k, v)
        }
    }

    public fun update(other: PyStringMutableMapping) {
        for (k in other.keys()) {
            setItem(k, other.getItem(k))
        }
    }

    public fun setdefault(
        key: String,
        default: Any? = null,
    ): Any? =
        try {
            getItem(key)
        } catch (_: PyKeyError) {
            setItem(key, default)
            default
        } catch (_: NoSuchElementException) {
            setItem(key, default)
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

    public fun values(): List<Any?> = keys().map { getItem(it) }

    public fun items(): List<List<Any?>> = keys().map { listOf(it, getItem(it)) }

    public fun toMap(): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for (k in keys()) {
            out[k] = getItem(k)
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

public open class PyMapMutableMapping : PyStringMutableMapping() {
    private val backing: LinkedHashMap<String, Any?> = linkedMapOf()

    override fun getItem(key: String): Any? {
        if (!backing.containsKey(key)) {
            throw PyKeyError("KeyError: '$key'")
        }
        return backing[key]
    }

    override fun setItem(
        key: String,
        value: Any?,
    ) {
        backing[key] = value
    }

    override fun delItem(key: String) {
        if (!backing.containsKey(key)) {
            throw PyKeyError("KeyError: '$key'")
        }
        backing.remove(key)
    }

    override fun iterator(): Iterator<String> = backing.keys.toList().iterator()

    override val size: Int
        get() = backing.size

    override fun contains(key: String): Boolean = backing.containsKey(key)
}
