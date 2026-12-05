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

public class PyJsonDecodeError(
    message: String,
    public val pos: Int,
) : IllegalArgumentException(message)

public fun pyJsonLoads(
    text: String,
    parseInt: ((String) -> Any?)? = null,
): Any? = JsonDecoder(text, parseInt).parseRoot()

private class JsonDecoder(
    private val src: String,
    private val parseInt: ((String) -> Any?)?,
) {
    private var index: Int = 0

    fun parseRoot(): Any? {
        skipWs()
        if (index >= src.length) {
            throw PyJsonDecodeError("Expecting value", 0)
        }
        val value = parseValue()
        skipWs()
        if (index < src.length) {
            throw PyJsonDecodeError("Extra data at position $index", index)
        }
        return value
    }

    private fun skipWs() {
        while (index < src.length) {
            val ch = src[index]
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n') {
                index++
            } else {
                break
            }
        }
    }

    private sealed interface JsonContainer {
        class Arr(
            val items: ArrayList<Any?> = ArrayList(),
        ) : JsonContainer

        class Obj(
            val map: LinkedHashMap<String, Any?> = LinkedHashMap(),
            var pendingKey: String = "",
        ) : JsonContainer
    }

    private fun readObjectKeyAndColon(obj: JsonContainer.Obj) {
        skipWs()
        if (index >= src.length || src[index] != '"') {
            throw PyJsonDecodeError("Expected property name at $index", index)
        }
        obj.pendingKey = parseString()
        skipWs()
        if (index >= src.length || src[index] != ':') {
            throw PyJsonDecodeError("Expected ':' at $index", index)
        }
        index++
    }

    private fun parseValue(): Any? {
        val stack = ArrayList<JsonContainer>()
        while (true) {
            skipWs()
            if (index >= src.length) {
                throw PyJsonDecodeError("Unexpected end of JSON at $index", index)
            }
            var completedValue: Any?
            when (src[index]) {
                '{' -> {
                    index++
                    skipWs()
                    if (index < src.length && src[index] == '}') {
                        index++
                        completedValue = LinkedHashMap<String, Any?>()
                    } else {
                        val obj = JsonContainer.Obj()
                        readObjectKeyAndColon(obj)
                        stack.add(obj)
                        continue
                    }
                }
                '[' -> {
                    index++
                    skipWs()
                    if (index < src.length && src[index] == ']') {
                        index++
                        completedValue = ArrayList<Any?>()
                    } else {
                        stack.add(JsonContainer.Arr())
                        continue
                    }
                }
                '"' -> completedValue = parseString()
                't' -> completedValue = parseLiteral("true", true)
                'f' -> completedValue = parseLiteral("false", false)
                'n' -> completedValue = parseLiteral("null", null)
                'I' -> completedValue = parseLiteral("Infinity", Double.POSITIVE_INFINITY)
                'N' -> completedValue = parseLiteral("NaN", Double.NaN)
                '-' ->
                    completedValue =
                        if (src.startsWith("-Infinity", index)) {
                            parseLiteral("-Infinity", Double.NEGATIVE_INFINITY)
                        } else {
                            parseNumber()
                        }
                else -> completedValue = parseNumber()
            }
            var needNextValue = false
            while (stack.isNotEmpty()) {
                val top = stack.last()
                when (top) {
                    is JsonContainer.Arr -> {
                        top.items += completedValue
                        skipWs()
                        if (index >= src.length) {
                            throw PyJsonDecodeError("Unterminated array at $index", index)
                        }
                        when (src[index]) {
                            ',' -> {
                                index++
                                needNextValue = true
                                break
                            }
                            ']' -> {
                                index++
                                completedValue = top.items
                                stack.removeAt(stack.lastIndex)
                            }
                            else -> throw PyJsonDecodeError("Expected ',' or ']' at $index", index)
                        }
                    }
                    is JsonContainer.Obj -> {
                        top.map[top.pendingKey] = completedValue
                        skipWs()
                        if (index >= src.length) {
                            throw PyJsonDecodeError("Unterminated object at $index", index)
                        }
                        when (src[index]) {
                            ',' -> {
                                index++
                                readObjectKeyAndColon(top)
                                needNextValue = true
                                break
                            }
                            '}' -> {
                                index++
                                completedValue = top.map
                                stack.removeAt(stack.lastIndex)
                            }
                            else -> throw PyJsonDecodeError("Expected ',' or '}' at $index", index)
                        }
                    }
                }
            }
            if (!needNextValue) {
                return completedValue
            }
        }
    }

    private fun parseLiteral(
        literal: String,
        value: Any?,
    ): Any? {
        if (!src.startsWith(literal, index)) {
            throw PyJsonDecodeError("Invalid literal at $index", index)
        }
        index += literal.length
        return value
    }

    private fun parseString(): String {
        index++
        val sb = StringBuilder()
        while (index < src.length) {
            val ch = src[index++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> sb.append(parseEscape())
                else -> {
                    if (ch.code < 0x20) {
                        throw PyJsonDecodeError("Control char in string at ${index - 1}", index - 1)
                    }
                    sb.append(ch)
                }
            }
        }
        throw PyJsonDecodeError("Unterminated string at $index", index)
    }

    private fun parseEscape(): Char {
        if (index >= src.length) {
            throw PyJsonDecodeError("Unterminated escape at $index", index)
        }
        return when (val esc = src[index++]) {
            '"' -> '"'
            '\\' -> '\\'
            '/' -> '/'
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> parseUnicodeEscape()
            else -> throw PyJsonDecodeError("Invalid escape '\\$esc' at ${index - 1}", index - 1)
        }
    }

    private fun parseUnicodeEscape(): Char {
        if (index + 4 > src.length) {
            throw PyJsonDecodeError("Incomplete unicode escape at $index", index)
        }
        val hex = src.substring(index, index + 4)
        index += 4
        return hex.toIntOrNull(16)?.toChar()
            ?: throw PyJsonDecodeError("Invalid unicode escape '\\u$hex' at ${index - 4}", index - 4)
    }

    private fun parseNumber(): Any {
        val start = index
        if (src[index] == '-') index++
        val intStart = index
        while (index < src.length && src[index] in '0'..'9') index++
        if (index == intStart) {
            throw PyJsonDecodeError("Invalid number at $start", start)
        }
        var isFloat = false
        if (index < src.length && src[index] == '.') {
            isFloat = true
            index++
            val fracStart = index
            while (index < src.length && src[index] in '0'..'9') index++
            if (index == fracStart) {
                throw PyJsonDecodeError("Invalid fraction at $start", start)
            }
        }
        if (index < src.length && (src[index] == 'e' || src[index] == 'E')) {
            isFloat = true
            index++
            if (index < src.length && (src[index] == '+' || src[index] == '-')) index++
            val expStart = index
            while (index < src.length && src[index] in '0'..'9') index++
            if (index == expStart) {
                throw PyJsonDecodeError("Invalid exponent at $start", start)
            }
        }
        val raw = src.substring(start, index)
        return if (isFloat) {
            raw.toDoubleOrNull() ?: throw PyJsonDecodeError("Invalid double at $start", start)
        } else if (parseInt != null) {
            parseInt.invoke(raw) ?: 0L
        } else {
            raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: throw PyJsonDecodeError("Invalid integer at $start", start)
        }
    }
}

