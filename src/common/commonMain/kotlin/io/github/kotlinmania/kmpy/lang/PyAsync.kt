package io.github.kotlinmania.kmpy.lang

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

public open class PyRuntimeError(
    message: String? = null,
) : RuntimeException(message)

public interface PyCallable1 {
    public operator fun invoke(arg: Any?): Any?
}

public interface PyCallable2 {
    public operator fun invoke(
        arg1: Any?,
        arg2: Any?,
    ): Any?
}

public class PyAsyncEvent {
    private var signaled: Boolean = false
    private val waiters: MutableList<Continuation<Unit>> = mutableListOf()

    public fun isSet(): Boolean = signaled

    public fun set() {
        signaled = true
        val pending = waiters.toList()
        waiters.clear()
        for (waiter in pending) {
            waiter.resume(Unit)
        }
    }

    public fun clear() {
        signaled = false
    }

    public suspend fun wait() {
        if (signaled) return
        suspendCoroutine { cont ->
            if (signaled) {
                cont.resume(Unit)
            } else {
                waiters += cont
            }
        }
    }
}

public interface PyAwaitable<out T> {
    public suspend fun await(): T
}

public inline fun <reified T> pyAsync(crossinline block: suspend () -> T): PyAwaitable<T> =
    object : PyAwaitable<T> {
        override suspend fun await(): T = block()
    }

public fun pyIsCallable(value: Any?): Boolean =
    value is Function0<*> ||
        value is Function1<*, *> ||
        value is Function2<*, *, *> ||
        value is PyCallable1 ||
        value is PyCallable2 ||
        value is PyVarargCallable

public fun pyCall0(value: Any?): Any? {
    val fn = value as? Function0<*> ?: throw IllegalArgumentException("Object is not callable: $value")
    return fn()
}

@Suppress("UNCHECKED_CAST")
public fun pyCall1(
    value: Any?,
    arg: Any?,
): Any? =
    when (value) {
        is PyCallable1 -> value.invoke(arg)
        is Function1<*, *> -> (value as (Any?) -> Any?).invoke(arg)
        else -> throw IllegalArgumentException("Object is not 1-arg callable: $value")
    }

@Suppress("UNCHECKED_CAST")
public fun pyCall2(
    value: Any?,
    arg1: Any?,
    arg2: Any?,
): Any? =
    when (value) {
        is PyCallable2 -> value.invoke(arg1, arg2)
        is Function2<*, *, *> -> (value as (Any?, Any?) -> Any?).invoke(arg1, arg2)
        is PyVarargCallable -> value.call(listOf(arg1, arg2), emptyMap())
        else -> throw IllegalArgumentException("Object is not 2-arg callable: $value")
    }

public fun pyIsAwaitable(value: Any?): Boolean = value is PyAwaitable<*>

public suspend fun pyAwait(value: Any?): Any? = if (value is PyAwaitable<*>) value.await() else value

public interface PyEventLoop {
    public fun createTask(awaitable: PyAwaitable<*>)
}

public object PyAsyncio {
    private var runningLoop: PyEventLoop? = null

    public fun getRunningLoop(): PyEventLoop =
        runningLoop ?: throw PyRuntimeError("no running event loop")

    public fun <T> withEventLoop(
        loop: PyEventLoop,
        block: () -> T,
    ): T {
        val previous = runningLoop
        runningLoop = loop
        return try {
            block()
        } finally {
            runningLoop = previous
        }
    }

    @Suppress("TooGenericExceptionCaught")
    public suspend fun gather(
        awaitables: List<PyAwaitable<*>>,
        returnExceptions: Boolean = false,
    ): List<Any?> {
        val results = mutableListOf<Any?>()
        for (item in awaitables) {
            if (returnExceptions) {
                try {
                    results += item.await()
                } catch (t: Throwable) {
                    results += t
                }
            } else {
                results += item.await()
            }
        }
        return results
    }

    public fun run(awaitable: PyAwaitable<*>) {
        var finished = false
        var failure: Throwable? = null
        val runner: suspend () -> Any? = { awaitable.await() }
        runner.startCoroutine(
            object : Continuation<Any?> {
                override val context: CoroutineContext = EmptyCoroutineContext

                override fun resumeWith(result: Result<Any?>) {
                    finished = true
                    failure = result.exceptionOrNull()
                }
            },
        )
        failure?.let { throw it }
        check(finished) { "PyAsyncio.run requires an awaitable that completes without dispatching" }
    }

    public suspend fun sleep(seconds: Double) {
        if (seconds < 0.0) Unit
    }

    public suspend fun sleep(seconds: Int) {
        if (seconds < 0) Unit
    }
}
