package io.github.kotlinmania.kmpy.lang

public interface PyByteSource {
    public fun read(): ByteArray
}

public class PyBytesIO(
    private val data: ByteArray,
) : PyByteSource {
    private var pos: Int = 0

    public fun seek(offset: Int) {
        pos = offset.coerceIn(0, data.size)
    }

    override fun read(): ByteArray {
        val slice = data.copyOfRange(pos, data.size)
        pos = data.size
        return slice
    }
}

public abstract class PyTextIO :
    PyContextManager<PyTextIO>,
    Iterable<String> {
    public abstract fun read(size: Int = -1): String

    public abstract fun readline(): String

    public abstract fun write(text: String): Int

    public open fun isatty(): Boolean = false

    public open fun seek(offset: Int): Int = throw UnsupportedOperationException("underlying stream is not seekable")

    public open fun tell(): Int = throw UnsupportedOperationException("underlying stream is not seekable")

    public open fun close() {}

    public override fun iterator(): Iterator<String> =
        iterator {
            while (true) {
                val line = readline()
                if (line.isEmpty()) break
                yield(line)
            }
        }

    public override fun enter(): PyTextIO = this

    public override fun exit() {
        close()
    }
}

public class PyStringIO(
    initialValue: String = "",
) : PyTextIO() {
    private val buffer: StringBuilder = StringBuilder(initialValue)
    private var cursor: Int = 0
    private var closed: Boolean = false

    public override fun read(size: Int): String {
        check(!closed) { "I/O operation on closed file." }
        if (cursor >= buffer.length) return ""
        if (size < 0) {
            val out = buffer.substring(cursor)
            cursor = buffer.length
            return out
        }
        val end = minOf(buffer.length, cursor + size)
        val out = buffer.substring(cursor, end)
        cursor = end
        return out
    }

    public override fun readline(): String {
        check(!closed) { "I/O operation on closed file." }
        if (cursor >= buffer.length) return ""
        val nl = buffer.indexOf('\n', startIndex = cursor)
        val end = if (nl >= 0) nl + 1 else buffer.length
        val out = buffer.substring(cursor, end)
        cursor = end
        return out
    }

    public override fun write(text: String): Int {
        check(!closed) { "I/O operation on closed file." }
        if (cursor == buffer.length) {
            buffer.append(text)
            cursor = buffer.length
        } else {
            val replaceEnd = minOf(buffer.length, cursor + text.length)
            buffer.deleteRange(cursor, replaceEnd)
            buffer.insert(cursor, text)
            cursor += text.length
        }
        return text.length
    }

    public override fun seek(offset: Int): Int {
        check(!closed) { "I/O operation on closed file." }
        require(offset >= 0) { "Negative seek position $offset" }
        cursor = minOf(offset, buffer.length)
        return cursor
    }

    public override fun tell(): Int {
        check(!closed) { "I/O operation on closed file." }
        return cursor
    }

    public fun getvalue(): String {
        check(!closed) { "I/O operation on closed file." }
        return buffer.toString()
    }

    public override fun close() {
        closed = true
    }
}

public object PyIo {
    public fun StringIO(initialValue: String = ""): PyStringIO = PyStringIO(initialValue)

    public fun BytesIO(data: ByteArray = ByteArray(0)): PyBytesIO = PyBytesIO(data)
}
