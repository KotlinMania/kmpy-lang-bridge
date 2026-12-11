package io.github.kotlinmania.kmpy.lang

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi

public open class PyOSError(
    message: String? = null,
) : RuntimeException(message)

public interface PySocketStream {
    public fun read(bufsize: Int): ByteArray

    public fun write(data: ByteArray): Int

    public fun setTimeout(timeoutSeconds: Double?)

    public fun setNoDelay(enabled: Boolean)

    public fun localAddress(): List<Any>

    public fun peerAddress(): List<Any>

    public fun isReadableNonBlocking(): Boolean

    public fun close()
}

public interface PySocketBackend {
    public fun createConnection(
        host: String,
        port: Int,
        timeoutSeconds: Double? = null,
        sourceHost: String? = null,
        sourcePort: Int? = null,
    ): PySocketStream

    public fun connectUnixSocket(
        path: String,
        timeoutSeconds: Double? = null,
    ): PySocketStream = throw PyOSError("UNIX domain sockets are not supported by this backend")
}

@OptIn(ExperimentalAtomicApi::class)
private object PySocketRegistry {
    private val nextFd = AtomicInt(100)
    private val spin = AtomicInt(0)
    private val sockets: MutableMap<Int, PySocket> = LinkedHashMap()

    private inline fun <R> withLock(block: () -> R): R {
        while (!spin.compareAndSet(0, 1)) {
            // Short critical section over in-memory socket handle map.
        }
        return try {
            block()
        } finally {
            spin.store(0)
        }
    }

    fun register(sock: PySocket): Int {
        val fd = nextFd.addAndFetch(1)
        withLock {
            sockets[fd] = sock
        }
        return fd
    }

    fun replace(
        fd: Int,
        sock: PySocket,
    ) {
        if (fd < 0) return
        withLock {
            sockets[fd] = sock
        }
    }

    fun unregister(fd: Int) {
        if (fd < 0) return
        withLock {
            sockets.remove(fd)
        }
    }

    fun find(fd: Int): PySocket? =
        if (fd < 0) {
            null
        } else {
            withLock { sockets[fd] }
        }
}

public open class PySocket {
    public val family: Int
    public val type: Int
    public val proto: Int

    private var socketStream: PySocketStream?
    private var syntheticFd: Int
    private var timeoutSeconds: Double? = null
    private var closed: Boolean = false

    public constructor(
        family: Int = PySocketModule.AF_INET,
        type: Int = PySocketModule.SOCK_STREAM,
        proto: Int = 0,
    ) {
        this.family = family
        this.type = type
        this.proto = proto
        this.socketStream = null
        this.syntheticFd = -1
    }

    public constructor(stream: PySocketStream) {
        this.family = PySocketModule.AF_INET
        this.type = PySocketModule.SOCK_STREAM
        this.proto = 0
        this.socketStream = stream
        this.syntheticFd = PySocketRegistry.register(this)
    }

    protected constructor(
        stream: PySocketStream?,
        fd: Int,
        family: Int = PySocketModule.AF_INET,
        type: Int = PySocketModule.SOCK_STREAM,
        proto: Int = 0,
    ) {
        this.family = family
        this.type = type
        this.proto = proto
        this.socketStream = stream
        this.syntheticFd = fd
    }

    public fun underlyingStream(): PySocketStream? = socketStream

    public open fun fileno(): Int = if (closed) -1 else syntheticFd

    public open fun connect(address: Any) {
        if (closed) throw PyOSError("I/O operation on closed socket")
        val backend = PySocketModule.requireSocketBackend()
        val stream =
            if (address is String) {
                backend.connectUnixSocket(address, timeoutSeconds)
            } else {
                val (host, port) = PySocketModule.parseHostPort(address)
                backend.createConnection(host, port, timeoutSeconds)
            }
        PySocketRegistry.unregister(syntheticFd)
        socketStream?.close()
        socketStream = stream
        syntheticFd = PySocketRegistry.register(this)
        timeoutSeconds?.let { stream.setTimeout(it) }
    }

    public open fun close() {
        if (closed) return
        closed = true
        val fd = syntheticFd
        syntheticFd = -1
        PySocketRegistry.unregister(fd)
        val stream = socketStream
        socketStream = null
        stream?.close()
    }

    public open fun settimeout(value: Double?) {
        timeoutSeconds = value
        socketStream?.setTimeout(value)
    }

    public open fun gettimeout(): Double? = timeoutSeconds

    public open fun setsockopt(
        level: Int,
        optname: Int,
        value: Any?,
    ) {
        val stream = socketStream ?: return
        if ((level == PySocketModule.IPPROTO_TCP || level == PySocketModule.SOL_SOCKET) && optname == PySocketModule.TCP_NODELAY) {
            val enabled =
                when (value) {
                    is Boolean -> value
                    is Number -> value.toInt() != 0
                    else -> false
                }
            stream.setNoDelay(enabled)
        }
    }

    public open fun getsockname(): List<Any> = socketStream?.localAddress() ?: listOf("0.0.0.0", 0)

    public open fun getpeername(): List<Any> = socketStream?.peerAddress() ?: listOf("0.0.0.0", 0)

    public open fun recv(bufsize: Int): ByteArray {
        if (closed) return ByteArray(0)
        val stream = socketStream ?: return ByteArray(0)
        return stream.read(bufsize.coerceAtLeast(1))
    }

    public open fun send(data: ByteArray): Int {
        if (closed) throw PyOSError("I/O operation on closed socket")
        if (data.isEmpty()) return 0
        return socketStream?.write(data) ?: 0
    }