public class PyHttpQueryParams internal constructor(
    private val pairs: List<Pair<String, String>>,
) {
    public constructor(raw: String = "") : this(parseRaw(raw))

    public fun getList(key: String): List<String> = pairs.filter { it.first == key }.map { it.second }

    public fun encode(): String =
        pairs.joinToString("&") { (k, v) -> "${percentEncode(k)}=${percentEncode(v)}" }

    public fun isEmpty(): Boolean = pairs.isEmpty()

    public fun items(): List<Pair<String, String>> = pairs.toList()

    override fun toString(): String = encode()

    override fun equals(other: Any?): Boolean = other is PyHttpQueryParams && pairs == other.pairs

    override fun hashCode(): Int = pairs.hashCode()

    public companion object {
        public fun from(raw: Any?): PyHttpQueryParams =
            when (raw) {
                null -> PyHttpQueryParams()
                is PyHttpQueryParams -> raw
                is String -> PyHttpQueryParams(parseRaw(raw))
                is ByteArray -> PyHttpQueryParams(parseRaw(raw.decodeToString()))
                is Map<*, *> -> fromMap(raw)
                is Iterable<*> -> fromIterable(raw)
                is Array<*> -> fromIterable(raw.toList())
                else -> throw IllegalArgumentException("Unsupported QueryParams input: $raw")
            }

        private fun fromMap(map: Map<*, *>): PyHttpQueryParams {
            val out = ArrayList<Pair<String, String>>()
            for ((k, v) in map.entries) {
                val key = k?.toString() ?: continue
                when (v) {
                    null -> Unit
                    is Iterable<*> -> {
                        for (item in v) {
                            if (item != null) out += key to formatScalar(item)
                        }
                    }
                    is Array<*> -> {
                        for (item in v) {
                            if (item != null) out += key to formatScalar(item)
                        }
                    }
                    else -> out += key to formatScalar(v)
                }
            }
            return PyHttpQueryParams(out)
        }

        private fun fromIterable(items: Iterable<*>): PyHttpQueryParams {
            val out = ArrayList<Pair<String, String>>()
            for (entry in items) {
                when (entry) {
                    is Pair<*, *> -> {
                        val k = entry.first?.toString() ?: continue
                        val v = entry.second ?: continue
                        out += k to formatScalar(v)
                    }
                    is List<*> -> {
                        if (entry.size == 2 && entry[0] != null && entry[1] != null) {
                            out += entry[0].toString() to formatScalar(entry[1]!!)
                        }
                    }
                }
            }
            return PyHttpQueryParams(out)
        }

        private fun formatScalar(value: Any): String = value.toString()

        private fun parseRaw(raw: String): List<Pair<String, String>> {
            val trimmed = raw.removePrefix("?")
            if (trimmed.isEmpty()) return emptyList()
            val out = ArrayList<Pair<String, String>>()
            for (part in trimmed.split('&')) {
                if (part.isEmpty()) continue
                val eq = part.indexOf('=')
                if (eq < 0) {
                    out += percentDecode(part) to ""
                } else {
                    out += percentDecode(part.substring(0, eq)) to percentDecode(part.substring(eq + 1))
                }
            }
            return out
        }
    }
}

