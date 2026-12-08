package io.github.kotlinmania.kmpy.lang

public open class PySslContext(
    public val protocol: Int = 0,
) {
    public var checkHostname: Boolean = true
    public var verifyMode: Int = 2
    public var options: Int = 0
    public var minimumVersion: Int = 0
    public var maximumVersion: Int = 0

    public open fun loadVerifyLocations(
        cafile: String? = null,
        capath: String? = null,
        cadata: Any? = null,
    ) {}

    public open fun loadCertChain(
        certfile: String,
        keyfile: String? = null,
        password: Any? = null,
    ) {}

    public open fun setCiphers(ciphers: String) {}

    public open fun setAlpnProtocols(alpnProtocols: List<String>) {}

    public open fun getCaCerts(binaryForm: Boolean = false): List<Any?> = emptyList()
}

public open class PySocket {
    public open fun fileno(): Int = -1

    public open fun close() {}

    public open fun settimeout(value: Double?) {}

    public open fun gettimeout(): Double? = null

    public open fun setsockopt(
        level: Int,
        optname: Int,
        value: Any?,
    ) {}

    public open fun recv(bufsize: Int): ByteArray = ByteArray(0)

    public open fun sendall(data: ByteArray) {}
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
