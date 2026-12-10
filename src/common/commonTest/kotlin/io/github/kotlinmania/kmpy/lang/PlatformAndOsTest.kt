package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlatformAndOsTest {
    @Test
    fun platformInfoAndOverrideWork() {
        val detected = PySys.platformInfo
        assertTrue(detected.sysPlatform.isNotEmpty())
        assertTrue(detected.system.isNotEmpty())
        assertEquals(detected.sysPlatform, PySys.platform)
        assertEquals(detected.system, PyPlatform.system())
        assertEquals("kmpy", PySys.implementation.name)

        val overrideInfo = PyPlatformInfo(sysPlatform = "win32", system = "Windows", release = "11", machine = "AMD64")
        PySys.withPlatformOverride(overrideInfo) {
            assertEquals("win32", PySys.platform)
            assertEquals("Windows", PyPlatform.system())
            assertEquals("11", PyPlatform.release())
            assertEquals("AMD64", PyPlatform.machine())
        }
        assertEquals(detected.sysPlatform, PySys.platform)
    }

    @Test
    fun sleepUsesHookAndRejectsNegative() {
        assertFailsWith<IllegalArgumentException> {
            PyTime.sleep(-0.1)
        }
        var capturedSeconds: Double? = null
        PyTime.withSleepHandler({ seconds -> capturedSeconds = seconds }) {
            PyTime.sleep(0.25)
        }
        assertEquals(0.25, capturedSeconds)
        // Zero sleep succeeds immediately on every target without blocking.
        PyTime.sleep(0.0)
    }

    @Test
    fun osFileSystemBackendAndRegexFullmatchWork() {
        assertFalse(PyOs.path.isfile("/etc/ssl/cert.pem"))
        assertFalse(PyOs.path.isdir("/etc/ssl/certs"))
        assertEquals(emptyList(), PyOs.listdir("/etc/ssl/certs"))

        val fakeFs =
            object : PyFileSystemBackend {
                override fun isFile(path: String): Boolean = path == "/etc/ssl/cert.pem"

                override fun isDir(path: String): Boolean = path == "/etc/ssl/certs"

                override fun listDir(path: String): List<String> =
                    if (path == "/etc/ssl/certs") listOf("deadbeef.0", "README") else emptyList()
            }

        PyOs.withFileSystemBackend(fakeFs) {
            assertTrue(PyOs.path.isfile("/etc/ssl/cert.pem"))
            assertTrue(PyOs.path.isdir("/etc/ssl/certs"))
            assertEquals(listOf("deadbeef.0", "README"), PyOs.listdir("/etc/ssl/certs"))
        }

        assertNotNull(PyRegex.fullmatch("""[0-9a-fA-F]{8}\.\d""", "deadbeef.0"))
        assertNull(PyRegex.fullmatch("""[0-9a-fA-F]{8}\.\d""", "README"))
    }
}
