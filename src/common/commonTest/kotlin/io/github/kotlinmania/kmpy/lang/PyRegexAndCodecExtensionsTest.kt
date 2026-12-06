package io.github.kotlinmania.kmpy.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PyRegexAndCodecExtensionsTest {
    @Test
    fun verboseNamedGroupsSpanAndPosMatchingWork() {
        val posixVar =
            PyRegex.compile(
                """
                \$\{
                    (?P<name>[^\}:]*)
                    (?::-
                        (?P<default>[^\}]*)
                    )?
                \}
                """.trimIndent(),
                PyRegex.VERBOSE or PyRegex.UNICODE,
            )
        val matches = posixVar.finditer("pre-${'$'}{HOST:-localhost}/mid/${'$'}{PORT}-post")
        assertEquals(2, matches.size)
        assertEquals("HOST", matches[0]["name"])
        assertEquals("localhost", matches[0]["default"])
        assertEquals(listOf(4, 22), matches[0].span())
        assertEquals("PORT", matches[1].group("name"))
        assertNull(matches[1].group("default"))

        val singleQuoted = PyRegex.compile("'((?:\\\\.|[^'\\\\])*)'", PyRegex.DOTALL)
        val matched = PyRegex.match(singleQuoted, "  'line1\\nline2'", pos = 2)
        assertNotNull(matched)
        assertEquals("line1\\nline2", matched.group(1))
        assertNull(PyRegex.match(singleQuoted, "  'line1\\nline2'", pos = 0))

        val dotAllPattern = PyRegex.compile("a.b", PyRegex.DOTALL)
        assertNotNull(dotAllPattern.match("a\nb"))

        val unquotedKey = PyRegex.compile("([^=\\#\\s]+)")
        val keyMatch = unquotedKey.match("foo_bar=1")
        assertNotNull(keyMatch)
        assertEquals("foo_bar", keyMatch.group(1))
    }

    @Test
    fun codecsUnicodeEscapeAndStringIoWork() {
        assertEquals("a\nb\tc'd\"e\\", PyCodecs.decode("""a\nb\tc\'d\"e\\""", "unicode-escape"))
        assertEquals("é🎉", PyCodecs.decode("""\xe9\U0001f389""", "unicode-escape"))
        assertFailsWith<IllegalArgumentException> {
            PyCodecs.decode("hello", "unknown-encoding")
        }

        val buf = PyStringIO("first\nsecond")
        buf.pyUse { io ->
            assertEquals("first\n", io.readline())
            assertEquals("second", io.read())
            io.seek(0)
            assertEquals("first\nsecond", buf.getvalue())
            io.write("FIRST")
            assertEquals("FIRST\nsecond", buf.getvalue())
        }
    }
}
