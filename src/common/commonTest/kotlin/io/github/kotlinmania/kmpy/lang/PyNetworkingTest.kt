package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PyNetworkingTest {
    @Test
    fun networkingTypesAndInspectHelpersWork() {
        val ctx = PySslContext(protocol = 17)
        assertEquals(17, ctx.protocol)
        assertTrue(ctx.checkHostname)
        assertEquals(2, ctx.verifyMode)
        ctx.loadVerifyLocations(cafile = "/tmp/ca.pem")
        ctx.loadCertChain(certfile = "/tmp/cert.pem", keyfile = "/tmp/key.pem")
        ctx.setCiphers("DEFAULT")
        ctx.setAlpnProtocols(listOf("h2", "http/1.1"))
        assertTrue(ctx.getCaCerts().isEmpty())

        val sock = PySocket()
        assertEquals(-1, sock.fileno())
        assertNull(sock.gettimeout())
        sock.settimeout(1.5)
        sock.setsockopt(1, 2, 1)
        assertContentEquals(ByteArray(0), sock.recv(1024))
        sock.sendall(ByteArray(0))
        sock.close()

        val jar = PyCookieJar()
        jar.setCookie(PyCookie(name = "session", value = "abc", domain = "example.com", path = "/", secure = true))
        jar.setCookie(PyCookie(name = "session", value = "def", domain = "example.com", path = "/", secure = true))
        assertEquals(listOf("def"), jar.map { it.value })
        jar.clear(domain = "example.com", path = "/", name = "session")
        assertTrue(jar.toList().isEmpty())

        assertFalse(pyIsCoroutine("plain"))
        assertTrue(pyIsGenerator(listOf(1, 2).iterator()))
        assertFalse(pyIsGenerator(listOf(1, 2)))
    }
}
