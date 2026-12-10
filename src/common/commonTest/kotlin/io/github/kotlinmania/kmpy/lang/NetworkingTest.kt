package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class InMemorySocketStream(
    private val host: String,
    private val port: Int,
) : PySocketStream {
    private val inbound: ArrayDeque<Byte> = ArrayDeque()
    private val outbound: ArrayDeque<Byte> = ArrayDeque()
    var lastTimeout: Double? = null
        private set
    var nodelayEnabled: Boolean = false
        private set
    var closed: Boolean = false
        private set

    fun enqueueInbound(bytes: ByteArray) {
        for (b in bytes) {
            inbound.addLast(b)
        }
    }

    fun drainOutbound(): ByteArray = ByteArray(outbound.size) { outbound.removeFirst() }

    override fun read(bufsize: Int): ByteArray {
        if (inbound.isEmpty() || bufsize <= 0) return ByteArray(0)
        val count = minOf(bufsize, inbound.size)
        return ByteArray(count) { inbound.removeFirst() }
    }

    override fun write(data: ByteArray): Int {
        for (b in data) {
            outbound.addLast(b)
        }
        return data.size
    }

    override fun setTimeout(timeoutSeconds: Double?) {
        lastTimeout = timeoutSeconds
    }

    override fun setNoDelay(enabled: Boolean) {
        nodelayEnabled = enabled
    }

    override fun localAddress(): List<Any> = listOf("127.0.0.1", 50000)

    override fun peerAddress(): List<Any> = listOf(host, port)

    override fun isReadableNonBlocking(): Boolean = closed || inbound.isNotEmpty()

    override fun close() {
        closed = true
    }
}

private class MockTlsSession(
    private val incoming: PyMemoryBIO,
    private val outgoing: PyMemoryBIO,
) : PyTlsSession {
    var handshakeCount: Int = 0
        private set
    private var serverHelloSent: Boolean = false
    private var handshakeComplete: Boolean = false

    override fun doHandshake() {
        handshakeCount += 1
        if (handshakeComplete) return
        if (!serverHelloSent) {
            serverHelloSent = true
            outgoing.write("CLIENT_HELLO".encodeToByteArray())
            throw PySslWantReadError("need server hello")
        }
        val peerHello = incoming.read()
        if (peerHello.isEmpty()) {
            throw PySslWantReadError("waiting for server hello")
        }
        handshakeComplete = true
    }

    override fun read(len: Int): ByteArray {
        if (incoming.pending == 0) {
            if (incoming.eof) return ByteArray(0)
            throw PySslWantReadError("waiting for TLS application data")
        }
        return incoming.read(len)
    }

    override fun write(data: ByteArray): Int {
        outgoing.write("TLS:".encodeToByteArray() + data)
        return data.size
    }

    override fun selectedAlpnProtocol(): String = "http/1.1"

    override fun version(): String = "TLSv1.3"

    override fun cipher(): List<Any?> = listOf("TLS_AES_256_GCM_SHA384", "TLSv1.3", 256)

    override fun getpeercert(binaryForm: Boolean): Any? = null

    override fun close() {}
}

class NetworkingTest {
    @Test
    fun itertoolsCountProducesArithmeticSequence() {
        val defaultIter = PyItertools.count()
        assertEquals(listOf(0, 1, 2, 3, 4), List(5) { defaultIter.next() })

        val stepped = PyItertools.count(start = 10, step = 2)
        assertEquals(listOf(10, 12, 14, 16), List(4) { stepped.next() })
    }

    @Test
    fun memoryBioReadWriteAndEof() {
        val bio = PySsl.memoryBio()
        assertEquals(0, bio.pending)
        assertFalse(bio.eof)

        val written = bio.write("hello world".encodeToByteArray())
        assertEquals(11, written)
        assertEquals(11, bio.pending)

        assertContentEquals("hello".encodeToByteArray(), bio.read(5))
        assertEquals(6, bio.pending)
        assertContentEquals(" world".encodeToByteArray(), bio.read())
        assertEquals(0, bio.pending)
        assertFalse(bio.eof)

        bio.writeEof()
        assertTrue(bio.eof)
        assertFailsWith<PySslError> {
            bio.write("more".encodeToByteArray())
        }
    }

    @Test
    fun sslConstantsAndWantErrorsExposeErrno() {
        assertEquals(2, PySslWantReadError().errno)
        assertEquals(PySsl.SSL_ERROR_WANT_READ, PySslWantReadError().errno)
        assertEquals(3, PySslWantWriteError().errno)
        assertEquals(PySsl.SSL_ERROR_WANT_WRITE, PySslWantWriteError().errno)
    }

