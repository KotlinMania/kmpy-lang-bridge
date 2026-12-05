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
