package io.github.kotlinmania.kmpy.lang

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi

public open class PyOSError(
    message: String? = null,
) : RuntimeException(message)

public open class PySslError(
    message: String? = null,
    errorCode: Int? = null,
) : PyOSError(message) {
    public val errno: Int? = errorCode
}

public open class PySslWantReadError(
    message: String? = null,
    errorCode: Int? = PySsl.SSL_ERROR_WANT_READ,
) : PySslError(message, errorCode)

public open class PySslWantWriteError(
    message: String? = null,
    errorCode: Int? = PySsl.SSL_ERROR_WANT_WRITE,
) : PySslError(message, errorCode)

public class PyDefaultVerifyPaths(
    public val cafile: String?,
    public val capath: String?,
    public val opensslCafileEnv: String,
    public val opensslCafile: String,
    public val opensslCapathEnv: String,
    public val opensslCapath: String,
)

public class PyMemoryBIO {
    private val buffer: ArrayDeque<Byte> = ArrayDeque()
    private var eofWritten: Boolean = false

    public val pending: Int
        get() = buffer.size

    public val eof: Boolean
        get() = eofWritten && buffer.isEmpty()

    public fun write(buf: ByteArray): Int {
        if (eofWritten) {
            throw PySslError("cannot write to MemoryBIO after EOF")
        }
        for (b in buf) {
            buffer.addLast(b)
        }
        return buf.size
    }

    public fun read(n: Int = -1): ByteArray {
        if (n == 0 || buffer.isEmpty()) {
            return ByteArray(0)
        }
        val count = if (n < 0 || n >= buffer.size) buffer.size else n
        return ByteArray(count) { buffer.removeFirst() }
    }

    public fun writeEof() {
        eofWritten = true
    }
}

public interface PyTlsSession {
    public fun doHandshake()

    public fun read(len: Int = 1024): ByteArray

    public fun write(data: ByteArray): Int

    public fun selectedAlpnProtocol(): String?

    public fun version(): String?

    public fun cipher(): List<Any?>?

    public fun getpeercert(binaryForm: Boolean = false): Any?

    public fun close()
}

public interface PyTlsEngine {
    public fun createSession(
        context: PySslContext,
        incoming: PyMemoryBIO,
        outgoing: PyMemoryBIO,
        serverSide: Boolean,
        serverHostname: String?,
    ): PyTlsSession
}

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

public open class PySslObject(
    public val context: PySslContext,
    public val incoming: PyMemoryBIO,
    public val outgoing: PyMemoryBIO,
    public val serverSide: Boolean = false,
    public val serverHostname: String? = null,
) {
    private var session: PyTlsSession? = null

    private fun requireSession(): PyTlsSession {
        session?.let { return it }
        val engine =
            PySsl.currentTlsEngine()
                ?: throw PySslError("No TLS engine registered; register one via PySsl.registerTlsEngine")
        return engine.createSession(context, incoming, outgoing, serverSide, serverHostname).also {
            session = it
        }
    }

    public open fun doHandshake() {
        requireSession().doHandshake()
    }

    public open fun read(len: Int = 1024): ByteArray = requireSession().read(len)

    public open fun write(data: ByteArray): Int = requireSession().write(data)

    public open fun unwrap(): PySslObject = this

    public open fun selectedAlpnProtocol(): String? = session?.selectedAlpnProtocol()

    public open fun version(): String? = session?.version()

    public open fun cipher(): List<Any?>? = session?.cipher()

    public open fun getpeercert(binaryForm: Boolean = false): Any? = session?.getpeercert(binaryForm)

    public open fun close() {
        session?.close()
    }
}

