package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class PyTypingTest {
    @Test
    fun annotatedFlatteningAndOriginArgsWork() {
        val base = pyAnnotated("int", "gt4", "doc")
        assertSame(PyAnnotatedOrigin, pyGetOrigin(base))
        assertEquals(listOf("int", "gt4", "doc"), pyGetArgs(base))

        val nested = pyAnnotated(base, "lt10")
        assertEquals("int", nested.origin)
        assertEquals(listOf("gt4", "doc", "lt10"), nested.metadata)
        assertSame(PyAnnotatedOrigin, pyGetOrigin(nested))
        assertEquals(listOf("int", "gt4", "doc", "lt10"), pyGetArgs(nested))

        val alias = pyAnnotated("NumericType", "isinf")
        val specialized = alias[nested]
        assertEquals("int", specialized.origin)
        assertEquals(listOf("gt4", "doc", "lt10", "isinf"), specialized.metadata)
        assertNull(pyGetOrigin("not-annotated"))
        assertEquals(emptyList<Any?>(), pyGetArgs("not-annotated"))
    }
}
