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

    public fun sub(
        repl: String,
        text: String,
        count: Int = 0,
    ): String = subMatches(text, count) { match -> renderPythonReplacement(repl, match) }

    public fun sub(
        repl: (PyRegexMatch) -> String,
        text: String,
        count: Int = 0,
    ): String = subMatches(text, count) { match -> repl(PyRegexMatch(text, match)) }

    private inline fun subMatches(
        text: String,
        count: Int,
        replacer: (MatchResult) -> String,
    ): String {
        val matches = regex.findAll(text).toList()
        if (matches.isEmpty()) return text
        val limit = if (count > 0) count else matches.size
        val out = StringBuilder(text.length)
        var lastIndex = 0
        var replaced = 0
        for (match in matches) {
            if (replaced >= limit) break
            out.append(text, lastIndex, match.range.first)
            out.append(replacer(match))
            lastIndex = match.range.last + 1
            replaced++
        }
        out.append(text, lastIndex, text.length)
        return out.toString()
    }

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
        private fun findClosingBracket(
            pattern: String,
            openIndex: Int,
        ): Int {
            var idx = openIndex + 1
            if (idx < pattern.length && pattern[idx] == '^') idx++
            if (idx < pattern.length && pattern[idx] == ']') idx++
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    idx += 2
                    continue
                }
                if (ch == ']') return idx
                idx++
            }
            return -1
        }

        private fun hasStarOrPlusClosingGroup(
            pattern: String,
            groupBodyStart: Int,
        ): Boolean {
            var depth = 1
            var idx = groupBodyStart
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    idx += 2
                    continue
                }
                if (ch == '[') {
                    val close = findClosingBracket(pattern, idx)
                    if (close < 0) return false
                    idx = close + 1
                    continue
                }
                when (ch) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) {
                            val next = pattern.getOrNull(idx + 1)
                            return next == '*' || next == '+'
                        }
                    }
                }
                idx++
            }
            return false
        }

        /**
         * Avoid JVM `Pattern$Loop` stack overflows on Python-style `(?:[^...]|...)*` loops by
         * quantifying unquantified negated character-class alternation branches to `[...]+`.
         */
        private fun quantifyNegatedCharClassAlternation(pattern: String): String {
            if (!pattern.contains("(?:[^")) return pattern
            val out = StringBuilder(pattern.length + 8)
            var idx = 0
            while (idx < pattern.length) {
                if (pattern.startsWith("(?:[^", idx) && hasStarOrPlusClosingGroup(pattern, idx + 3)) {
                    val closeBracket = findClosingBracket(pattern, idx + 3)
                    if (closeBracket > idx + 4 && pattern.getOrNull(closeBracket + 1) == '|') {
                        out.append(pattern, idx, closeBracket + 1)
                        out.append('+')
                        idx = closeBracket + 1
                        continue
                    }
                }
                out.append(pattern[idx])
                idx++
            }
            return out.toString()
        }

        /**
         * Remove redundant `\"` / `\'` identity escapes that Kotlin/JS Unicode-mode `RegExp`
         * rejects as invalid escapes while preserving genuine escaped backslashes (`\\"`).
         */
        private fun stripQuoteIdentityEscapes(pattern: String): String {
            if (!pattern.contains("\\\"") && !pattern.contains("\\'")) return pattern
            val out = StringBuilder(pattern.length)
            var idx = 0
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    val next = pattern[idx + 1]
                    if (next == '"' || next == '\'') {
                        out.append(next)
                    } else {
                        out.append(ch).append(next)
                    }
                    idx += 2
                    continue
                }
                out.append(ch)
                idx++
            }
            return out.toString()
        }

        private fun renderPythonReplacement(
            repl: String,
            match: MatchResult,
        ): String {
            val out = StringBuilder(repl.length)
            var idx = 0
            while (idx < repl.length) {
                val ch = repl[idx]
                if (ch == '\\' && idx + 1 < repl.length) {
                    val next = repl[idx + 1]
                    when {
                        next == '\\' -> {
                            out.append('\\')
                            idx += 2
                        }
                        next == 'n' -> {
                            out.append('\n')
                            idx += 2
                        }
                        next == 't' -> {
                            out.append('\t')
                            idx += 2
                        }
                        next == 'r' -> {
                            out.append('\r')
                            idx += 2
                        }
                        next in '1'..'9' -> {
                            var groupIndex = next - '0'
                            var step = 2
                            if (idx + 2 < repl.length && repl[idx + 2].isDigit()) {
                                val twoDigit = groupIndex * 10 + (repl[idx + 2] - '0')
                                if (twoDigit < match.groupValues.size) {
                                    groupIndex = twoDigit
                                    step = 3
                                }
                            }
                            if (groupIndex >= match.groupValues.size) {
                                throw IndexOutOfBoundsException("invalid group reference $groupIndex")
                            }
                            out.append(match.groups[groupIndex]?.value.orEmpty())
                            idx += step
                        }
                        next == 'g' && idx + 2 < repl.length && repl[idx + 2] == '<' -> {
                            val closeIdx = repl.indexOf('>', startIndex = idx + 3)
                            if (closeIdx > idx + 3) {
                                val groupSpec = repl.substring(idx + 3, closeIdx)
                                val groupIndex = groupSpec.toIntOrNull()
                                if (groupIndex == null || groupIndex < 0 || groupIndex >= match.groupValues.size) {
                                    throw IndexOutOfBoundsException("invalid group reference $groupSpec")
                                }
                                out.append(match.groups[groupIndex]?.value.orEmpty())
                                idx = closeIdx + 1
                            } else {
                                out.append(ch).append(next)
                                idx += 2
                            }
                        }
                        else -> {
                            out.append(ch).append(next)
                            idx += 2
                        }
                    }
                    continue
                }
                out.append(ch)
                idx++
            }
            return out.toString()
        }

        private fun buildKotlinRegex(
            pattern: String,
            flags: Int,
        ): Regex {
            val opts = mutableSetOf<RegexOption>()
            if ((flags and PyRegex.IGNORECASE) != 0) opts += RegexOption.IGNORE_CASE
            if ((flags and PyRegex.MULTILINE) != 0) opts += RegexOption.MULTILINE
            val normalized = quantifyNegatedCharClassAlternation(stripQuoteIdentityEscapes(pattern))
            return Regex(normalized, opts)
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

    public fun sub(
        pattern: String,
        repl: String,
        text: String,
        count: Int = 0,
        flags: Int = 0,
    ): String = PyPattern(pattern, flags).sub(repl, text, count)

    public fun sub(
        pattern: String,
        repl: (PyRegexMatch) -> String,
        text: String,
        count: Int = 0,
        flags: Int = 0,
    ): String = PyPattern(pattern, flags).sub(repl, text, count)
}
