package io.github.kotlinmania.kmpy.lang

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

internal actual fun detectDefaultPlatformInfo(): PyPlatformInfo =
    PyPlatformInfo(
        sysPlatform = "linux",
        system = "Linux",
    )

internal actual fun platformSleepMillis(millis: Long) {
    val mark = TimeSource.Monotonic.markNow()
    val target = millis.milliseconds
    while (mark.elapsedNow() < target) {
        // Monotonic busy wait on JS/WasmJs when no handler override is active.
    }
}