public class PyHttpUrl(
    raw: String? = "",
) {
    private val normalized: String = raw.orEmpty()
    public val params: PyHttpQueryParams = PyHttpQueryParams(normalized.substringAfter('?', "").substringBefore('#'))

    public fun resolve(other: String): PyHttpUrl {
        if (normalized.isEmpty() || "://" in other) {
            return PyHttpUrl(other)
        }
        if (other.startsWith("?")) {
            return PyHttpUrl(normalized.substringBefore('?') + other)
        }
        val schemeEnd = normalized.indexOf("://")
        if (schemeEnd < 0) {
            return PyHttpUrl(normalized.trimEnd('/') + "/" + other.trimStart('/'))
        }
        val authorityStart = schemeEnd + 3
        val pathStart = normalized.indexOf('/', authorityStart)
        val origin = if (pathStart < 0) normalized else normalized.substring(0, pathStart)
        if (other.startsWith("/")) {
            return PyHttpUrl(origin + other)
        }
        val basePath = if (pathStart < 0) "/" else normalized.substring(pathStart).substringBefore('?')
        val dir = basePath.substringBeforeLast('/', "") + "/"
        return PyHttpUrl(origin + dir + other)
    }

    public fun withParams(extraParams: Any?): PyHttpUrl {
        val qp = PyHttpQueryParams.from(extraParams)
        if (qp.isEmpty()) return this
        val fragment = if ('#' in normalized) "#" + normalized.substringAfter('#') else ""
        val withoutFragment = normalized.substringBefore('#')
        val base = withoutFragment.substringBefore('?')
        val existing = withoutFragment.substringAfter('?', "")
        val combined =
            if (existing.isEmpty()) {
                qp.encode()
            } else {
                PyHttpQueryParams(PyHttpQueryParams(existing).items() + qp.items()).encode()
            }
        return PyHttpUrl("$base?$combined$fragment")
    }

    override fun toString(): String = normalized

    override fun equals(other: Any?): Boolean = other is PyHttpUrl && normalized == other.normalized

    override fun hashCode(): Int = normalized.hashCode()

    public companion object {
        public fun from(raw: Any?): PyHttpUrl =
            when (raw) {
                null -> PyHttpUrl("")
                is PyHttpUrl -> raw
                else -> PyHttpUrl(raw.toString())
            }
    }
}