public open class PySslContext(
    public val protocol: Int = 0,
) {
    public var checkHostname: Boolean = true
    public var verifyMode: Int = PySsl.CERT_REQUIRED
    public var options: Int = 0
    public var verifyFlags: Int = 0
    public var hostnameChecksCommonName: Boolean = false
    public var minimumVersion: Int = 0
    public var maximumVersion: Int = 0
    public var configuredCafile: String? = null
        private set
    public var configuredCapath: String? = null
        private set
    public var configuredCadata: Any? = null
        private set
    private val alpnProtocols: MutableList<String> = mutableListOf()

    public open fun loadVerifyLocations(
        cafile: String? = null,
        capath: String? = null,
        cadata: Any? = null,
    ) {
        if (cafile != null) configuredCafile = cafile
        if (capath != null) configuredCapath = capath
        if (cadata != null) configuredCadata = cadata
    }

    public open fun setDefaultVerifyPaths() {
        val paths = PySsl.getDefaultVerifyPaths()
        if (paths.cafile != null) configuredCafile = paths.cafile
        if (paths.capath != null) configuredCapath = paths.capath
    }

    public open fun loadCertChain(
        certfile: String,
        keyfile: String? = null,
        password: Any? = null,
    ) {}

    public open fun setCiphers(ciphers: String) {}

    public open fun setAlpnProtocols(alpnProtocols: List<String>) {
        this.alpnProtocols.clear()
        this.alpnProtocols.addAll(alpnProtocols)
    }

    public open fun configuredAlpnProtocols(): List<String> = alpnProtocols.toList()

    public open fun getCaCerts(binaryForm: Boolean = false): List<Any?> = emptyList()

    public open fun wrapBio(
        incoming: PyMemoryBIO,
        outgoing: PyMemoryBIO,
        serverSide: Boolean = false,
        serverHostname: String? = null,
    ): PySslObject = PySslObject(this, incoming, outgoing, serverSide, serverHostname)

    public open fun wrapSocket(
        sock: PySocket,
        serverSide: Boolean = false,
        doHandshakeOnConnect: Boolean = true,
        serverHostname: String? = null,
    ): PySslSocket {
        val incoming = PyMemoryBIO()
        val outgoing = PyMemoryBIO()
        val sslObj = wrapBio(incoming, outgoing, serverSide, serverHostname)
        val wrapped = PySslSocket(sock, sslObj)
        if (sock.fileno() >= 0) {
            PySocketRegistry.replace(sock.fileno(), wrapped)
        }
        if (doHandshakeOnConnect) {
            wrapped.performTlsHandshake()
        }
        return wrapped
    }
}

public object PySsl {
    public const val PROTOCOL_TLS_CLIENT: Int = 16
    public const val VERIFY_X509_PARTIAL_CHAIN: Int = 0x80000
    public const val VERIFY_X509_STRICT: Int = 0x20
    public const val CERT_NONE: Int = 0
    public const val CERT_OPTIONAL: Int = 1
    public const val CERT_REQUIRED: Int = 2
    public const val SSL_ERROR_WANT_READ: Int = 2
    public const val SSL_ERROR_WANT_WRITE: Int = 3

    private var tlsEngine: PyTlsEngine? = null

    public fun registerTlsEngine(engine: PyTlsEngine?) {
        tlsEngine = engine
    }

    internal fun currentTlsEngine(): PyTlsEngine? = tlsEngine

    public fun memoryBio(): PyMemoryBIO = PyMemoryBIO()

    public fun getDefaultVerifyPaths(): PyDefaultVerifyPaths {
        val cafile = PyOs.environ.get("SSL_CERT_FILE")
        val capath = PyOs.environ.get("SSL_CERT_DIR")
        return PyDefaultVerifyPaths(
            cafile = cafile,
            capath = capath,
            opensslCafileEnv = "SSL_CERT_FILE",
            opensslCafile = cafile ?: "/etc/ssl/cert.pem",
            opensslCapathEnv = "SSL_CERT_DIR",
            opensslCapath = capath ?: "/etc/ssl/certs",
        )
    }

