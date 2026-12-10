package io.github.kotlinmania.kmpy.lang

internal actual fun detectDefaultPlatformInfo(): PyPlatformInfo =
    PyPlatformInfo(
        sysPlatform = "linux",
        system = "Linux",
    )