public class PyHttpHeaders(
    initial: Map<String, String> = emptyMap(),
) {
    private val entries: MutableMap<String, String> = LinkedHashMap()

    init {
        for ((k, v) in initial) {
            entries[k.lowercase()] = v
        }
    }

    public operator fun get(name: String): String? = entries[name.lowercase()]

    public operator fun set(
        name: String,
        value: String,
    ) {
        entries[name.lowercase()] = value
    }

    public operator fun contains(name: String): Boolean = name.lowercase() in entries

    public fun items(): List<Pair<String, String>> = entries.entries.map { it.key to it.value }

    public fun toMap(): Map<String, String> = entries.toMap()

    public fun copy(): PyHttpHeaders = PyHttpHeaders(entries)

    override fun equals(other: Any?): Boolean = other is PyHttpHeaders && entries == other.entries

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = entries.toString()

    public companion object {
        public fun from(raw: Any?): PyHttpHeaders =
            when (raw) {
                null -> PyHttpHeaders()
                is PyHttpHeaders -> raw.copy()
                is Map<*, *> -> {
                    val map = LinkedHashMap<String, String>()
                    for ((k, v) in raw) {
                        if (k != null && v != null) map[k.toString()] = v.toString()
                    }
                    PyHttpHeaders(map)
                }
                else -> PyHttpHeaders()
            }
    }
}

public data class PyHttpTimeout(
    public val connect: Double? = null,
    public val read: Double? = null,
    public val write: Double? = null,
    public val pool: Double? = null,
) {
    public constructor(timeout: Double?) : this(timeout, timeout, timeout, timeout)

    public fun toExtensionMap(): Map<String, Double?> =
        mapOf("connect" to connect, "read" to read, "write" to write, "pool" to pool)

    public companion object {
        public fun from(raw: Any?): PyHttpTimeout =
            when (raw) {
                null -> PyHttpTimeout(null)
                is PyHttpTimeout -> raw
                is Number -> PyHttpTimeout(raw.toDouble())
                else -> PyHttpTimeout(null)
            }
    }
}

public data class PyHttpFilePart(
    public val filename: String?,
    public val content: Any?,
    public val contentType: String? = null,
    public val headers: Map<String, String> = emptyMap(),
)

public class PyHttpRequest(
    public val method: String,
    public val url: PyHttpUrl,
    public val headers: PyHttpHeaders = PyHttpHeaders(),
    public val content: ByteArray = ByteArray(0),
    public val extensions: Map<String, Any?> = emptyMap(),
) {
    public companion object {
        public fun build(
            method: String,
            url: String,
            baseUrl: PyHttpUrl? = null,
            headers: Map<String, String> = emptyMap(),
            params: Any? = null,
            content: Any? = null,
            data: Any? = null,
            files: Any? = null,
            json: Any? = null,
            timeout: PyHttpTimeout? = null,
            extensions: Map<String, Any?> = emptyMap(),
        ): PyHttpRequest {
            val resolvedUrl = (baseUrl?.resolve(url) ?: PyHttpUrl(url)).withParams(params)
            val reqHeaders = PyHttpHeaders(headers)
            val bodyBytes = encodeRequestBody(reqHeaders, content, data, files, json)
            val extMap = LinkedHashMap<String, Any?>()
            extMap.putAll(extensions)
            if (timeout != null) {
                extMap["timeout"] = timeout.toExtensionMap()
            }
            return PyHttpRequest(
                method = method.uppercase(),
                url = resolvedUrl,
                headers = reqHeaders,
                content = bodyBytes,
                extensions = extMap,
            )
        }
    }
}

public open class PyHttpStatusError(
    message: String,
    public val request: PyHttpRequest,
    public val response: PyHttpResponse,
) : RuntimeException(message)

