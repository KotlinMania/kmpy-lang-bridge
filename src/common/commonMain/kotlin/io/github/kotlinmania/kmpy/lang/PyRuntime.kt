package io.github.kotlinmania.kmpy.lang

public class PyEnviron {
    private val overrides: MutableMap<String, String?> = LinkedHashMap()
    private var platformReader: ((String) -> String?)? = null

    public fun get(
        key: String,
        default: String? = null,
    ): String? {
        if (key in overrides) {
            return overrides[key] ?: default
        }
        return platformReader?.invoke(key) ?: default
    }

    public operator fun set(
        key: String,
        value: String,
    ) {
        overrides[key] = value
    }

    public fun remove(key: String): String? = overrides.remove(key)

    public fun clearOverrides() {
        overrides.clear()
    }

    public fun setPlatformReader(reader: ((String) -> String?)?) {
        platformReader = reader
    }

    public fun <R> withOverride(
        key: String,
        value: String?,
        block: () -> R,
    ): R {
        val hadPrevious = key in overrides
        val previous = overrides[key]
        overrides[key] = value
        return try {
            block()
        } finally {
            if (hadPrevious) {
                overrides[key] = previous
            } else {
                overrides.remove(key)
            }
        }
    }
}

public object PyOs {
    public val environ: PyEnviron = PyEnviron()

    public fun getenv(
        key: String,
        default: String? = null,
    ): String? = environ.get(key, default)
}

public object PyImportlibMetadata {
    private val versions: MutableMap<String, String> =
        mutableMapOf(
            "microsoft-teams-api" to "2.2.1",
            "microsoft-teams-apps" to "2.2.1",
            "microsoft-teams-common" to "2.2.1",
            "microsoft-teams-cards" to "2.2.1",
        )

    public fun version(distributionName: String): String =
        versions[distributionName]
            ?: throw IllegalArgumentException("PackageNotFoundError: No package metadata was found for $distributionName")

    public fun registerVersion(
        distributionName: String,
        version: String,
    ) {
        versions[distributionName] = version
    }
}
