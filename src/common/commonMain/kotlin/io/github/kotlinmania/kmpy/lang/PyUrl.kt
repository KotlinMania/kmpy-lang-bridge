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

public class PyParsedUrlBytes(
    public val scheme: ByteArray,
    public val netloc: ByteArray,
    public val path: ByteArray,
    public val params: ByteArray = ByteArray(0),
    public val query: ByteArray = ByteArray(0),
    public val fragment: ByteArray = ByteArray(0),
    public val hostname: ByteArray? = null,
    public val port: Int? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PyParsedUrlBytes) return false
        return scheme.contentEquals(other.scheme) &&
            netloc.contentEquals(other.netloc) &&
            path.contentEquals(other.path) &&
            params.contentEquals(other.params) &&
            query.contentEquals(other.query) &&
            fragment.contentEquals(other.fragment) &&
            (hostname?.contentEquals(other.hostname ?: ByteArray(0)) == (other.hostname != null)) &&
            port == other.port
    }

    override fun hashCode(): Int {
        var result = scheme.contentHashCode()
        result = 31 * result + netloc.contentHashCode()
        result = 31 * result + path.contentHashCode()
        result = 31 * result + params.contentHashCode()
        result = 31 * result + query.contentHashCode()
        result = 31 * result + fragment.contentHashCode()
        result = 31 * result + (hostname?.contentHashCode() ?: 0)
        result = 31 * result + (port ?: 0)
        return result
    }
}

public object PyUrl {
    private const val SCHEME_CHARS =
        "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+-."
    private const val URL_SPLIT_COMPONENT_COUNT = 5

    public fun urlparse(url: String): PyParsedUrl = parseInternal(url, allowParams = true)

    public fun urlparse(url: ByteArray): PyParsedUrlBytes =
        toBytesResult(parseInternal(bytesToLatin1String(url), allowParams = true))

    public fun urlsplit(url: String): PyParsedUrl = parseInternal(url, allowParams = false)

    public fun urlsplit(url: ByteArray): PyParsedUrlBytes =
        toBytesResult(parseInternal(bytesToLatin1String(url), allowParams = false))

    private fun bytesToLatin1String(bytes: ByteArray): String =
        CharArray(bytes.size) { idx -> (bytes[idx].toInt() and 0xFF).toChar() }.concatToString()

    private fun latin1StringToBytes(value: String): ByteArray =
        ByteArray(value.length) { idx -> value[idx].code.toByte() }

    private fun toBytesResult(parsed: PyParsedUrl): PyParsedUrlBytes =
        PyParsedUrlBytes(
            scheme = latin1StringToBytes(parsed.scheme),
            netloc = latin1StringToBytes(parsed.netloc),
            path = latin1StringToBytes(parsed.path),
            params = latin1StringToBytes(parsed.params),
            query = latin1StringToBytes(parsed.query),
            fragment = latin1StringToBytes(parsed.fragment),
            hostname = parsed.hostname?.let(::latin1StringToBytes),
            port = parsed.port,
        )

    /** Parse a query string into ordered `(name, value)` pairs, mirroring `urllib.parse.parse_qsl`. */
    public fun parseQsl(
        qs: String,
        keepBlankValues: Boolean = false,
    ): List<Pair<String, String>> {
        if (qs.isEmpty()) return emptyList()
        val out = ArrayList<Pair<String, String>>()
        for (part in qs.split('&', ';')) {
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            val (rawName, rawValue, hasEq) =
                if (eq < 0) {
                    Triple(part, "", false)
                } else {
                    Triple(part.substring(0, eq), part.substring(eq + 1), true)
                }
            if (hasEq && (rawValue.isNotEmpty() || keepBlankValues)) {
                out += percentDecode(rawName) to percentDecode(rawValue)
            } else if (!hasEq && keepBlankValues) {
                out += percentDecode(rawName) to ""
            }
        }
        return out
    }

