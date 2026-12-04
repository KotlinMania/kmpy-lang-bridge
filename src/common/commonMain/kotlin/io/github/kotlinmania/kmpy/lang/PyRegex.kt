package io.github.kotlinmania.kmpy.lang

public class PyRegexMatch internal constructor(
    private val source: String,
    private val result: MatchResult,
) {
    public fun group(index: Int = 0): String? {
        if (index < 0 || index >= result.groupValues.size) {
            throw IndexOutOfBoundsException("no such group: $index")
        }
        return result.groups[index]?.value
    }

    public fun groups(default: String? = null): List<String?> =
        (1 until result.groupValues.size).map { idx -> result.groups[idx]?.value ?: default }

    public fun start(index: Int = 0): Int = groupRange(index).first

    public fun end(index: Int = 0): Int = groupRange(index).last + 1

    private fun groupRange(index: Int): IntRange {
        if (index == 0) return result.range
        if (index < 0 || index >= result.groupValues.size) {
            throw IndexOutOfBoundsException("no such group: $index")
        }
        val g = result.groups[index] ?: return -1..-2
        val inMatchIdx = if (result.value.isNotEmpty()) result.value.indexOf(g.value) else -1
        val absStart =
            if (inMatchIdx >= 0) {
                result.range.first + inMatchIdx
            } else {
                source.indexOf(g.value, startIndex = result.range.first)
            }
        check(absStart >= 0) { "Group $index substring not found within match" }
        return absStart until (absStart + g.value.length)
    }
}

public class PyPattern(
    public val pattern: String,
    public val flags: Int = 0,
) {
    private val regex: Regex = buildKotlinRegex(pattern, flags)

    public fun match(text: String): PyRegexMatch? = regex.matchAt(text, 0)?.let { PyRegexMatch(text, it) }

    public fun search(text: String): PyRegexMatch? = regex.find(text)?.let { PyRegexMatch(text, it) }

    public fun finditer(text: String): List<PyRegexMatch> = regex.findAll(text).map { PyRegexMatch(text, it) }.toList()

    public fun findall(text: String): List<Any> {
        val matches = regex.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()
        val groupCount = matches.first().groupValues.size - 1
        return when (groupCount) {
            0 -> matches.map { it.value }
            1 -> matches.map { it.groups[1]?.value.orEmpty() }
            else -> matches.map { m -> (1..groupCount).map { idx -> m.groups[idx]?.value.orEmpty() } }
        }
    }

    private companion object {
        private fun buildKotlinRegex(
            pattern: String,
            flags: Int,
        ): Regex {
            val opts = mutableSetOf<RegexOption>()
            if ((flags and PyRegex.IGNORECASE) != 0) opts += RegexOption.IGNORE_CASE
            if ((flags and PyRegex.MULTILINE) != 0) opts += RegexOption.MULTILINE
            return Regex(pattern, opts)
        }
    }
}

public object PyRegex {
    public const val IGNORECASE: Int = 2
    public const val I: Int = 2
    public const val MULTILINE: Int = 8
    public const val M: Int = 8
    public const val DOTALL: Int = 16
    public const val S: Int = 16
    public const val ASCII: Int = 256
    public const val A: Int = 256

    public fun compile(
        pattern: String,
        flags: Int = 0,
    ): PyPattern = PyPattern(pattern, flags)

    public fun match(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): PyRegexMatch? = PyPattern(pattern, flags).match(text)

    public fun search(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): PyRegexMatch? = PyPattern(pattern, flags).search(text)

    public fun findall(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): List<Any> = PyPattern(pattern, flags).findall(text)

    public fun finditer(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): List<PyRegexMatch> = PyPattern(pattern, flags).finditer(text)
}
