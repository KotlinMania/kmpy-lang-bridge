package io.github.kotlinmania.kmpy.lang

public object PyEllipsis {
    override fun toString(): String = "Ellipsis"
}

public interface PyBoundCallable : PyNamedObject {
    public val pySelf: Any?
}

public interface PyMethodType : PyBoundCallable

public interface PyBuiltinMethodType : PyBoundCallable

public interface PyMethodDescriptorType : PyNamedObject

public class PyModuleRef(
    public override val pyName: String,
) : PyNamedObject

public class PyNamedPredicate(
    public override val pyName: String,
    public override val pyQualName: String = pyName,
    private val fn: (Any?) -> Boolean,
) : PyCallable1,
    PyNamedObject {
    public override fun invoke(arg: Any?): Boolean = fn(arg)
}

public class PyBuiltinMethodPredicate(
    public override val pySelf: Any?,
    public override val pyName: String,
    private val fn: (Any?) -> Boolean,
) : PyCallable1,
    PyBuiltinMethodType {
    public override fun invoke(arg: Any?): Boolean = fn(arg)
}

public class PyMethodDescriptorPredicate(
    public override val pyName: String,
    public override val pyQualName: String,
    private val fn: (Any?) -> Boolean,
) : PyCallable1,
    PyMethodDescriptorType {
    public override fun invoke(arg: Any?): Boolean = fn(arg)
}

public fun pyAttrName(obj: Any?): String =
    when (obj) {
        is PyNamedObject -> obj.pyName
        is PyDynamicAttrs -> obj.pyGetAttrOrNull("__name__")?.toString() ?: "<unknown>"
        null -> "NoneType"
        else -> obj::class.simpleName ?: "<lambda>"
    }

public fun pyAttrQualName(obj: Any?): String =
    when (obj) {
        is PyNamedObject -> obj.pyQualName
        is PyDynamicAttrs -> obj.pyGetAttrOrNull("__qualname__")?.toString() ?: pyAttrName(obj)
        else -> pyAttrName(obj)
    }

public fun pyAttrSelf(obj: Any?): Any? =
    when (obj) {
        is PyBoundCallable -> obj.pySelf
        is PyDynamicAttrs -> obj.pyGetAttrOrNull("__self__")
        else -> null
    }
