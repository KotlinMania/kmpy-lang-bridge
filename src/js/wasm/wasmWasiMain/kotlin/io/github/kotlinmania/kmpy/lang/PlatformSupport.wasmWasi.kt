package io.github.kotlinmania.kmpy.lang

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

internal actual fun detectDefaultPlatformInfo(): PyPlatformInfo =
    PyPlatformInfo(
        sysPlatform = "wasi",
        system = "WASI",
    )

internal actual fun platformSleepMillis(millis: Long) {
    val mark = TimeSource.Monotonic.markNow()
    val target = millis.milliseconds
    while (mark.elapsedNow() < target) {
        // Monotonic busy wait on WasmWasi when no handler override is active.
    }
}
