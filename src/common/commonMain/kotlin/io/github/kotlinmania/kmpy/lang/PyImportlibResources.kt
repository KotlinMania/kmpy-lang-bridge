package io.github.kotlinmania.kmpy.lang

public class PyTraversable(
    public val anchor: String,
    public val resourcePath: String,
) {
    public fun joinpath(vararg descendants: String): PyTraversable {
        val parts = ArrayList<String>()
        if (resourcePath.isNotEmpty()) {
            parts.addAll(resourcePath.split('/').filter { it.isNotEmpty() })
        }
        for (segment in descendants) {
            parts.addAll(segment.split('/').filter { it.isNotEmpty() })
        }
        return PyTraversable(anchor = anchor, resourcePath = parts.joinToString("/"))
    }

    public fun readText(encoding: String = "utf-8"): String =
        PyImportlibResources.readText(anchor = anchor, resource = resourcePath, encoding = encoding)

    public fun readBytes(): ByteArray = readText(encoding = "utf-8").encodeToByteArray()

    override fun toString(): String =
        PyImportlibResources.resolvePath(anchor = anchor, resource = resourcePath)
}

public class PyResourceFileContext(
    private val resolvedPath: String,
) : PyContextManager<String> {
    override fun enter(): String = resolvedPath

    override fun exit() {}

    public fun exit(
        excType: Any?,
        excValue: Any?,
        traceback: Any?,
    ): Boolean {
        if (excType == null && excValue == null && traceback == null) {
            return false
        }
        return false
    }
}

public object PyImportlibResources {
    private data class RegisteredResource(
        val provider: () -> String,
        val filePath: String?,
    )

    private val resources: MutableMap<String, RegisteredResource> = linkedMapOf()

    private fun normalizeKey(
        anchor: String,
        path: String,
    ): String {
        val cleanAnchor = anchor.trim().trim('/')
        val cleanPath = path.split('/').filter { it.isNotEmpty() }.joinToString("/")
        return if (cleanPath.isEmpty()) cleanAnchor else "$cleanAnchor/$cleanPath"
    }

    private fun defaultVirtualPath(
        anchor: String,
        resource: String,
    ): String = "resource://${normalizeKey(anchor, resource)}"

    public fun registerResource(
        anchor: String,
        path: String,
        contents: String,
        filePath: String? = null,
    ) {
        resources[normalizeKey(anchor, path)] =
            RegisteredResource(
                provider = { contents },
                filePath = filePath,
            )
    }

    public fun registerResourceProvider(
        anchor: String,
        path: String,
        provider: () -> String,
        filePath: String? = null,
    ) {
        resources[normalizeKey(anchor, path)] =
            RegisteredResource(
                provider = provider,
                filePath = filePath,
            )
    }

    public fun files(
        anchor: String,
        onInit: (() -> Unit)? = null,
    ): PyTraversable {
        onInit?.invoke()
        return PyTraversable(anchor = anchor, resourcePath = "")
    }

    public fun asFile(traversable: PyTraversable): PyResourceFileContext {
        val path = resolvePath(traversable.anchor, traversable.resourcePath)
        return PyResourceFileContext(path)
    }

    public fun readText(
        anchor: String,
        resource: String,
        encoding: String = "utf-8",
    ): String {
        val key = normalizeKey(anchor, resource)
        val entry =
            resources[key]
                ?: throw IllegalArgumentException("FileNotFoundError: No registered resource '$key'")
        val text = entry.provider()
        val normalizedEncoding = encoding.lowercase().replace('_', '-')
        if (normalizedEncoding == "ascii" || normalizedEncoding == "us-ascii") {
            val bytes = text.encodeToByteArray()
            for (raw in bytes) {
                if ((raw.toInt() and 0xFF) > 0x7F) {
                    throw IllegalArgumentException(
                        "UnicodeDecodeError: 'ascii' codec can't decode resource '$key'",
                    )
                }
            }
        }
        return text
    }

    public fun path(
        anchor: String,
        resource: String,
    ): PyResourceFileContext = PyResourceFileContext(resolvePath(anchor, resource))

    internal fun resolvePath(
        anchor: String,
        resource: String,
    ): String {
        val key = normalizeKey(anchor, resource)
        val registered = resources[key]
        return registered?.filePath ?: defaultVirtualPath(anchor, resource)
    }
}
