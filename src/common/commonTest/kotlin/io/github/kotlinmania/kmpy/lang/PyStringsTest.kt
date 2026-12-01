package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class PyStringsTest {
    @Test
    fun pyToCamelPreservesFirstSegmentAndCapitalizesRest() {
        assertEquals("fooBarBaz", pyToCamel("foo_bar_baz"))
        assertEquals("from", pyToCamel("from_"))
        assertEquals("leading", pyToCamel("_leading"))
        assertEquals("already", pyToCamel("already"))
    }
}
