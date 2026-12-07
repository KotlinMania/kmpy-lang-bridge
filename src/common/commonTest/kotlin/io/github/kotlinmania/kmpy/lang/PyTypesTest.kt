package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PyTypesTest {
    @Test
    fun callableDescriptorsAndAttributesWork() {
        val modRef = PyModuleRef("math")
        val builtinPred = PyBuiltinMethodPredicate(modRef, "isfinite") { (it as Number).toDouble().isFinite() }
        val builtinAny: Any = builtinPred
        assertTrue(builtinAny is PyBuiltinMethodType)
        assertTrue(builtinPred(1.5))
        assertFalse(builtinPred(Double.POSITIVE_INFINITY))
        assertEquals("isfinite", pyAttrName(builtinPred))
        assertEquals("math", pyAttrName(pyAttrSelf(builtinPred)))
        assertEquals("math", pyAttrName(pyGetAttr(builtinPred, "__self__")))

        val methodDesc =
            PyMethodDescriptorPredicate("isascii", "str.isascii") { v ->
                (v as String).all { ch -> ch.code < 128 }
            }
        val descAny: Any = methodDesc
        assertTrue(descAny is PyMethodDescriptorType)
        assertTrue(methodDesc("abc"))
        assertEquals("isascii", pyAttrName(methodDesc))
        assertEquals("str.isascii", pyAttrQualName(methodDesc))
        assertNull(pyAttrSelf(methodDesc))

        val namedPred = PyNamedPredicate("bool") { pyTruth(it) }
        assertTrue(namedPred(1))
        assertEquals("bool", pyAttrName(namedPred))

        assertEquals("Ellipsis", PyEllipsis.toString())
        val londonTz = PyTimezone(PyTimedelta(hours = 0.0), name = "Europe/London")
        val dtEarlier = PyDatetime(2000, 1, 1, tzinfo = londonTz)
        val dtLater = PyDatetime(2000, 1, 2, tzinfo = PyTimezone.UTC)
        assertEquals("Europe/London", londonTz.tzname())
        assertEquals("Europe/London", dtEarlier.tzname())
        assertEquals("UTC", dtLater.tzname())
        assertTrue(dtEarlier < dtLater)
    }
}
