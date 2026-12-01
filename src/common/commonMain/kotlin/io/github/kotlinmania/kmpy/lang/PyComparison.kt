package io.github.kotlinmania.kmpy.lang

/**
 * Identity-bearing descriptor for a translated nominal Python type. Keep one descriptor per type.
 * Direct bases are snapshotted so subtype priority is independent of JVM or Native reflection.
 * This is an ancestry query, not Python's method resolution order or a virtual-subclass registry.
 */
public class PyType(
    public val name: String,
    bases: List<PyType> = emptyList(),
) {
    private val directBases = bases.toList()

    public fun isStrictSubtypeOf(other: PyType): Boolean {
        if (this === other) return false
        val seen = mutableSetOf<PyType>()
        val remaining = ArrayDeque(directBases)
        while (remaining.isNotEmpty()) {
            val candidate = remaining.removeFirst()
            if (candidate === other) return true
            if (seen.add(candidate)) remaining.addAll(candidate.directBases)
        }
        return false
    }
}

/** A translated Python object with stable reference identity and a nominal type descriptor. */
public interface PyObject {
    public val pyType: PyType
}

public enum class PyCompareOp(
    public val symbol: String,
) {
    LT("<"),
    LE("<="),
    EQ("=="),
    NE("!="),
    GT(">"),
    GE(">="),
    ;

    public val reflected: PyCompareOp
        get() =
            when (this) {
                LT -> GT
                LE -> GE
                EQ -> EQ
                NE -> NE
                GT -> LT
                GE -> LE
            }
}

public sealed interface PyComparison {
    /** Rich comparison hooks can return arbitrary values, not just Booleans. */
    public data class Value(
        public val value: Any?,
    ) : PyComparison

    /** The Python protocol result telling the dispatcher to try the other operand. */
    public data object Declined : PyComparison
}

/** Implement alongside a Kotlin superclass, without giving up the superclass slot. */
public interface PyRichComparison : PyObject {
    public fun pyCompare(op: PyCompareOp, other: PyObject): PyComparison
}

public class PyTypeError(
    message: String,
) : RuntimeException(message)

/**
 * Dispatches the six rich comparison operators for translated objects.
 * Does not perform Python truth conversion or substitute Kotlin comparison for missing hooks.
 */
public fun pyCompare(left: PyObject, op: PyCompareOp, right: PyObject): Any? {
    val leftSlot = left as? PyRichComparison
    val rightSlot = right as? PyRichComparison
    val rightFirst = rightSlot != null && right.pyType.isStrictSubtypeOf(left.pyType)

    if (rightFirst) {
        val outcome = checkNotNull(rightSlot).pyCompare(op.reflected, left)
        if (outcome is PyComparison.Value) return outcome.value
    }
    if (leftSlot != null) {
        val outcome = leftSlot.pyCompare(op, right)
        if (outcome is PyComparison.Value) return outcome.value
    }
    if (!rightFirst && rightSlot != null) {
        val outcome = rightSlot.pyCompare(op.reflected, left)
        if (outcome is PyComparison.Value) return outcome.value
    }

    return when (op) {
        PyCompareOp.EQ -> left === right
        PyCompareOp.NE -> left !== right
        else -> throw PyTypeError("'${op.symbol}' not supported between instances of '${left.pyType.name}' and '${right.pyType.name}'")
    }
}
