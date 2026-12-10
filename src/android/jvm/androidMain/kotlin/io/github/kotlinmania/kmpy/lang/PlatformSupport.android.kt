package io.github.kotlinmania.kmpy.lang

internal actual fun detectDefaultPlatformInfo(): PyPlatformInfo =
    PyPlatformInfo(
        sysPlatform = "linux",
        system = "Linux",
        release = System.getProperty("os.version") ?: "",
        machine = System.getProperty("os.arch") ?: "",
    )

internal actual fun platformSleepMillis(millis: Long) {
    Thread.sleep(millis)
}