public class PyHttpResponse(
    public val statusCode: Int,
    public val headers: PyHttpHeaders = PyHttpHeaders(),
    public val content: ByteArray = ByteArray(0),
    public var request: PyHttpRequest? = null,
) {
    public constructor(
        statusCode: Int,
        json: Any?,
        headers: Map<String, String> = emptyMap(),
        request: PyHttpRequest? = null,
    ) : this(
        statusCode = statusCode,
        headers =
            PyHttpHeaders(headers).also { h ->
                if ("content-type" !in h) h["content-type"] = "application/json"
            },
        content = pyJsonDumps(json).encodeToByteArray(),
        request = request,
    )

    public constructor(
        statusCode: Int,
        text: String,
        headers: Map<String, String> = emptyMap(),
        request: PyHttpRequest? = null,
    ) : this(
        statusCode = statusCode,
        headers = PyHttpHeaders(headers),
        content = text.encodeToByteArray(),
        request = request,
    )

    public val url: PyHttpUrl
        get() = request?.url ?: PyHttpUrl("")

    public val isSuccess: Boolean
        get() = statusCode in 200..299

    public val text: String
        get() = content.decodeToString()

    public var jsonDecoder: (Map<String, Any?>) -> Any? = { _ -> pyJsonLoads(text) }

    public fun json(kwargs: Map<String, Any?> = emptyMap()): Any? = jsonDecoder(kwargs)

    public fun raiseForStatus(): PyHttpResponse {
        if (statusCode >= 400) {
            val req = request ?: PyHttpRequest("GET", PyHttpUrl(""))
            throw PyHttpStatusError("HTTP $statusCode for ${req.url}", req, this)
        }
        return this
    }
}

public interface PyHttpTransport {
    public suspend fun handleAsyncRequest(request: PyHttpRequest): PyHttpResponse
}

public class PyHttpMockTransport(
    private val handler: (PyHttpRequest) -> PyHttpResponse,
) : PyHttpTransport {
    override suspend fun handleAsyncRequest(request: PyHttpRequest): PyHttpResponse = handler(request)
}

public class PyHttpTransportNotConfiguredException(
    message: String,
) : UnsupportedOperationException(message)

public open class PyHttpAsyncClient(
    baseUrl: Any? = "",
    headers: Any? = emptyMap<String, String>(),
    timeout: Any? = null,
    private val transport: PyHttpTransport? = null,
    public var eventHooks: Map<String, List<Any>> = emptyMap(),
) {
    public val baseUrl: PyHttpUrl = PyHttpUrl.from(baseUrl)
    public val headers: PyHttpHeaders = PyHttpHeaders.from(headers)
    public val timeout: PyHttpTimeout = PyHttpTimeout.from(timeout)
    public var isClosed: Boolean = false

    public suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>? = null,
        params: Any? = null,
        content: Any? = null,
        data: Any? = null,
        files: Any? = null,
        json: Any? = null,
        kwargs: Map<String, Any?> = emptyMap(),
    ): PyHttpResponse {
        val mergedHeaders = LinkedHashMap<String, String>()
        for ((k, v) in this.headers.items()) {
            mergedHeaders[k] = v
        }
        if (headers != null) {
            for ((k, v) in headers) {
                mergedHeaders[k] = v
            }
        }
        val reqTimeout = kwargs["timeout"]?.let { PyHttpTimeout.from(it) } ?: this.timeout
        val reqExtensions =
            (kwargs["extensions"] as? Map<*, *>)
                ?.entries
                ?.associate { (k, v) -> k.toString() to v }
                .orEmpty()
        val req =
            PyHttpRequest.build(
                method = method,
                url = url,
                baseUrl = baseUrl,
                headers = mergedHeaders,
                params = params,
                content = content,
                data = data,
                files = files,
                json = json,
                timeout = reqTimeout,
                extensions = reqExtensions,
            )
        for (hook in eventHooks["request"].orEmpty()) {
            invokeEventHook(hook, req)
        }
        val activeTransport =
            transport ?: throw PyHttpTransportNotConfiguredException(
                "No PyHttpTransport configured on PyHttpAsyncClient for ${req.method} ${req.url}",
            )
        val response = activeTransport.handleAsyncRequest(req)
        if (response.request == null) {
            response.request = req
        }
        for (hook in eventHooks["response"].orEmpty()) {
            invokeEventHook(hook, response)
        }
        return response
    }

    public suspend fun aclose() {
        isClosed = true
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun invokeEventHook(
        hook: Any,
        target: Any,
    ) {
        (hook as suspend (Any) -> Unit).invoke(target)
    }
}

private const val MULTIPART_BOUNDARY = "kmpy-boundary-7f3a9c2e"