    @Test
    fun sslContextDefaultVerifyPathsAndBioWrap() {
        val ctx = PySsl.createDefaultContext()
        assertEquals(PySsl.PROTOCOL_TLS_CLIENT, ctx.protocol)
        assertTrue(ctx.checkHostname)
        assertEquals(PySsl.CERT_REQUIRED, ctx.verifyMode)
        ctx.verifyFlags = PySsl.VERIFY_X509_PARTIAL_CHAIN or PySsl.VERIFY_X509_STRICT

        val paths = PySsl.getDefaultVerifyPaths()
        assertEquals("SSL_CERT_FILE", paths.opensslCafileEnv)
        assertTrue(paths.opensslCafile.isNotEmpty())

        val bioIn = PyMemoryBIO()
        val bioOut = PySsl.memoryBio()
        val sslObj = ctx.wrapBio(bioIn, bioOut, serverHostname = "example.com")
        assertEquals("example.com", sslObj.serverHostname)
        assertFailsWith<PySslError> {
            sslObj.doHandshake()
        }
    }

    @Test
    fun selectAndPollWithPlainPySocket() {
        val sock = PySocketModule.socket()
        assertEquals(-1, sock.fileno())
        assertEquals(emptyList<Any>(), PySelect.select(listOf(null), emptyList())[0])
        assertEquals(listOf(sock), PySelect.select(listOf(sock), emptyList())[0])

        val poll = PySelect.poll()
        poll.register(sock, PySelect.POLLIN)
        val events = poll.poll(0)
        assertEquals(1, events.size)
        assertEquals(-1, events[0][0])
        assertEquals(PySelect.POLLIN, events[0][1])
        poll.unregister(sock)
        assertTrue(poll.poll(0).isEmpty())
    }

    @Test
    fun socketBackendRoundTripSelectPollAndWrapSocket() {
        val stream = InMemorySocketStream("example.com", 443)
        val backend =
            object : PySocketBackend {
                override fun createConnection(
                    host: String,
                    port: Int,
                    timeoutSeconds: Double?,
                    sourceHost: String?,
                    sourcePort: Int?,
                ): PySocketStream = stream
            }
        var lastSession: MockTlsSession? = null
        val tlsEngine =
            object : PyTlsEngine {
                override fun createSession(
                    context: PySslContext,
                    incoming: PyMemoryBIO,
                    outgoing: PyMemoryBIO,
                    serverSide: Boolean,
                    serverHostname: String?,
                ): PyTlsSession = MockTlsSession(incoming, outgoing).also { lastSession = it }
            }

        PySocketModule.registerSocketBackend(backend)
        PySsl.registerTlsEngine(tlsEngine)
        try {
            val client = PySocketModule.createConnection(Pair("example.com", 443), timeout = 5.0)
            assertTrue(client.fileno() > 0)
            assertEquals(5.0, client.gettimeout())
            assertEquals(5.0, stream.lastTimeout)
            assertEquals(listOf("127.0.0.1", 50000), client.getsockname())
            assertEquals(listOf("example.com", 443), client.getpeername())

            client.setsockopt(PySocketModule.IPPROTO_TCP, PySocketModule.TCP_NODELAY, 1)
            assertTrue(stream.nodelayEnabled)

            // Nothing readable yet.
            assertEquals(emptyList<Any?>(), PySelect.select(listOf(client), emptyList(), timeout = 0)[0])
            val poll = PySelect.poll()
            poll.register(client, PySelect.POLLIN)
            assertTrue(poll.poll(0).isEmpty())

            // Peer data arrives -> readable in select & poll.
            stream.enqueueInbound("pong".encodeToByteArray())
            val ready = PySelect.select(listOf(client), listOf(client), timeout = 0)
            assertEquals(listOf(client), ready[0])
            assertEquals(listOf(client), ready[1])
            assertEquals(listOf(listOf(client.fileno(), PySelect.POLLIN)), poll.poll(0))

            assertEquals("pong", client.recv(4).decodeToString())
            assertTrue(poll.poll(0).isEmpty())

            assertEquals(4, client.send("ping".encodeToByteArray()))
            assertEquals("ping", stream.drainOutbound().decodeToString())
            client.sendall("more".encodeToByteArray())
            assertEquals("more", stream.drainOutbound().decodeToString())

            // Upgrade socket to PySslSocket via registered TLS engine.
            stream.enqueueInbound("SERVER_HELLO".encodeToByteArray())
            val ctx = PySsl.createDefaultContext()
            val sslSock = ctx.wrapSocket(client, serverHostname = "example.com")
            assertEquals("CLIENT_HELLO", stream.drainOutbound().decodeToString())
            assertSame(sslSock.sslobj, sslSock.sslobj)
            assertEquals("http/1.1", sslSock.selectedAlpnProtocol())
            assertEquals("TLSv1.3", sslSock.version())
            assertEquals(2, lastSession?.handshakeCount)

            sslSock.sendall("GET /".encodeToByteArray())
            assertEquals("TLS:GET /", stream.drainOutbound().decodeToString())

            stream.enqueueInbound("HTTP/1.1 200 OK".encodeToByteArray())
            assertEquals("HTTP/1.1 200 OK", sslSock.recv(64).decodeToString())

            sslSock.close()
            assertEquals(-1, sslSock.fileno())
            assertTrue(stream.closed)
        } finally {
            PySsl.registerTlsEngine(null)
            PySocketModule.registerSocketBackend(null)
        }
    }
}
