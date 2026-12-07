package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PyResourcesAndCliTest {
    @Test
    fun importlibResourcesAndAtexitWork() {
        var initCount = 0
        PyImportlibResources.registerResourceProvider(
            anchor = "demo.pkg",
            path = "data/sample.txt",
            provider = { "hello-ascii\n" },
            filePath = "resource://demo.pkg/data/sample.txt",
        )
        val root = PyImportlibResources.files("demo.pkg") { initCount++ }
        assertEquals(1, initCount)
        val leaf = root.joinpath("data", "sample.txt")
        assertEquals("hello-ascii\n", leaf.readText(encoding = "ascii"))
        assertEquals("hello-ascii\n", leaf.readBytes().decodeToString())
        assertEquals("resource://demo.pkg/data/sample.txt", PyImportlibResources.asFile(leaf).enter())
        assertEquals("hello-ascii\n", PyImportlibResources.readText("demo.pkg", "data/sample.txt", encoding = "ascii"))

        PyImportlibResources.registerResource(anchor = "demo.pkg", path = "utf8.txt", contents = "héllo")
        assertFailsWith<IllegalArgumentException> {
            PyImportlibResources.files("demo.pkg").joinpath("utf8.txt").readText(encoding = "ascii")
        }

        val order = mutableListOf<String>()
        PyAtexit.register { order.add("first") }
        PyAtexit.register { order.add("second") }
        PyAtexit.runExitFuncs()
        assertEquals(listOf("second", "first"), order)
        PyAtexit.runExitFuncs()
        assertEquals(listOf("second", "first"), order)
    }

    @Test
    fun argparseHandlesFlagsMutexGroupsAndPositionals() {
        val parser = PyArgumentParser(prog = "demo")
        val group = parser.addMutuallyExclusiveGroup()
        group.addArgument("-e", "--encode", dest = "mode", action = "store_const", constValue = "encode")
        group.addArgument("-d", "--decode", dest = "mode", action = "store_const", constValue = "decode")
        parser.addArgument("-c", "--contents", action = "store_true")
        parser.addArgument("--strict", action = "store_true")
        parser.addArgument("--version", action = "version", version = "demo 1.0")
        parser.addArgument("domain", nargs = "*")

        val ns1 = parser.parseArgs(listOf("-c", "--encode", "example.com", "org"))
        assertEquals(true, ns1.get("contents"))
        assertEquals(false, ns1.get("strict"))
        assertEquals("encode", ns1.get("mode"))
        assertEquals(listOf("example.com", "org"), ns1.get("domain"))
        assertEquals(true, pyGetAttr(ns1, "contents"))
        assertFalse(ns1.pyGetAttrOrNull("strict") as Boolean)

        assertFailsWith<IllegalArgumentException> {
            parser.parseArgs(listOf("-e", "-d"))
        }
        val ver =
            assertFailsWith<PyArgparseExit> {
                parser.parseArgs(listOf("--version"))
            }
        assertTrue("demo 1.0" in ver.message.orEmpty())
    }
}
