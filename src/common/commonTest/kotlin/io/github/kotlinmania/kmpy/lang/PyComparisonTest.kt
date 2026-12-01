package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PyComparisonTest {
    private class Opaque(
        override val pyType: PyType,
    ) : PyObject

    private class Operand(
        override val pyType: PyType,
        private val label: String,
        private val trace: MutableList<String>,
        private val slot: (PyCompareOp, PyObject) -> PyComparison,
    ) : PyRichComparison {
        override fun pyCompare(op: PyCompareOp, other: PyObject): PyComparison {
            trace += "$label:${op.name}"
            return slot(op, other)
        }
    }

    @Test
    fun reflectedLessThanReachesRightGreaterThan() {
        val trace = mutableListOf<String>()
        val number = Operand(PyType("Number"), "number", trace) { _, _ -> PyComparison.Declined }
        val infinity =
            Operand(PyType("Infinity"), "infinity", trace) { op, other ->
                assertEquals(PyCompareOp.GT, op)
                assertSame(number, other)
                PyComparison.Value(true)
            }
        assertEquals(true, pyCompare(number, PyCompareOp.LT, infinity))
        assertEquals(listOf("number:LT", "infinity:GT"), trace)
    }

    @Test
    fun falseIsAResultAndDoesNotReflect() {
        val trace = mutableListOf<String>()
        val type = PyType("A")
        val left = Operand(type, "left", trace) { _, _ -> PyComparison.Value(false) }
        val right = Operand(type, "right", trace) { _, _ -> error("Reflected hook must not run") }
        assertEquals(false, pyCompare(left, PyCompareOp.LT, right))
        assertEquals(listOf("left:LT"), trace)
    }

    @Test
    fun strictRightSubtypeGetsFirstRefusalWithoutSecondCall() {
        val trace = mutableListOf<String>()
        val base = PyType("Base")
        val intermediate = PyType("Intermediate", listOf(base))
        val child = PyType("Child", listOf(PyType("Mixin"), intermediate))
        val left = Operand(base, "left", trace) { _, _ -> PyComparison.Value("base answer") }
        val right = Operand(child, "right", trace) { _, _ -> PyComparison.Declined }
        assertEquals("base answer", pyCompare(left, PyCompareOp.LE, right))
        assertEquals(listOf("right:GE", "left:LE"), trace)
        assertTrue(child.isStrictSubtypeOf(base))
        assertFalse(base.isStrictSubtypeOf(base))
    }

    @Test
    fun strictRightSubtypeCanAnswerBeforeLeftRuns() {
        val trace = mutableListOf<String>()
        val base = PyType("Base")
        val child = PyType("Child", listOf(base))
        val left = Operand(base, "left", trace) { _, _ -> error("Left hook must not run") }
        val right = Operand(child, "right", trace) { _, _ -> PyComparison.Value(true) }
        assertEquals(true, pyCompare(left, PyCompareOp.NE, right))
        assertEquals(listOf("right:NE"), trace)
    }

    @Test
    fun equalityFallbackUsesObjectIdentityNotTypeOrStructuralEquality() {
        val type = PyType("Opaque")
        val first = Opaque(type)
        val second = Opaque(type)
        assertEquals(true, pyCompare(first, PyCompareOp.EQ, first))
        assertEquals(false, pyCompare(first, PyCompareOp.NE, first))
        assertEquals(false, pyCompare(first, PyCompareOp.EQ, second))
        assertEquals(true, pyCompare(first, PyCompareOp.NE, second))
    }

    @Test
    fun twoDeclinesRaiseForOrderingEvenWithTheSameType() {
        val trace = mutableListOf<String>()
        val type = PyType("Sample")
        val left = Operand(type, "left", trace) { _, _ -> PyComparison.Declined }
        val right = Operand(type, "right", trace) { _, _ -> PyComparison.Declined }
        val error = assertFailsWith<PyTypeError> { pyCompare(left, PyCompareOp.GT, right) }
        assertEquals("'>' not supported between instances of 'Sample' and 'Sample'", error.message)
        assertEquals(listOf("left:GT", "right:LT"), trace)
    }

    @Test
    fun arbitraryValuesAndNullAreReturnedWithoutTruthConversion() {
        val trace = mutableListOf<String>()
        val type = PyType("A")
        val marker = Opaque(type)
        val left =
            Operand(type, "left", trace) { op, _ ->
                PyComparison.Value(if (op == PyCompareOp.LT) marker else null)
            }
        assertSame(marker, pyCompare(left, PyCompareOp.LT, marker))
        assertNull(pyCompare(left, PyCompareOp.EQ, marker))
    }

    @Test
    fun equalNamesDoNotCreateSubtypeIdentity() {
        val first = PyType("Same")
        val second = PyType("Same")
        assertFalse(first.isStrictSubtypeOf(second))
        assertTrue(PyType("Child", listOf(first)).isStrictSubtypeOf(first))
        assertFalse(PyType("Child", listOf(first)).isStrictSubtypeOf(second))
    }
}
