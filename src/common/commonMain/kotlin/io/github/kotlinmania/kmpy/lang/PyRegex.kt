package io.github.kotlinmania.kmpy.lang

public class PyRegexMatch internal constructor(
    private val source: String,
    private val result: MatchResult,
    private val namedGroups: Map<String, Int> = emptyMap(),
) {
    public fun group(index: Int = 0): String? {
        if (index < 0 || index >= result.groupValues.size) {
            throw IndexOutOfBoundsException("no such group: $index")
        }
        return result.groups[index]?.value
    }

    public fun group(name: String): String? {
        val idx = namedGroups[name] ?: throw IndexOutOfBoundsException("no such group: $name")
        return group(idx)
    }

    public operator fun get(index: Int): String? = group(index)

    public operator fun get(name: String): String? = group(name)

    public fun span(index: Int = 0): List<Int> {
        val range = groupRange(index)
        return if (range.isEmpty()) {
            listOf(-1, -1)
        } else {
            listOf(utf16OffsetToCodePoint(range.first), utf16OffsetToCodePoint(range.last + 1))
        }
    }

    public fun span(name: String): List<Int> {
        val idx = namedGroups[name] ?: throw IndexOutOfBoundsException("no such group: $name")
        return span(idx)
    }

    public fun groups(default: String? = null): List<String?> =
        (1 until result.groupValues.size).map { idx -> result.groups[idx]?.value ?: default }

    public fun groupdict(): Map<String, String?> =
        namedGroups.mapValues { (_, idx) -> result.groups[idx]?.value }

    public fun start(index: Int = 0): Int {
        val range = groupRange(index)
        return if (range.isEmpty()) -1 else utf16OffsetToCodePoint(range.first)
    }

    public fun end(index: Int = 0): Int {
        val range = groupRange(index)
        return if (range.isEmpty()) -1 else utf16OffsetToCodePoint(range.last + 1)
    }

    private fun utf16OffsetToCodePoint(offset: Int): Int {
        if (offset <= 0) return offset
        var cp = 0
        var i = 0
        val limit = offset.coerceAtMost(source.length)
        while (i < limit) {
            val ch = source[i]
            i += if (ch.isHighSurrogate() && i + 1 < limit && source[i + 1].isLowSurrogate()) 2 else 1
            cp++
        }
        return cp
    }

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
    private val compiled: Pair<Regex, Map<String, Int>> = buildKotlinRegex(pattern, flags)
    internal val regex: Regex = compiled.first
    internal val namedGroups: Map<String, Int> = compiled.second

    public fun match(
        text: String,
        pos: Int = 0,
    ): PyRegexMatch? =
        if (pos < 0 || pos > text.length) {
            null
        } else {
            regex.matchAt(text, pos)?.let { PyRegexMatch(text, it, namedGroups) }
        }

    public fun fullmatch(text: String): PyRegexMatch? =
        regex.matchEntire(text)?.let { PyRegexMatch(text, it, namedGroups) }

    public fun search(
        text: String,
        pos: Int = 0,
    ): PyRegexMatch? =
        if (pos < 0 || pos > text.length) {
            null
        } else {
            regex.find(text, startIndex = pos)?.let { PyRegexMatch(text, it, namedGroups) }
        }

    public fun finditer(text: String): List<PyRegexMatch> =
        regex.findAll(text).map { PyRegexMatch(text, it, namedGroups) }.toList()

    public fun sub(
        repl: String,
        text: String,
        count: Int = 0,
    ): String = subMatches(text, count) { match -> renderPythonReplacement(repl, match, namedGroups) }

    public fun sub(
        repl: (PyRegexMatch) -> String,
        text: String,
        count: Int = 0,
    ): String = subMatches(text, count) { match -> repl(PyRegexMatch(text, match, namedGroups)) }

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

    public fun split(
        text: String,
        maxsplit: Int = 0,
    ): List<String> {
        if (maxsplit < 0) return listOf(text)
        val out = ArrayList<String>()
        var lastIndex = 0
        var splits = 0
        for (match in regex.findAll(text)) {
            if (maxsplit > 0 && splits >= maxsplit) break
            out.add(text.substring(lastIndex, match.range.first))
            for (g in 1 until match.groupValues.size) {
                out.add(match.groups[g]?.value.orEmpty())
            }
            lastIndex = match.range.last + 1
            splits++
        }
        out.add(text.substring(lastIndex))
        return out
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
            if ('\\' !in pattern) return pattern
            val out = StringBuilder(pattern.length)
            var idx = 0
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    val next = pattern[idx + 1]
                    if (next in "\"'#,:;!%&=@_`~<> ") {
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
            namedGroups: Map<String, Int>,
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
                                val groupIndex = groupSpec.toIntOrNull() ?: namedGroups[groupSpec]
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

        private fun stripVerboseWhitespaceAndComments(pattern: String): String {
            val out = StringBuilder(pattern.length)
            var idx = 0
            var inCharClass = false
            var charClassAtStart = false
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    val next = pattern[idx + 1]
                    if (!inCharClass && (next == '#' || next == ' ')) {
                        out.append(next)
                    } else {
                        out.append(ch).append(next)
                    }
                    charClassAtStart = false
                    idx += 2
                    continue
                }
                if (inCharClass) {
                    out.append(ch)
                    if (ch == ']' && !charClassAtStart) {
                        inCharClass = false
                    } else {
                        charClassAtStart = charClassAtStart && ch == '^'
                    }
                    idx++
                    continue
                }
                when {
                    ch == '[' -> {
                        inCharClass = true
                        charClassAtStart = true
                        out.append(ch)
                        idx++
                    }
                    ch == '#' -> {
                        while (idx < pattern.length && pattern[idx] != '\n') idx++
                    }
                    ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n' || ch == '\u000C' || ch == '\u000B' -> {
                        idx++
                    }
                    else -> {
                        out.append(ch)
                        idx++
                    }
                }
            }
            return out.toString()
        }

        private fun extractNamedGroups(pattern: String): Pair<String, Map<String, Int>> {
            val out = StringBuilder(pattern.length)
            val names = LinkedHashMap<String, Int>()
            var groupCount = 0
            var idx = 0
            var inCharClass = false
            var charClassAtStart = false
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    out.append(ch).append(pattern[idx + 1])
                    charClassAtStart = false
                    idx += 2
                    continue
                }
                if (inCharClass) {
                    out.append(ch)
                    if (ch == ']' && !charClassAtStart) {
                        inCharClass = false
                    } else {
                        charClassAtStart = charClassAtStart && ch == '^'
                    }
                    idx++
                    continue
                }
                if (ch == '[') {
                    inCharClass = true
                    charClassAtStart = true
                    out.append(ch)
                    idx++
                    continue
                }
                if (ch == '(') {
                    if (pattern.startsWith("(?P<", idx)) {
                        val closeIdx = pattern.indexOf('>', startIndex = idx + 4)
                        if (closeIdx > idx + 4) {
                            groupCount++
                            names[pattern.substring(idx + 4, closeIdx)] = groupCount
                            out.append('(')
                            idx = closeIdx + 1
                            continue
                        }
                    }
                    if (pattern.startsWith("(?P=", idx)) {
                        val closeIdx = pattern.indexOf(')', startIndex = idx + 4)
                        if (closeIdx > idx + 4) {
                            val name = pattern.substring(idx + 4, closeIdx)
                            val target = names[name]
                            if (target != null) {
                                out.append('\\').append(target)
                                idx = closeIdx + 1
                                continue
                            }
                        }
                    }
                    if (idx + 1 >= pattern.length || pattern[idx + 1] != '?') {
                        groupCount++
                    }
                }
                out.append(ch)
                idx++
            }
            return out.toString() to names
        }

        private fun expandDotAll(pattern: String): String {
            val out = StringBuilder(pattern.length)
            var idx = 0
            var inCharClass = false
            var charClassAtStart = false
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    out.append(ch).append(pattern[idx + 1])
                    charClassAtStart = false
                    idx += 2
                    continue
                }
                if (inCharClass) {
                    out.append(ch)
                    if (ch == ']' && !charClassAtStart) {
                        inCharClass = false
                    } else {
                        charClassAtStart = charClassAtStart && ch == '^'
                    }
                    idx++
                    continue
                }
                if (ch == '[') {
                    inCharClass = true
                    charClassAtStart = true
                    out.append(ch)
                } else if (ch == '.') {
                    out.append("[\\s\\S]")
                } else {
                    out.append(ch)
                }
                idx++
            }
            return out.toString()
        }

        private fun normalizePythonCharClassAndAnchors(pattern: String): String {
            val out = StringBuilder(pattern.length + 8)
            var idx = 0
            var inCharClass = false
            var charClassAtStart = false
            while (idx < pattern.length) {
                val ch = pattern[idx]
                if (ch == '\\' && idx + 1 < pattern.length) {
                    val next = pattern[idx + 1]
                    if (!inCharClass && next == 'A') {
                        out.append('^')
                        idx += 2
                        continue
                    }
                    if (!inCharClass && next == 'Z') {
                        out.append("(?![\\s\\S])")
                        idx += 2
                        continue
                    }
                    out.append(ch).append(next)
                    charClassAtStart = false
                    idx += 2
                    continue
                }
                if (inCharClass) {
                    if (ch == '[') {
                        out.append("\\[")
                        charClassAtStart = false
                    } else {
                        out.append(ch)
                        if (ch == ']' && !charClassAtStart) {
                            inCharClass = false
                        } else {
                            charClassAtStart = charClassAtStart && ch == '^'
                        }
                    }
                    idx++
                    continue
                }
                if (ch == '[') {
                    inCharClass = true
                    charClassAtStart = true
                }
                out.append(ch)
                idx++
            }
            return out.toString()
        }

        private fun buildKotlinRegex(
            pattern: String,
            flags: Int,
        ): Pair<Regex, Map<String, Int>> {
            val opts = mutableSetOf<RegexOption>()
            if ((flags and PyRegex.IGNORECASE) != 0) opts += RegexOption.IGNORE_CASE
            if ((flags and PyRegex.MULTILINE) != 0) opts += RegexOption.MULTILINE
            val deverbosed = if ((flags and PyRegex.VERBOSE) != 0) stripVerboseWhitespaceAndComments(pattern) else pattern
            val normalized = quantifyNegatedCharClassAlternation(stripQuoteIdentityEscapes(deverbosed))
            val charClassNormalized = normalizePythonCharClassAndAnchors(normalized)
            val dotExpanded = if ((flags and PyRegex.DOTALL) != 0) expandDotAll(charClassNormalized) else charClassNormalized
            val (kotlinPattern, names) = extractNamedGroups(dotExpanded)
            return Regex(kotlinPattern, opts) to names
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
    public const val UNICODE: Int = 32
    public const val U: Int = 32
    public const val VERBOSE: Int = 64
    public const val X: Int = 64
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

    public fun match(
        pattern: PyPattern,
        text: String,
        pos: Int = 0,
    ): PyRegexMatch? = pattern.match(text, pos)

    public fun fullmatch(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): PyRegexMatch? = PyPattern(pattern, flags).fullmatch(text)

    public fun fullmatch(
        pattern: PyPattern,
        text: String,
    ): PyRegexMatch? = pattern.fullmatch(text)

    public fun search(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): PyRegexMatch? = PyPattern(pattern, flags).search(text)

    public fun search(
        pattern: PyPattern,
        text: String,
        pos: Int = 0,
    ): PyRegexMatch? = pattern.search(text, pos)

    public fun findall(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): List<Any> = PyPattern(pattern, flags).findall(text)

    public fun findall(
        pattern: PyPattern,
        text: String,
    ): List<Any> = pattern.findall(text)

    public fun finditer(
        pattern: String,
        text: String,
        flags: Int = 0,
    ): List<PyRegexMatch> = PyPattern(pattern, flags).finditer(text)

    public fun finditer(
        pattern: PyPattern,
        text: String,
    ): List<PyRegexMatch> = pattern.finditer(text)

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

    public fun sub(
        pattern: PyPattern,
        repl: String,
        text: String,
        count: Int = 0,
    ): String = pattern.sub(repl, text, count)

    public fun sub(
        pattern: PyPattern,
        repl: (PyRegexMatch) -> String,
        text: String,
        count: Int = 0,
    ): String = pattern.sub(repl, text, count)

    public fun split(
        pattern: String,
        text: String,
        maxsplit: Int = 0,
        flags: Int = 0,
    ): List<String> = PyPattern(pattern, flags).split(text, maxsplit)

    public fun split(
        pattern: PyPattern,
        text: String,
        maxsplit: Int = 0,
    ): List<String> = pattern.split(text, maxsplit)
}
