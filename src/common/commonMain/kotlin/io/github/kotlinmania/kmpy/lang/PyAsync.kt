package io.github.kotlinmania.kmpy.lang

public interface PyAwaitable<out T> {
    public suspend fun await(): T
}

public inline fun <reified T> pyAsync(crossinline block: suspend () -> T): PyAwaitable<T> =
    object : PyAwaitable<T> {
        override suspend fun await(): T = block()
    }

public fun pyIsCallable(value: Any?): Boolean = value is Function0<*>

public fun pyCall0(value: Any?): Any? {
    val fn = value as? Function0<*> ?: throw IllegalArgumentException("Object is not callable: $value")
    return fn()
}

public fun pyIsAwaitable(value: Any?): Boolean = value is PyAwaitable<*>

public suspend fun pyAwait(value: Any?): Any? = if (value is PyAwaitable<*>) value.await() else value
