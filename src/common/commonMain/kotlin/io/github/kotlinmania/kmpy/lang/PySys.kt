package io.github.kotlinmania.kmpy.lang

public class PySystemExit(
    public val code: Int = 0,
    message: String = "SystemExit($code)",
) : RuntimeException(message)

public open class PyTextStream(
    private val tty: Boolean = true,
    private val lines: List<String> = emptyList(),
) : PyTextIO() {
    private var lineCursor: Int = 0
    private var charCursor: Int = 0

    public override fun isatty(): Boolean = tty

    public override fun read(size: Int): String {
        if (lineCursor >= lines.size) return ""
        val sep = if (lines.any { it.endsWith('\n') || it.endsWith('\r') }) "" else "\n"
        val remaining = lines.drop(lineCursor).joinToString(sep)
        val tail = if (charCursor < remaining.length) remaining.substring(charCursor) else ""
        if (size < 0 || size >= tail.length) {
            lineCursor = lines.size
            charCursor = 0
            return tail
        }
        charCursor += size
        return tail.substring(0, size)
    }

    public override fun readline(): String {
        if (lineCursor >= lines.size) return ""
        val line = lines[lineCursor++]
        val out = if (charCursor > 0 && charCursor < line.length) line.substring(charCursor) else if (charCursor >= line.length) "" else line
        charCursor = 0
        return out
    }

    public override fun write(text: String): Int {
        print(text)
        return text.length
    }

    override fun iterator(): Iterator<String> = lines.iterator()
}

public object PySys {
    public var stdin: PyTextStream = PyTextStream()

    public var stderr: PyTextStream = PyTextStream()

    public fun exit(code: Int = 0): Nothing = throw PySystemExit(code)
}
