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
        val out =
            if (charCursor > 0 && charCursor < line.length) {
                line.substring(charCursor)
            } else if (charCursor >= line.length) {
                ""
            } else {
                line
            }
        charCursor = 0
        return out
    }

    public override fun write(text: String): Int {
        print(text)
        return text.length
    }

    override fun iterator(): Iterator<String> = lines.iterator()
}

public open class PyModuleType(
    public override val pyName: String,
) : PyNamedObject,
    PyDeletableAttrs {
    public val kmDict: PyMapMutableMapping = PyMapMutableMapping()

    override fun pyGetAttrOrNull(name: String): Any? =
        if (name == "__name__") {
            pyName
        } else if (name in kmDict) {
            kmDict.getItem(name)
        } else {
            null
        }

    override fun pySetAttr(
        name: String,
        value: Any?,
    ) {
        kmDict.setItem(name, value)
    }

    override fun pyDelAttr(name: String) {
        if (name !in kmDict) {
            throw NoSuchElementException("AttributeError: module '$pyName' has no attribute '$name'")
        }
        kmDict.delItem(name)
    }

    override fun pyDir(): List<String> = (setOf("__name__") + kmDict.keys()).sorted()
}

public data class PySysImplementation(
    public val name: String = "kmpy",
)

public object PySys {
    public var stdin: PyTextStream = PyTextStream()

    public var stderr: PyTextStream = PyTextStream()

    public val modules: PyMapMutableMapping = PyMapMutableMapping()

    public val implementation: PySysImplementation = PySysImplementation()

    private var platformOverride: PyPlatformInfo? = null

    public val platformInfo: PyPlatformInfo
        get() = platformOverride ?: detectDefaultPlatformInfo()

    public val platform: String
        get() = platformInfo.sysPlatform

    public fun <R> withPlatformOverride(
        info: PyPlatformInfo?,
        block: () -> R,
    ): R {
        val previous = platformOverride
        platformOverride = info
        return try {
            block()
        } finally {
            platformOverride = previous
        }
    }

    public fun exit(code: Int = 0): Nothing = throw PySystemExit(code)
}
