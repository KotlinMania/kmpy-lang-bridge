package io.github.kotlinmania.kmpy.lang

internal actual fun detectDefaultPlatformInfo(): PyPlatformInfo {
    val osName = (System.getProperty("os.name") ?: "").lowercase()
    val arch = System.getProperty("os.arch") ?: ""
    val release = System.getProperty("os.version") ?: ""
    return when {
        "win" in osName ->
            PyPlatformInfo(
                sysPlatform = "win32",
                system = "Windows",
                release = release,
                machine = arch,
            )
        "mac" in osName || "darwin" in osName ->
            PyPlatformInfo(
                sysPlatform = "darwin",
                system = "Darwin",
                release = release,
                machine = arch,
            )
        else ->
            PyPlatformInfo(
                sysPlatform = "linux",
                system = "Linux",
                release = release,
                machine = arch,
            )
    }
}

internal actual fun platformSleepMillis(millis: Long) {
    Thread.sleep(millis)
}
