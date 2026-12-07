package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PyStringsTest {
    @Test
    fun pyStringHelpersHandleWhitespaceFindAndRSplit() {
        assertEquals(listOf("foo", "bar", "baz"), pySplitWhitespace("  foo\tbar\n baz  "))
        assertTrue(" \t\n".pyIsSpace())
        assertFalse(" a ".pyIsSpace())
        assertEquals(3, "foobar".pyFind("bar"))
        assertEquals(listOf("a:b", "c"), "a:b:c".pyRSplit(":", maxsplit = 1))
    }
}
