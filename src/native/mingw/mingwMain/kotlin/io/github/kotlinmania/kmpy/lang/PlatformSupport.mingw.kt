package io.github.kotlinmania.kmpy.lang

internal actual fun detectDefaultPlatformInfo(): PyPlatformInfo =
    PyPlatformInfo(
        sysPlatform = "win32",
        system = "Windows",
        machine = "AMD64",
    )
