package io.github.kotlinmania.kmpy.lang

public object PyAnnotatedOrigin

public class PyAnnotated(
    public val origin: Any?,
    public val metadata: List<Any?>,
) {
    public operator fun get(typeArg: Any?): PyAnnotated =
        if (typeArg is PyAnnotated) {
            PyAnnotated(typeArg.origin, typeArg.metadata + metadata)
        } else {
            PyAnnotated(typeArg, metadata)
        }

    override fun equals(other: Any?): Boolean =
        this === other || (other is PyAnnotated && origin == other.origin && metadata == other.metadata)

    override fun hashCode(): Int = 31 * (origin?.hashCode() ?: 0) + metadata.hashCode()

    override fun toString(): String = "typing.Annotated[$origin, ${metadata.joinToString(", ")}]"
}

public fun pyAnnotated(
    origin: Any?,
    vararg metadata: Any?,
): PyAnnotated =
    if (origin is PyAnnotated) {
        PyAnnotated(origin.origin, origin.metadata + metadata.toList())
    } else {
        PyAnnotated(origin, metadata.toList())
    }

public fun pyGetOrigin(tp: Any?): Any? = if (tp is PyAnnotated) PyAnnotatedOrigin else null

public fun pyGetArgs(tp: Any?): List<Any?> =
    if (tp is PyAnnotated) listOf(tp.origin) + tp.metadata else emptyList()
