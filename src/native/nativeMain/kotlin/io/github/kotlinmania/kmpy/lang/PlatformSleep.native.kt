package io.github.kotlinmania.kmpy.lang

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

internal actual fun platformSleepMillis(millis: Long) {
    runBlocking {
        delay(millis)
    }
}