    public open fun sendall(data: ByteArray) {
        if (closed) throw PyOSError("I/O operation on closed socket")
        if (data.isEmpty()) return
        val stream = socketStream ?: return
        var offset = 0
        while (offset < data.size) {
            val slice = if (offset == 0) data else data.copyOfRange(offset, data.size)
            val wrote = stream.write(slice)
            if (wrote <= 0) {
                throw PyOSError("Socket connection broken during write")
            }
            offset += wrote
        }
    }

    public open fun isReadableNonBlocking(): Boolean {
        if (closed) return true
        val stream = socketStream ?: return true
        return stream.isReadableNonBlocking()
    }
}

public object PySocketModule {
    public const val AF_UNIX: Int = 1
    public const val AF_INET: Int = 2
    public const val AF_INET6: Int = 10
    public const val SOCK_STREAM: Int = 1
    public const val IPPROTO_TCP: Int = 6
    public const val TCP_NODELAY: Int = 1
    public const val SOL_SOCKET: Int = 1
    public const val SO_REUSEADDR: Int = 2

    private var socketBackend: PySocketBackend? = null

    public fun registerSocketBackend(backend: PySocketBackend?) {
        socketBackend = backend
    }

    public fun replaceSocket(
        fd: Int,
        sock: PySocket,
    ) {
        PySocketRegistry.replace(fd, sock)
    }

    internal fun currentSocketBackend(): PySocketBackend? = socketBackend

    internal fun requireSocketBackend(): PySocketBackend =
        socketBackend
            ?: throw PyOSError("No socket backend registered; register one via PySocketModule.registerSocketBackend")

    public fun socket(
        family: Int = AF_INET,
        type: Int = SOCK_STREAM,
        proto: Int = 0,
    ): PySocket = PySocket(family, type, proto)

    internal fun parseHostPort(address: Any): Pair<String, Int> =
        when (address) {
            is Pair<*, *> -> address.first.toString() to (address.second as Number).toInt()
            is List<*> -> {
                if (address.size < 2) {
                    throw IllegalArgumentException("Address tuple must have (host, port)")
                }
                address[0].toString() to (address[1] as Number).toInt()
            }
            else -> throw IllegalArgumentException("Expected (host, port) address, got $address")
        }

    public fun createConnection(
        address: Any,
        timeout: Double? = null,
        sourceAddress: Any? = null,
    ): PySocket {
        val (host, port) = parseHostPort(address)
        val sourcePair = sourceAddress?.let { parseHostPort(it) }
        val stream =
            requireSocketBackend().createConnection(
                host = host,
                port = port,
                timeoutSeconds = timeout,
                sourceHost = sourcePair?.first,
                sourcePort = sourcePair?.second,
            )
        val sock = PySocket(stream)
        if (timeout != null) {
            sock.settimeout(timeout)
        }
        return sock
    }
}

public class PyPoll {
    private val registrations: MutableMap<Int, Int> = LinkedHashMap()

    public fun register(
        fd: Any,
        eventmask: Int = PySelect.POLLIN,
    ) {
        val fdNum =
            when (fd) {
                is Number -> fd.toInt()
                is PySocket -> fd.fileno()
                else -> throw IllegalArgumentException("Invalid file descriptor: $fd")
            }
        registrations[fdNum] = eventmask
    }

    public fun unregister(fd: Any) {
        val fdNum =
            when (fd) {
                is Number -> fd.toInt()
                is PySocket -> fd.fileno()
                else -> return
            }
        registrations.remove(fdNum)
    }

    public fun poll(timeout: Any? = null): List<List<Int>> {
        val ready = mutableListOf<List<Int>>()
        for ((fd, mask) in registrations) {
            val sock = PySocketRegistry.find(fd)
            var revents = 0
            if ((mask and PySelect.POLLIN) != 0 && (sock == null || sock.isReadableNonBlocking())) {
                revents = revents or PySelect.POLLIN
            }
            if ((mask and PySelect.POLLOUT) != 0 && sock != null) {
                revents = revents or PySelect.POLLOUT
            }
            if (revents != 0) {
                ready.add(listOf(fd, revents))
            }
        }
        return ready
    }
}

public object PySelect {
    public const val POLLIN: Int = 1
    public const val POLLOUT: Int = 4

    public fun poll(): PyPoll = PyPoll()

    public fun select(
        rlist: Iterable<Any?>,
        wlist: Iterable<Any?>,
        xlist: Iterable<Any?> = emptyList(),
        timeout: Any? = null,
    ): List<List<Any?>> {
        val rReady =
            rlist.filter { item ->
                when (item) {
                    is PySocket -> item.isReadableNonBlocking()
                    is Number -> PySocketRegistry.find(item.toInt())?.isReadableNonBlocking() ?: true
                    else -> false
                }
            }
        val wReady =
            wlist.filter { item ->
                when (item) {
                    is PySocket -> item.fileno() >= 0
                    is Number -> PySocketRegistry.find(item.toInt()) != null
                    else -> false
                }
            }
        return listOf(rReady, wReady, emptyList())
    }
}

public open class PyCookie(
    public val name: String,
    public val value: String?,
    public val domain: String = "",
    public val path: String = "/",
    public val secure: Boolean = false,
    public val expires: Long? = null,
)

public open class PyCookieJar : Iterable<PyCookie> {
    private val cookies: MutableList<PyCookie> = mutableListOf()

    public open fun setCookie(cookie: PyCookie) {
        cookies.removeAll { it.domain == cookie.domain && it.path == cookie.path && it.name == cookie.name }
        cookies.add(cookie)
    }

    public open fun clear(
        domain: String? = null,
        path: String? = null,
        name: String? = null,
    ) {
        cookies.removeAll { cookie ->
            (domain == null || cookie.domain == domain) &&
                (path == null || cookie.path == path) &&
                (name == null || cookie.name == name)
        }
    }

    override fun iterator(): Iterator<PyCookie> = cookies.toList().iterator()
}