    public fun createDefaultContext(
        purpose: Any? = null,
        cafile: String? = null,
        capath: String? = null,
        cadata: Any? = null,
    ): PySslContext {
        val ctx = PySslContext(PROTOCOL_TLS_CLIENT)
        ctx.verifyMode = CERT_REQUIRED
        ctx.checkHostname = true
        if (cafile != null || capath != null || cadata != null) {
            ctx.loadVerifyLocations(cafile = cafile, capath = capath, cadata = cadata)
        } else {
            ctx.setDefaultVerifyPaths()
        }
        return ctx
    }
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
    private var wrappedSsl: PySslObject? = null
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
        sslObject: PySslObject?,
        family: Int = PySocketModule.AF_INET,
        type: Int = PySocketModule.SOCK_STREAM,
        proto: Int = 0,
    ) {
        this.family = family
        this.type = type
        this.proto = proto
        this.socketStream = stream
        this.syntheticFd = fd
        this.wrappedSsl = sslObject
    }

    internal fun underlyingStream(): PySocketStream? = socketStream

    public open val sslobj: PySslObject?
        get() = wrappedSsl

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
        val sslObj = wrappedSsl
        wrappedSsl = null
        sslObj?.close()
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

    private fun readRaw(bufsize: Int): ByteArray {
        val stream = socketStream ?: return ByteArray(0)
        return stream.read(bufsize.coerceAtLeast(1))
    }

    private fun writeRaw(data: ByteArray) {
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

    private fun flushOutgoingBio(sslObj: PySslObject) {
        if (sslObj.outgoing.pending > 0) {
            writeRaw(sslObj.outgoing.read())
        }
    }

    private fun pumpIncomingFromStream(sslObj: PySslObject): Boolean {
        val chunk = readRaw(4096)
        if (chunk.isEmpty()) {
            sslObj.incoming.writeEof()
            return false
        }
        sslObj.incoming.write(chunk)
        return true
    }

    internal fun performTlsHandshake() {
        val sslObj = wrappedSsl ?: return
        while (true) {
            try {
                sslObj.doHandshake()
                flushOutgoingBio(sslObj)
                return
            } catch (_: PySslWantReadError) {
                flushOutgoingBio(sslObj)
                if (!pumpIncomingFromStream(sslObj)) {
                    throw PySslError("EOF occurred in violation of protocol during handshake")
                }
            } catch (_: PySslWantWriteError) {
                flushOutgoingBio(sslObj)
            }
        }
    }

    public open fun recv(bufsize: Int): ByteArray {
        if (closed) return ByteArray(0)
        val sslObj = wrappedSsl ?: return readRaw(bufsize)
        while (true) {
            try {
                val out = sslObj.read(bufsize)
                flushOutgoingBio(sslObj)
                return out
            } catch (_: PySslWantReadError) {
                flushOutgoingBio(sslObj)
                if (!pumpIncomingFromStream(sslObj)) {
                    return ByteArray(0)
                }
            } catch (_: PySslWantWriteError) {
                flushOutgoingBio(sslObj)
            }
        }
    }

    public open fun send(data: ByteArray): Int {
        if (closed) throw PyOSError("I/O operation on closed socket")
        if (data.isEmpty()) return 0
        val sslObj = wrappedSsl ?: return socketStream?.write(data) ?: 0
        while (true) {
            try {
                val written = sslObj.write(data)
                flushOutgoingBio(sslObj)
                return written
            } catch (_: PySslWantReadError) {
                flushOutgoingBio(sslObj)
                if (!pumpIncomingFromStream(sslObj)) {
                    throw PySslError("EOF during TLS write")
                }
            } catch (_: PySslWantWriteError) {
                flushOutgoingBio(sslObj)
            }
        }
    }

    public open fun sendall(data: ByteArray) {
        if (closed) throw PyOSError("I/O operation on closed socket")
        if (data.isEmpty()) return
        val sslObj = wrappedSsl
        if (sslObj == null) {
            writeRaw(data)
            return
        }
        var offset = 0
        while (offset < data.size) {
            val chunk = if (offset == 0) data else data.copyOfRange(offset, data.size)
            val sent = send(chunk)
            if (sent <= 0) {
                throw PyOSError("Socket connection broken during TLS write")
            }
            offset += sent
        }
    }

    public open fun selectedAlpnProtocol(): String? = wrappedSsl?.selectedAlpnProtocol()

    public open fun version(): String? = wrappedSsl?.version()

    public open fun cipher(): List<Any?>? = wrappedSsl?.cipher()

    public open fun getpeercert(binaryForm: Boolean = false): Any? = wrappedSsl?.getpeercert(binaryForm)

    internal fun isReadableNonBlocking(): Boolean {
        if (closed) return true
        val sslObj = wrappedSsl
        if (sslObj != null && sslObj.incoming.pending > 0) return true
        val stream = socketStream ?: return true
        return stream.isReadableNonBlocking()
    }
}

public open class PySslSocket internal constructor(
    base: PySocket,
    sslObject: PySslObject,
) : PySocket(base.underlyingStream(), base.fileno(), sslObject, base.family, base.type, base.proto)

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
