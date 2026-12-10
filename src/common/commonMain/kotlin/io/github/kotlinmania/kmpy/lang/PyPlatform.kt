package io.github.kotlinmania.kmpy.lang

public data class PyPlatformInfo(
    public val sysPlatform: String,
    public val system: String,
    public val release: String = "",
    public val machine: String = "",
)

public object PyPlatform {
    public val info: PyPlatformInfo
        get() = PySys.platformInfo

    public fun system(): String = info.system

    public fun release(): String = info.release

    public fun machine(): String = info.machine
}

internal expect fun detectDefaultPlatformInfo(): PyPlatformInfo

internal expect fun platformSleepMillis(millis: Long)
