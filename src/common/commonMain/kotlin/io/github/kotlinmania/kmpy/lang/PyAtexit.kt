package io.github.kotlinmania.kmpy.lang

public object PyAtexit {
    private val exitHandlers: MutableList<() -> Unit> = mutableListOf()

    public fun register(func: () -> Unit) {
        exitHandlers.add(func)
    }

    public fun unregister(func: () -> Unit) {
        exitHandlers.removeAll { it == func }
    }

    public fun runExitFuncs() {
        val pending = exitHandlers.toList()
        exitHandlers.clear()
        for (idx in pending.indices.reversed()) {
            pending[idx].invoke()
        }
    }
}
