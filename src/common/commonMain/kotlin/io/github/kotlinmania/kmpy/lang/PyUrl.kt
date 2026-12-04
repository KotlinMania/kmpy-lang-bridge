package io.github.kotlinmania.kmpy.lang

public data class PyParsedUrl(
    public val scheme: String,
    public val netloc: String,
    public val path: String,
    public val params: String = "",
    public val query: String = "",
    public val fragment: String = "",
    public val hostname: String? = null,
    public val port: Int? = null,
)

public object PyUrl {
    private const val SCHEME_CHARS =
        "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+-."

    public fun urlparse(url: String): PyParsedUrl = parseInternal(url, allowParams = true)

    public fun urlsplit(url: String): PyParsedUrl = parseInternal(url, allowParams = false)

    private fun parseInternal(
        rawUrl: String,
        allowParams: Boolean,
    ): PyParsedUrl {
        val cleaned = rawUrl.trim { it == '\r' || it == '\n' || it == '\t' }
        var rest = cleaned
        var scheme = ""
        val colonIdx = rest.indexOf(':')
        if (colonIdx > 0) {
            val candidate = rest.substring(0, colonIdx)
            val validFirst = candidate[0] in 'A'..'Z' || candidate[0] in 'a'..'z'
            if (validFirst && candidate.all { it in SCHEME_CHARS }) {
                scheme = candidate.lowercase()
                rest = rest.substring(colonIdx + 1)
            }
        }

        val fragmentIdx = rest.indexOf('#')
        val fragment =
            if (fragmentIdx >= 0) {
                val f = rest.substring(fragmentIdx + 1)
                rest = rest.substring(0, fragmentIdx)
                f
            } else {
                ""
            }

        val queryIdx = rest.indexOf('?')
        val query =
            if (queryIdx >= 0) {
                val q = rest.substring(queryIdx + 1)
                rest = rest.substring(0, queryIdx)
                q
            } else {
                ""
            }

        val netloc: String
        if (rest.startsWith("//")) {
            val afterSlashes = rest.substring(2)
            var delim = afterSlashes.length
            for (ch in charArrayOf('/', '?', '#')) {
                val idx = afterSlashes.indexOf(ch)
                if (idx in 0 until delim) {
                    delim = idx
                }
            }
            netloc = afterSlashes.substring(0, delim)
            rest = afterSlashes.substring(delim)
        } else {
            netloc = ""
        }

        var params = ""
        if (allowParams && ';' in rest) {
            val semiIdx =
                if ('/' in rest) {
                    val lastSlash = rest.lastIndexOf('/')
                    val segment = rest.substring(lastSlash + 1)
                    val s = segment.indexOf(';')
                    if (s >= 0) lastSlash + 1 + s else -1
                } else {
                    rest.indexOf(';')
                }
            if (semiIdx >= 0) {
                params = rest.substring(semiIdx + 1)
                rest = rest.substring(0, semiIdx)
            }
        }

        val (hostname, port) = parseAuthority(netloc)
        return PyParsedUrl(
            scheme = scheme,
            netloc = netloc,
            path = rest,
            params = params,
            query = query,
            fragment = fragment,
            hostname = hostname,
            port = port,
        )
    }

    private fun parseAuthority(netloc: String): Pair<String?, Int?> {
        if (netloc.isEmpty()) return null to null
        val hostPort = netloc.substringAfterLast('@')
        val hasOpen = '[' in hostPort
        val hasClose = ']' in hostPort
        if (hasOpen != hasClose) {
            throw IllegalArgumentException("Invalid IPv6 URL")
        }
        val rawHost: String
        val rawPort: String?
        if (hasOpen) {
            val openIdx = hostPort.indexOf('[')
            val closeIdx = hostPort.indexOf(']')
            if (openIdx != 0 || closeIdx < openIdx) {
                throw IllegalArgumentException("Invalid IPv6 URL")
            }
            rawHost = hostPort.substring(openIdx + 1, closeIdx)
            val suffix = hostPort.substring(closeIdx + 1)
            rawPort =
                when {
                    suffix.isEmpty() -> null
                    suffix.startsWith(":") -> suffix.substring(1)
                    else -> throw IllegalArgumentException("Invalid IPv6 URL")
                }
        } else if (':' in hostPort) {
            val colonIdx = hostPort.indexOf(':')
            rawHost = hostPort.substring(0, colonIdx)
            rawPort = hostPort.substring(colonIdx + 1)
        } else {
            rawHost = hostPort
            rawPort = null
        }

        val hostname = rawHost.lowercase().takeIf { it.isNotEmpty() }
        val port =
            if (rawPort.isNullOrEmpty()) {
                null
            } else {
                val parsed =
                    rawPort.toIntOrNull()
                        ?: throw IllegalArgumentException("Port could not be cast to integer value as $rawPort")
                if (parsed !in 0..65535) {
                    throw IllegalArgumentException("Port out of range 0-65535")
                }
                parsed
            }
        return hostname to port
    }
}