private fun encodeRequestBody(
    reqHeaders: PyHttpHeaders,
    content: Any?,
    data: Any?,
    files: Any?,
    json: Any?,
): ByteArray {
    if (json != null) {
        if ("content-type" !in reqHeaders) reqHeaders["content-type"] = "application/json"
        return pyJsonDumps(json).encodeToByteArray()
    }
    if (files != null) {
        reqHeaders["content-type"] = "multipart/form-data; boundary=$MULTIPART_BOUNDARY"
        return encodeMultipartBody(data, files)
    }
    if (data != null) {
        if (data is Map<*, *>) {
            if ("content-type" !in reqHeaders) {
                reqHeaders["content-type"] = "application/x-www-form-urlencoded"
            }
            return PyHttpQueryParams.from(data).encode().encodeToByteArray()
        }
        return readContentBytes(data)
    }
    if (content != null) {
        return readContentBytes(content)
    }
    return ByteArray(0)
}

private fun readContentBytes(content: Any?): ByteArray =
    when (content) {
        null -> ByteArray(0)
        is ByteArray -> content
        is String -> content.encodeToByteArray()
        is PyByteSource -> content.read()
        is Iterable<*> -> {
            val out = ArrayList<Byte>()
            for (chunk in content) {
                val bytes = readContentBytes(chunk)
                for (b in bytes) out += b
            }
            out.toByteArray()
        }
        else -> content.toString().encodeToByteArray()
    }

private fun encodeMultipartBody(
    data: Any?,
    files: Any?,
): ByteArray {
    val sb = StringBuilder()
    if (data is Map<*, *>) {
        for ((k, v) in data) {
            if (k == null || v == null) continue
            appendFormField(sb, k.toString(), v.toString())
        }
    }
    for ((fieldName, fileSpec) in collectFileEntries(files)) {
        val part = normalizeFilePart(fileSpec)
        sb.append("--").append(MULTIPART_BOUNDARY).append("\r\n")
        sb.append("Content-Disposition: form-data; name=\"").append(fieldName).append('"')
        if (part.filename != null) {
            sb.append("; filename=\"").append(part.filename).append('"')
        }
        sb.append("\r\n")
        if (part.contentType != null) {
            sb.append("Content-Type: ").append(part.contentType).append("\r\n")
        }
        for ((hk, hv) in part.headers) {
            sb
                .append(hk)
                .append(": ")
                .append(hv)
                .append("\r\n")
        }
        sb.append("\r\n")
        sb.append(readContentBytes(part.content).decodeToString())
        sb.append("\r\n")
    }
    sb.append("--").append(MULTIPART_BOUNDARY).append("--\r\n")
    return sb.toString().encodeToByteArray()
}

private fun appendFormField(
    sb: StringBuilder,
    name: String,
    value: String,
) {
    sb.append("--").append(MULTIPART_BOUNDARY).append("\r\n")
    sb.append("Content-Disposition: form-data; name=\"").append(name).append("\"\r\n\r\n")
    sb.append(value).append("\r\n")
}

private fun collectFileEntries(files: Any?): List<Pair<String, Any?>> =
    when (files) {
        is Map<*, *> -> files.entries.mapNotNull { (k, v) -> k?.toString()?.let { it to v } }
        is Iterable<*> ->
            files.mapNotNull { entry ->
                when (entry) {
                    is Pair<*, *> -> entry.first?.toString()?.let { it to entry.second }
                    is List<*> -> if (entry.size == 2 && entry[0] != null) entry[0].toString() to entry[1] else null
                    else -> null
                }
            }
        else -> emptyList()
    }

private fun normalizeFilePart(raw: Any?): PyHttpFilePart =
    when (raw) {
        is PyHttpFilePart -> raw
        is Pair<*, *> -> PyHttpFilePart(filename = raw.first as? String, content = raw.second)
        is Triple<*, *, *> ->
            PyHttpFilePart(
                filename = raw.first as? String,
                content = raw.second,
                contentType = raw.third as? String,
            )
        is List<*> -> normalizeFileTupleList(raw)
        else -> PyHttpFilePart(filename = null, content = raw)
    }

private fun normalizeFileTupleList(tuple: List<*>): PyHttpFilePart =
    PyHttpFilePart(
        filename = tuple.getOrNull(0) as? String,
        content = tuple.getOrNull(1),
        contentType = tuple.getOrNull(2) as? String,
        headers =
            (tuple.getOrNull(3) as? Map<*, *>)
                ?.entries
                ?.associate { (k, v) -> k.toString() to v.toString() }
                .orEmpty(),
    )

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

private fun isUnreserved(ch: Char): Boolean =
    ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '-' || ch == '_' || ch == '.' || ch == '~'

private const val HEX_DIGITS = "0123456789ABCDEF"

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