    /** Encode mapping entries into an `application/x-www-form-urlencoded` query string. */
    public fun urlencode(query: Map<*, *>): String =
        query.entries.joinToString("&") { (k, v) ->
            "${percentEncode(k?.toString().orEmpty(), spaceAsPlus = true)}=${percentEncode(v?.toString().orEmpty(), spaceAsPlus = true)}"
        }

    /** Reconstruct a URL string from `(scheme, netloc, path, query, fragment)`, mirroring `urllib.parse.urlunsplit`. */
    public fun urlunsplit(
        scheme: String,
        netloc: String,
        path: String,
        query: String,
        fragment: String,
    ): String {
        val sb = StringBuilder()
        var resolvedPath = path
        if (netloc.isNotEmpty() || (scheme.isNotEmpty() && resolvedPath.startsWith("//"))) {
            if (resolvedPath.isNotEmpty() && !resolvedPath.startsWith('/')) {
                resolvedPath = "/$resolvedPath"
            }
            sb.append("//").append(netloc).append(resolvedPath)
        } else {
            sb.append(resolvedPath)
        }
        if (scheme.isNotEmpty()) {
            sb.insert(0, "$scheme:")
        }
        if (query.isNotEmpty()) {
            sb.append('?').append(query)
        }
        if (fragment.isNotEmpty()) {
            sb.append('#').append(fragment)
        }
        return sb.toString()
    }

    /** Reconstruct a URL string from a 5-element component list `[scheme, netloc, path, query, fragment]`. */
    public fun urlunsplit(parts: List<String>): String {
        require(parts.size == URL_SPLIT_COMPONENT_COUNT) {
            "urlunsplit expects 5 components, got ${parts.size}"
        }
        return urlunsplit(parts[0], parts[1], parts[2], parts[3], parts[4])
    }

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

private fun isUnreserved(ch: Char): Boolean =
    ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '-' || ch == '_' || ch == '.' || ch == '~'

private const val HEX_DIGITS = "0123456789ABCDEF"

internal fun percentEncode(
    text: String,
    spaceAsPlus: Boolean = false,
): String {
    val bytes = text.encodeToByteArray()
    val sb = StringBuilder(bytes.size)
    for (b in bytes) {
        val code = b.toInt() and 0xFF
        val ch = code.toChar()
        when {
            spaceAsPlus && ch == ' ' -> sb.append('+')
            isUnreserved(ch) -> sb.append(ch)
            else -> {
                sb.append('%')
                sb.append(HEX_DIGITS[code ushr 4])
                sb.append(HEX_DIGITS[code and 0x0F])
            }
        }
    }
    return sb.toString()
}

internal fun percentDecode(text: String): String {
    val bytes = ArrayList<Byte>(text.length)
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch == '%' && i + 2 < text.length) {
            val hi = text[i + 1].digitToIntOrNull(16)
            val lo = text[i + 2].digitToIntOrNull(16)
            if (hi != null && lo != null) {
                bytes += ((hi shl 4) or lo).toByte()
                i += 3
                continue
            }
        }
        val encoded = if (ch == '+') " ".encodeToByteArray() else ch.toString().encodeToByteArray()
        for (b in encoded) bytes += b
        i++
    }
    return bytes.toByteArray().decodeToString()
}

public fun pyUrlQuote(
    string: String,
    safe: String = "/",
): String {
    val safeCodes = safe.map { it.code }.toSet()
    val bytes = string.encodeToByteArray()
    val sb = StringBuilder(bytes.size)
    for (b in bytes) {
        val code = b.toInt() and 0xFF
        val ch = code.toChar()
        if (isUnreserved(ch) || code in safeCodes) {
            sb.append(ch)
        } else {
            sb.append('%')
            sb.append(HEX_DIGITS[code ushr 4])
            sb.append(HEX_DIGITS[code and 0x0F])
        }
    }
    return sb.toString()
}
