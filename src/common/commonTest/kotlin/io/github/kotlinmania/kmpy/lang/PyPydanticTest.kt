package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private enum class SampleKind(
    override val value: String,
) : PyValueEnum<String> {
    ALPHA("alpha"),
    BETA("beta"),
}

private data class SampleChild(
    val title: String,
) : PyModelDumpable {
    override fun modelDump(
        byAlias: Boolean,
        excludeNone: Boolean,
    ): Map<String, Any?> = mapOf("title" to title)

    companion object {
        fun modelValidate(data: Map<String, Any?>): SampleChild {
            val (present, rawTitle) = pyLookupField(data, "title")
            if (!present) throw PyValidationException("Missing required field: title")
            return SampleChild(title = pyRequireString(rawTitle, "title"))
        }
    }
}

private data class SampleOtherChild(
    val code: Int,
) : PyModelDumpable {
    override fun modelDump(
        byAlias: Boolean,
        excludeNone: Boolean,
    ): Map<String, Any?> = mapOf("code" to code)

    companion object {
        fun modelValidate(data: Map<String, Any?>): SampleOtherChild {
            val (present, rawCode) = pyLookupField(data, "code")
            if (!present) throw PyValidationException("Missing required field: code")
            return SampleOtherChild(code = pyRequireInt(rawCode, "code"))
        }
    }
}

private data class SampleTypedModel(
    val type: String,
) : PyModelDumpable {
    override fun modelDump(
        byAlias: Boolean,
        excludeNone: Boolean,
    ): Map<String, Any?> = mapOf("type" to type)
}

class PyPydanticTest {
    @Test
    fun aliasNameAndLookupHandlePrefixDunderAndCamelCase() {
        assertEquals("@type", pyAliasName("at_type"))
        assertEquals("from", pyAliasName("from_"))
        assertEquals("replyToId", pyAliasName("reply_to_id"))

        val byAlias = mapOf("replyToId" to "msg-1")
        val (foundAlias, aliasValue) = pyLookupField(byAlias, "reply_to_id")
        assertTrue(foundAlias)
        assertEquals("msg-1", aliasValue)

        val byRaw = mapOf("reply_to_id" to "msg-2")
        val (foundRaw, rawValue) = pyLookupField(byRaw, "reply_to_id")
        assertTrue(foundRaw)
        assertEquals("msg-2", rawValue)

        val (missing, nullVal) = pyLookupField(byRaw, "missing_key")
        assertFalse(missing)
        assertNull(nullVal)
    }

    @Test
    fun primitiveEnumAndModelCoercionAndFailures() {
        assertEquals("ok", pyRequireString("ok", "s"))
        assertEquals(7, pyRequireInt(7, "n"))
        assertEquals(true, pyRequireBool(true, "b"))
        assertEquals(2.5, pyRequireDouble(2.5, "d"))
        assertEquals(SampleKind.BETA, pyRequireEnum(SampleKind.entries, "beta", "kind", "SampleKind"))
        assertEquals(SampleKind.ALPHA, pyRequireEnum(SampleKind.entries, SampleKind.ALPHA, "kind", "SampleKind"))

        val child = pyRequireModel(mapOf("title" to "hi"), "child", "SampleChild", SampleChild::modelValidate)
        assertEquals(SampleChild("hi"), child)
        assertEquals(mapOf("title" to "hi"), pyDumpValue(child, byAlias = true, excludeNone = true))
        assertEquals("beta", pyDumpValue(SampleKind.BETA, byAlias = false, excludeNone = false))

        assertFailsWith<PyValidationException> { pyRequireString(42, "s") }
        assertFailsWith<PyValidationException> { pyRequireInt("bad", "n") }
        assertFailsWith<PyValidationException> { pyRequireBool(1, "b") }
        assertFailsWith<PyValidationException> { pyRequireEnum(SampleKind.entries, "gamma", "kind", "SampleKind") }
        assertFailsWith<PyValidationException> { pyRequireModel("bad", "child", "SampleChild", SampleChild::modelValidate) }
    }

    @Test
    fun enumOrStringCoercesKnownValuesAndPreservesUnknownStrings() {
        assertEquals(SampleKind.ALPHA, pyRequireEnumOrString(SampleKind.entries, SampleKind.ALPHA, "kind", "SampleKind"))
        assertEquals(SampleKind.BETA, pyRequireEnumOrString(SampleKind.entries, "beta", "kind", "SampleKind"))
        assertEquals("futureKind", pyRequireEnumOrString(SampleKind.entries, "futureKind", "kind", "SampleKind"))
        assertNull(pyOptionalEnumOrString(SampleKind.entries, null, "kind", "SampleKind"))
        assertEquals(SampleKind.BETA, pyOptionalEnumOrString(SampleKind.entries, "beta", "kind", "SampleKind"))
        assertEquals("futureKind", pyOptionalEnumOrString(SampleKind.entries, "futureKind", "kind", "SampleKind"))

        assertFailsWith<PyValidationException> {
            pyRequireEnumOrString(SampleKind.entries, null, "kind", "SampleKind")
        }
        assertFailsWith<PyValidationException> {
            pyRequireEnumOrString(SampleKind.entries, 42, "kind", "SampleKind")
        }
    }

    @Test
    fun literalStringModelUnion2AndPyGetAttrWorkAsExpected() {
        val allowed = listOf("start", "stop")
        assertEquals("start", pyRequireLiteralString("start", "planType", allowed))
        assertNull(pyOptionalLiteralString(null, "planType", allowed))
        assertEquals("stop", pyOptionalLiteralString("stop", "planType", allowed))
        assertFailsWith<PyValidationException> {
            pyRequireLiteralString("unknown", "planType", allowed)
        }

        val first =
            pyRequireModelUnion2(
                mapOf("title" to "hi"),
                "item",
                "SampleChild | SampleOtherChild",
                SampleChild::modelValidate,
                SampleOtherChild::modelValidate,
            )
        assertEquals(SampleChild("hi"), first)

        val second =
            pyOptionalModelUnion2(
                mapOf("code" to 7),
                "item",
                "SampleChild | SampleOtherChild",
                SampleChild::modelValidate,
                SampleOtherChild::modelValidate,
            )
        assertEquals(SampleOtherChild(7), second)
        assertNull(
            pyOptionalModelUnion2(
                null,
                "item",
                "SampleChild | SampleOtherChild",
                SampleChild::modelValidate,
                SampleOtherChild::modelValidate,
            ),
        )
        assertFailsWith<PyValidationException> {
            pyRequireModelUnion2(
                mapOf("other" to true),
                "item",
                "SampleChild | SampleOtherChild",
                SampleChild::modelValidate,
                SampleOtherChild::modelValidate,
            )
        }

        val typed = SampleTypedModel("customType")
        assertEquals("customType", pyGetAttr(typed, "type"))
        assertEquals("fallback", pyGetAttr(typed, "missing", defaultValue = "fallback"))
    }
}
