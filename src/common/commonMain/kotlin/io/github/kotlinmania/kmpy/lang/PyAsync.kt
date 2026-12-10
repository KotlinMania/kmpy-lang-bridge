package io.github.kotlinmania.kmpy.lang

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

private const val MILLIS_PER_SECOND: Double = 1_000.0

public open class PyRuntimeError(
    message: String? = null,
) : RuntimeException(message)

public open class PyTimeoutError(
    message: String? = null,
) : RuntimeException(message)

/** Execute a suspend block bounded by a timeout in seconds, mirroring `asyncio.timeout`. */
public suspend fun <R> pyAsyncWithTimeout(
    seconds: Double?,
    block: suspend () -> R,
): R {
    if (seconds == null) return block()
    if (seconds <= 0.0) {
        throw PyTimeoutError("Timeout")
    }
    val millis = (seconds * MILLIS_PER_SECOND).toLong().coerceAtLeast(1L)
    return try {
        withTimeout(millis) { block() }
    } catch (_: TimeoutCancellationException) {
        throw PyTimeoutError("Timeout after $seconds seconds")
    }
}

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

public fun pyCall0(value: Any?): Any? =
    when (value) {
        is Function0<*> -> value()
        is PyVarargCallable -> value.call(emptyList(), emptyMap())
        else -> throw IllegalArgumentException("Object is not callable: $value")
    }

@Suppress("UNCHECKED_CAST")
public fun pyCall1(
    value: Any?,
    arg: Any?,
): Any? =
    when (value) {
        is PyCallable1 -> value.invoke(arg)
        is Function1<*, *> -> (value as (Any?) -> Any?).invoke(arg)
        is PyVarargCallable -> value.call(listOf(arg), emptyMap())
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

public fun pyIsCoroutine(value: Any?): Boolean = value is PyAwaitable<*>

public fun pyIsGenerator(value: Any?): Boolean = value is Iterator<*>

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

public interface PyAsyncContextManager<out T> {
    public suspend fun enter(): T

    public suspend fun exit(cause: Throwable? = null): Boolean
}

@Suppress("TooGenericExceptionCaught")
public suspend inline fun <T, R> PyAsyncContextManager<T>.pyAsyncUse(block: suspend (T) -> R): R {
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

public class PyAsyncLock : PyAsyncContextManager<Unit> {
    private var isLocked: Boolean = false
    private val waiters: MutableList<Continuation<Unit>> = mutableListOf()

    public fun locked(): Boolean = isLocked

    public suspend fun acquire(): Boolean {
        if (!isLocked) {
            isLocked = true
            return true
        }
        suspendCoroutine { cont ->
            if (!isLocked) {
                isLocked = true
                cont.resume(Unit)
            } else {
                waiters += cont
            }
        }
        return true
    }

    public fun release() {
        if (!isLocked) {
            throw PyRuntimeError("Lock is not acquired")
        }
        if (waiters.isNotEmpty()) {
            val next = waiters.removeAt(0)
            next.resume(Unit)
        } else {
            isLocked = false
        }
    }

    override suspend fun enter() {
        acquire()
    }

    override suspend fun exit(cause: Throwable?): Boolean {
        release()
        return false
    }
}

public interface PyAsyncIterator<out T> {
    public suspend fun anext(): T
}

public interface PyAsyncIterable<out T> {
    public fun aiter(): PyAsyncIterator<T>
}

public interface PyAsyncGenerator<out T> : PyAsyncIterator<T> {
    public suspend fun aclose()
}

public class PyAclosing<out T>(
    private val generator: T,
) : PyAsyncContextManager<T> {
    override suspend fun enter(): T = generator

    override suspend fun exit(cause: Throwable?): Boolean {
        if (generator is PyAsyncGenerator<*>) {
            generator.aclose()
        }
        return false
    }
}

public fun <T> pyAclosing(generator: T): PyAclosing<T> = PyAclosing(generator)

public class PyNullContext<out T>(
    private val enterResult: T,
) : PyContextManager<T> {
    override fun enter(): T = enterResult

    override fun exit() {}
}

public fun <T> pyNullContext(enterResult: T): PyNullContext<T> = PyNullContext(enterResult)

public class PyAsyncNullContext<out T>(
    private val enterResult: T,
) : PyAsyncContextManager<T> {
    override suspend fun enter(): T = enterResult

    override suspend fun exit(cause: Throwable?): Boolean = false
}

public fun <T> pyAsyncNullContext(enterResult: T): PyAsyncNullContext<T> = PyAsyncNullContext(enterResult)
