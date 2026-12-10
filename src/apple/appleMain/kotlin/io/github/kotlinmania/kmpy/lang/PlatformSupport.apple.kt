package io.github.kotlinmania.kmpy.lang

internal actual fun detectDefaultPlatformInfo(): PyPlatformInfo =
    PyPlatformInfo(
        sysPlatform = "darwin",
        system = "Darwin",
        machine = "arm64",
    )
