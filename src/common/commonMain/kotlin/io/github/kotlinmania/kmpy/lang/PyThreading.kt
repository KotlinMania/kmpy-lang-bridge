package io.github.kotlinmania.kmpy.lang

public class PyLock : PyContextManager<Unit> {
    private var isLocked: Boolean = false

    public fun locked(): Boolean = isLocked

    public fun acquire(blocking: Boolean = true): Boolean {
        if (!isLocked) {
            isLocked = true
            return true
        }
        if (!blocking) {
            return false
        }
        throw PyRuntimeError("Deadlock: lock already acquired on current thread")
    }

    public fun release() {
        if (!isLocked) {
            throw PyRuntimeError("release unlocked lock")
        }
        isLocked = false
    }

    override fun enter() {
        acquire()
    }

    override fun exit() {
        release()
    }

    override fun exit(exception: Throwable?): Boolean {
        release()
        return false
    }
}

public class PyRLock : PyContextManager<Unit> {
    private var depth: Int = 0

    public fun locked(): Boolean = depth > 0

    public fun acquire(blocking: Boolean = true): Boolean {
        if (!blocking && depth < 0) {
            return false
        }
        depth += 1
        return true
    }

    public fun release() {
        if (depth <= 0) {
            throw PyRuntimeError("cannot release un-acquired lock")
        }
        depth -= 1
    }

    override fun enter() {
        acquire()
    }

    override fun exit() {
        release()
    }

    override fun exit(exception: Throwable?): Boolean {
        release()
        return false
    }
}

public class PyEvent {
    private var flag: Boolean = false

    public fun isSet(): Boolean = flag

    public fun set() {
        flag = true
    }

    public fun clear() {
        flag = false
    }

    public fun wait(timeout: Double? = null): Boolean {
        if (flag) {
            return true
        }
        if (timeout != null && timeout <= 0.0) {
            return false
        }
        return flag
    }
}

public class PySemaphore(
    value: Int = 1,
) : PyContextManager<Unit> {
    private var count: Int = value

    init {
        if (value < 0) {
            throw IllegalArgumentException("semaphore initial value must be >= 0")
        }
    }

    public fun acquire(
        blocking: Boolean = true,
        timeout: Double? = null,
    ): Boolean {
        if (count > 0) {
            count -= 1
            return true
        }
        if (!blocking || timeout != null) {
            return false
        }
        throw PyRuntimeError("Deadlock: semaphore count exhausted on current thread")
    }

    public fun release(n: Int = 1) {
        if (n < 1) {
            throw IllegalArgumentException("n must be one or more")
        }
        count += n
    }

    override fun enter() {
        acquire()
    }

    override fun exit() {
        release()
    }

    override fun exit(exception: Throwable?): Boolean {
        release()
        return false
    }
}
