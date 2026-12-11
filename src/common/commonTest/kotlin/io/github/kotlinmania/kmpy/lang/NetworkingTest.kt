package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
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

class NetworkingTest {
    @Test
    fun itertoolsCountProducesArithmeticSequence() {
        val defaultIter = PyItertools.count()
        assertEquals(listOf(0, 1, 2, 3, 4), List(5) { defaultIter.next() })

        val stepped = PyItertools.count(start = 10, step = 2)
        assertEquals(listOf(10, 12, 14, 16), List(4) { stepped.next() })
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
    fun socketBackendRoundTripSelectAndPoll() {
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

        PySocketModule.registerSocketBackend(backend)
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

            client.close()
            assertEquals(-1, client.fileno())
            assertTrue(stream.closed)
        } finally {
            PySocketModule.registerSocketBackend(null)
        }
    }
}
