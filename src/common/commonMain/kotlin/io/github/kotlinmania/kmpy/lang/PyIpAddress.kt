package io.github.kotlinmania.kmpy.lang

private const val IPV4_OCTET_COUNT: Int = 4
private const val IPV4_MAX_OCTET: Int = 255
private const val IPV4_LOOPBACK_FIRST_OCTET: Int = 127
private const val IPV6_GROUP_COUNT: Int = 8
private const val IPV6_MAX_GROUP_LENGTH: Int = 4
private const val IPV6_MAX_VALUE: Int = 0xFFFF
private const val IPV6_VERSION: Int = 6
private const val IPV4_VERSION: Int = 4
private const val HEX_RADIX: Int = 16
private const val BITS_PER_BYTE: Int = 8

public class PyIpAddressValue(
    public val compressed: String,
    public val version: Int,
    public val isLoopback: Boolean,
) {
    override fun toString(): String = compressed

    override fun equals(other: Any?): Boolean =
        other is PyIpAddressValue &&
            compressed == other.compressed &&
            version == other.version

    override fun hashCode(): Int = compressed.hashCode() * 31 + version
}

public object PyIpAddress {
    public fun ipAddress(address: String): PyIpAddressValue {
        parseIpv4Octets(address)?.let { octets ->
            return PyIpAddressValue(
                compressed = octets.joinToString("."),
                version = IPV4_VERSION,
                isLoopback = octets[0] == IPV4_LOOPBACK_FIRST_OCTET,
            )
        }
        parseIpv6Groups(address)?.let { groups ->
            return PyIpAddressValue(
                compressed = formatIpv6Compressed(groups),
                version = IPV6_VERSION,
                isLoopback = isIpv6Loopback(groups),
            )
        }
        throw IllegalArgumentException("'$address' does not appear to be an IPv4 or IPv6 address")
    }

    private fun parseIpv4Octets(text: String): IntArray? {
        if (text.isEmpty() || text.any { it != '.' && it !in '0'..'9' }) return null
        val parts = text.split('.')
        if (parts.size != IPV4_OCTET_COUNT) return null
        val octets = IntArray(IPV4_OCTET_COUNT)
        for (i in parts.indices) {
            val part = parts[i]
            if (part.isEmpty() || (part.length > 1 && part[0] == '0')) return null
            val value = part.toIntOrNull() ?: return null
            if (value !in 0..IPV4_MAX_OCTET) return null
            octets[i] = value
        }
        return octets
    }

    private fun parseHexGroup(part: String): Int? {
        if (part.isEmpty() || part.length > IPV6_MAX_GROUP_LENGTH) return null
        val value = part.toIntOrNull(HEX_RADIX) ?: return null
        return value.takeIf { it in 0..IPV6_MAX_VALUE }
    }

    private fun parseGroupList(
        parts: List<String>,
        allowTrailingIpv4: Boolean,
    ): List<Int>? {
        val out = mutableListOf<Int>()
        for (idx in parts.indices) {
            val part = parts[idx]
            if (allowTrailingIpv4 && idx == parts.lastIndex && '.' in part) {
                val ipv4 = parseIpv4Octets(part) ?: return null
                out += (ipv4[0] shl BITS_PER_BYTE) or ipv4[1]
                out += (ipv4[2] shl BITS_PER_BYTE) or ipv4[3]
            } else {
                out += parseHexGroup(part) ?: return null
            }
        }
        return out
    }

    private fun parseIpv6Groups(text: String): IntArray? {
        if (text.isEmpty() || '%' in text || ":::" in text) return null
        val halves = text.split("::")
        if (halves.size > 2) return null

        val groups = IntArray(IPV6_GROUP_COUNT)
        if (halves.size == 1) {
            if (':' !in text) return null
            val parsed = parseGroupList(text.split(':'), allowTrailingIpv4 = true) ?: return null
            if (parsed.size != IPV6_GROUP_COUNT) return null
            for (i in groups.indices) groups[i] = parsed[i]
            return groups
        }

        val leftStr = halves[0]
        val rightStr = halves[1]
        if (leftStr.startsWith(':') || rightStr.endsWith(':')) return null
        val leftParts = if (leftStr.isEmpty()) emptyList() else leftStr.split(':')
        val rightParts = if (rightStr.isEmpty()) emptyList() else rightStr.split(':')
        val left = parseGroupList(leftParts, allowTrailingIpv4 = false) ?: return null
        val right = parseGroupList(rightParts, allowTrailingIpv4 = true) ?: return null
        val zeroCount = IPV6_GROUP_COUNT - left.size - right.size
        if (zeroCount < 1) return null

        var pos = 0
        for (v in left) groups[pos++] = v
        pos += zeroCount
        for (v in right) groups[pos++] = v
        return groups
    }

    private fun isIpv6Loopback(groups: IntArray): Boolean {
        val isCanonicalLoopback =
            (0 until IPV6_GROUP_COUNT - 1).all { groups[it] == 0 } &&
                groups[IPV6_GROUP_COUNT - 1] == 1
        if (isCanonicalLoopback) return true
        val isIpv4Mapped =
            (0..IPV4_OCTET_COUNT).all { groups[it] == 0 } &&
                groups[IPV4_OCTET_COUNT + 1] == IPV6_MAX_VALUE
        if (!isIpv4Mapped) return false
        val firstIpv4Octet = (groups[IPV4_OCTET_COUNT + 2] ushr BITS_PER_BYTE) and IPV4_MAX_OCTET
        return firstIpv4Octet == IPV4_LOOPBACK_FIRST_OCTET
    }

    private fun formatIpv6Compressed(groups: IntArray): String {
        var bestStart = -1
        var bestLen = 0
        var curStart = -1
        var curLen = 0
        for (i in groups.indices) {
            if (groups[i] == 0) {
                if (curStart < 0) {
                    curStart = i
                    curLen = 1
                } else {
                    curLen++
                }
                if (curLen > bestLen) {
                    bestStart = curStart
                    bestLen = curLen
                }
            } else {
                curStart = -1
                curLen = 0
            }
        }
        if (bestLen < 2) {
            bestStart = -1
            bestLen = 0
        }
        val out = StringBuilder()
        var idx = 0
        while (idx < groups.size) {
            if (idx == bestStart) {
                out.append("::")
                idx += bestLen
                continue
            }
            if (idx > 0 && out.lastOrNull() != ':') {
                out.append(':')
            }
            out.append(groups[idx].toString(HEX_RADIX))
            idx++
        }
        return out.toString()
    }
}
