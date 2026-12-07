package io.github.kotlinmania.kmpy.lang

public class PySystemExit(
    public val code: Int = 0,
    message: String = "SystemExit($code)",
) : RuntimeException(message)

public open class PyTextStream(
    private val tty: Boolean = true,
    private val lines: List<String> = emptyList(),
) : Iterable<String> {
    public open fun isatty(): Boolean = tty

    public open fun write(text: String) {
        print(text)
    }

    override fun iterator(): Iterator<String> = lines.iterator()
}

public object PySys {
    public var stdin: PyTextStream = PyTextStream()

    public var stderr: PyTextStream = PyTextStream()

    public fun exit(code: Int = 0): Nothing = throw PySystemExit(code)
}
