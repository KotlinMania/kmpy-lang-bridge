package io.github.kotlinmania.kmpy.lang

public object PyUnicodeData {
    public const val unidataVersion: String = PyUnicodeDataTables.UNIDATA_VERSION

    private const val HANGUL_SBASE = 0xAC00
    private const val HANGUL_LBASE = 0x1100
    private const val HANGUL_VBASE = 0x1161
    private const val HANGUL_TBASE = 0x11A7
    private const val HANGUL_LCOUNT = 19
    private const val HANGUL_VCOUNT = 21
    private const val HANGUL_TCOUNT = 28
    private const val HANGUL_NCOUNT = HANGUL_VCOUNT * HANGUL_TCOUNT
    private const val HANGUL_SCOUNT = HANGUL_LCOUNT * HANGUL_NCOUNT

    public fun combining(chr: String): Int = lookupRun(PyUnicodeDataTables.combTable, singleCodePoint(chr))

    public fun category(chr: String): String =
        PyUnicodeDataTables.CATEGORIES[lookupRun(PyUnicodeDataTables.catTable, singleCodePoint(chr))]

    public fun bidirectional(chr: String): String =
        PyUnicodeDataTables.BIDI_CLASSES[lookupRun(PyUnicodeDataTables.bidiTable, singleCodePoint(chr))]

    public fun name(
        chr: String,
        default: String? = null,
    ): String {
        val cp = singleCodePoint(chr)
        val table = PyUnicodeDataTables.namedRanges
        val idx = PyBisect.bisectRight(table.starts, cp) - 1
        if (idx >= 0 && cp < table.ends[idx]) {
            val hex = cp.toString(16).uppercase().padStart(4, '0')
            return "UNICODE-U+$hex"
        }
        return default ?: throw IllegalArgumentException("ValueError: no such name for codepoint U+${cp.toString(16).uppercase()}")
    }

    public fun normalize(
        form: String,
        unistr: String,
    ): String =
        when (form) {
            "NFD" -> codePointsToString(decomposeNfd(unistr))
            "NFC" -> codePointsToString(composeNfc(decomposeNfd(unistr)))
            else -> throw IllegalArgumentException("ValueError: invalid normalization form '$form'")
        }

    private fun singleCodePoint(chr: String): Int {
        if (chr.length == 1) return chr[0].code
        if (chr.length == 2 && chr[0].isHighSurrogate() && chr[1].isLowSurrogate()) {
            return 0x10000 + (((chr[0].code - 0xD800) shl 10) or (chr[1].code - 0xDC00))
        }
        throw IllegalArgumentException("TypeError: argument must be a unicode character, not str of length ${chr.length}")
    }

    private fun lookupRun(
        table: PyUnicodeDataTables.RunPairTable,
        cp: Int,
    ): Int {
        val idx = PyBisect.bisectRight(table.starts, cp) - 1
        return if (idx >= 0) table.values[idx] else 0
    }

    private fun decomposeNfd(unistr: String): List<Int> {
        val out = ArrayList<Int>(unistr.length)
        val decomp = PyUnicodeDataTables.decompTable
        fun appendDecomposed(cp: Int) {
            if (cp in HANGUL_SBASE until (HANGUL_SBASE + HANGUL_SCOUNT)) {
                val sIdx = cp - HANGUL_SBASE
                val l = HANGUL_LBASE + sIdx / HANGUL_NCOUNT
                val v = HANGUL_VBASE + (sIdx % HANGUL_NCOUNT) / HANGUL_TCOUNT
                val t = HANGUL_TBASE + sIdx % HANGUL_TCOUNT
                out.add(l)
                out.add(v)
                if (t != HANGUL_TBASE) out.add(t)
                return
            }
            val idx = PyBisect.bisectLeft(decomp.cps, cp)
            if (idx < decomp.cps.size && decomp.cps[idx] == cp) {
                appendDecomposed(decomp.first[idx])
                val second = decomp.second[idx]
                if (second >= 0) {
                    appendDecomposed(second)
                }
                return
            }
            out.add(cp)
        }

        var i = 0
        while (i < unistr.length) {
            val hi = unistr[i]
            val cp =
                if (hi.isHighSurrogate() && i + 1 < unistr.length && unistr[i + 1].isLowSurrogate()) {
                    i += 2
                    0x10000 + (((hi.code - 0xD800) shl 10) or (unistr[i - 1].code - 0xDC00))
                } else {
                    i++
                    hi.code
                }
            appendDecomposed(cp)
        }

        // Canonical Ordering Algorithm (insertion sort over non-starters).
        val combTable = PyUnicodeDataTables.combTable
        for (j in 1 until out.size) {
            val cp = out[j]
            val cc = lookupRun(combTable, cp)
            if (cc == 0) continue
            var pos = j
            while (pos > 0) {
                val prevCc = lookupRun(combTable, out[pos - 1])
                if (prevCc <= cc) break
                out[pos] = out[pos - 1]
                pos--
            }
            out[pos] = cp
        }
        return out
    }

    private fun composeNfc(nfd: List<Int>): List<Int> {
        if (nfd.isEmpty()) return nfd
        val combTable = PyUnicodeDataTables.combTable
        val composeTable = PyUnicodeDataTables.composeTable
        val out = ArrayList<Int>(nfd.size)
        var starterPos = -1
        var lastCc = 0
        for (ch in nfd) {
            val cc = lookupRun(combTable, ch)
            if (starterPos >= 0 && (lastCc == 0 || lastCc < cc)) {
                val composed = composePair(composeTable, out[starterPos], ch)
                if (composed >= 0) {
                    out[starterPos] = composed
                    continue
                }
            }
            if (cc == 0) {
                starterPos = out.size
                lastCc = 0
            } else {
                lastCc = cc
            }
            out.add(ch)
        }
        return out
    }

    private fun composePair(
        table: PyUnicodeDataTables.ComposeTable,
        first: Int,
        second: Int,
    ): Int {
        if (first in HANGUL_LBASE until (HANGUL_LBASE + HANGUL_LCOUNT) &&
            second in HANGUL_VBASE until (HANGUL_VBASE + HANGUL_VCOUNT)
        ) {
            return HANGUL_SBASE +
                ((first - HANGUL_LBASE) * HANGUL_VCOUNT + (second - HANGUL_VBASE)) * HANGUL_TCOUNT
        }
        if (first in HANGUL_SBASE until (HANGUL_SBASE + HANGUL_SCOUNT)) {
            val sIdx = first - HANGUL_SBASE
            if (sIdx % HANGUL_TCOUNT == 0 &&
                second in (HANGUL_TBASE + 1) until (HANGUL_TBASE + HANGUL_TCOUNT)
            ) {
                return first + (second - HANGUL_TBASE)
            }
        }
        val key = (first.toLong() shl 21) or second.toLong()
        var low = 0
        var high = table.keys.size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val midKey = table.keys[mid]
            when {
                midKey < key -> low = mid + 1
                midKey > key -> high = mid - 1
                else -> return table.composed[mid]
            }
        }
        return -1
    }

    private fun codePointsToString(cps: List<Int>): String =
        buildString(cps.size) {
            for (cp in cps) {
                if (cp <= 0xFFFF) {
                    append(cp.toChar())
                } else {
                    val u = cp - 0x10000
                    append((0xD800 + (u ushr 10)).toChar())
                    append((0xDC00 + (u and 0x3FF)).toChar())
                }
            }
        }
}
