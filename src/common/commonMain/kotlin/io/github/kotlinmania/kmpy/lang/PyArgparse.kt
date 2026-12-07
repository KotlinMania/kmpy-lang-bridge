package io.github.kotlinmania.kmpy.lang

public class PyArgparseExit(
    message: String,
    public val code: Int = 0,
) : RuntimeException(message)

public class PyNamespace(
    initialValues: Map<String, Any?> = emptyMap(),
) : PyMutableAttrs {
    private val backingValues: MutableMap<String, Any?> = LinkedHashMap(initialValues)

    public fun get(name: String): Any? = backingValues[name]

    public operator fun set(
        name: String,
        value: Any?,
    ) {
        backingValues[name] = value
    }

    public fun toMap(): Map<String, Any?> = backingValues.toMap()

    override fun pyGetAttrOrNull(name: String): Any? = backingValues[name]

    override fun pySetAttr(
        name: String,
        value: Any?,
    ) {
        backingValues[name] = value
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is PyNamespace && backingValues == other.backingValues)

    override fun hashCode(): Int = backingValues.hashCode()

    override fun toString(): String =
        backingValues.entries.joinToString(
            prefix = "Namespace(",
            postfix = ")",
        ) { (key, value) -> "$key=${pyRepr(value)}" }
}

public class PyArgumentGroup internal constructor(
    private val parser: PyArgumentParser,
    private val groupId: Int,
) {
    public fun addArgument(
        vararg names: String,
        dest: String? = null,
        action: String? = null,
        constValue: Any? = null,
        defaultValue: Any? = null,
        nargs: Any? = null,
        help: String? = null,
        version: String? = null,
    ) {
        parser.registerArgument(
            names = names.toList(),
            dest = dest,
            action = action,
            constValue = constValue,
            defaultValue = defaultValue,
            nargs = nargs,
            help = help,
            version = version,
            mutexGroupId = groupId,
        )
    }
}

public class PyArgumentParser(
    public val prog: String? = null,
    public val description: String? = null,
) {
    private data class ArgumentSpec(
        val optionNames: List<String>,
        val positionalName: String?,
        val dest: String,
        val action: String,
        val constValue: Any?,
        val defaultValue: Any?,
        val nargs: Any?,
        val help: String?,
        val version: String?,
        val mutexGroupId: Int?,
    )

    private val optionSpecs: MutableList<ArgumentSpec> = mutableListOf()
    private val optionByFlag: MutableMap<String, ArgumentSpec> = linkedMapOf()
    private val positionalSpecs: MutableList<ArgumentSpec> = mutableListOf()
    private var nextGroupId: Int = 1

    public fun addArgument(
        vararg names: String,
        dest: String? = null,
        action: String? = null,
        constValue: Any? = null,
        defaultValue: Any? = null,
        nargs: Any? = null,
        help: String? = null,
        version: String? = null,
    ) {
        registerArgument(
            names = names.toList(),
            dest = dest,
            action = action,
            constValue = constValue,
            defaultValue = defaultValue,
            nargs = nargs,
            help = help,
            version = version,
            mutexGroupId = null,
        )
    }

    public fun addMutuallyExclusiveGroup(): PyArgumentGroup {
        val id = nextGroupId++
        return PyArgumentGroup(parser = this, groupId = id)
    }

    public fun error(message: String): Nothing {
        val prefix = prog?.let { "$it: " }.orEmpty()
        val full = "${prefix}error: $message"
        PySys.stderr.write("$full\n")
        throw PyArgparseExit(full, code = 2)
    }

    internal fun registerArgument(
        names: List<String>,
        dest: String?,
        action: String?,
        constValue: Any?,
        defaultValue: Any?,
        nargs: Any?,
        help: String?,
        version: String?,
        mutexGroupId: Int?,
    ) {
        require(names.isNotEmpty()) { "add_argument requires at least one name or flag" }
        val isOptional = names.any { it.startsWith("-") }
        val effectiveAction = action ?: "store"
        val resolvedDest =
            dest ?: if (isOptional) {
                val preferred = names.firstOrNull { it.startsWith("--") } ?: names.first()
                preferred.trimStart('-').replace('-', '_')
            } else {
                names.first().replace('-', '_')
            }
        val effectiveDefault =
            when {
                defaultValue != null -> defaultValue
                effectiveAction == "store_true" -> false
                effectiveAction == "store_false" -> true
                !isOptional && (nargs == "*" || nargs == "+") -> emptyList<String>()
                else -> null
            }
        val spec =
            ArgumentSpec(
                optionNames = if (isOptional) names else emptyList(),
                positionalName = if (isOptional) null else names.first(),
                dest = resolvedDest,
                action = effectiveAction,
                constValue = constValue,
                defaultValue = effectiveDefault,
                nargs = nargs,
                help = help,
                version = version,
                mutexGroupId = mutexGroupId,
            )
        if (isOptional) {
            optionSpecs.add(spec)
            for (flag in names) {
                optionByFlag[flag] = spec
            }
        } else {
            positionalSpecs.add(spec)
        }
    }

    public fun parseArgs(args: List<String>? = null): PyNamespace {
        val tokens = args.orEmpty()
        val result = linkedMapOf<String, Any?>()
        for (spec in optionSpecs) {
            if (spec.action != "version") {
                result[spec.dest] = spec.defaultValue
            }
        }
        for (spec in positionalSpecs) {
            result[spec.dest] = spec.defaultValue
        }

        val usedMutexGroups = linkedMapOf<Int, String>()
        val positionals = ArrayList<String>()
        var idx = 0
        var optionsDone = false
        while (idx < tokens.size) {
            val token = tokens[idx]
            if (!optionsDone && token == "--") {
                optionsDone = true
                idx++
                continue
            }
            if (!optionsDone && token.startsWith("--")) {
                val eqIdx = token.indexOf('=')
                val flag = if (eqIdx >= 0) token.substring(0, eqIdx) else token
                val inlineVal = if (eqIdx >= 0) token.substring(eqIdx + 1) else null
                val spec =
                    optionByFlag[flag]
                        ?: throw IllegalArgumentException("unrecognized arguments: $token")
                idx +=
                    applyOption(
                        spec = spec,
                        flag = flag,
                        inlineVal = inlineVal,
                        tokens = tokens,
                        nextIndex = idx + 1,
                        result = result,
                        usedMutexGroups = usedMutexGroups,
                    )
                continue
            }
            if (!optionsDone && token.startsWith("-") && token.length > 1) {
                val spec = optionByFlag[token]
                if (spec != null) {
                    idx +=
                        applyOption(
                            spec = spec,
                            flag = token,
                            inlineVal = null,
                            tokens = tokens,
                            nextIndex = idx + 1,
                            result = result,
                            usedMutexGroups = usedMutexGroups,
                        )
                } else {
                    for (chIdx in 1 until token.length) {
                        val shortFlag = "-${token[chIdx]}"
                        val shortSpec =
                            optionByFlag[shortFlag]
                                ?: throw IllegalArgumentException("unrecognized arguments: $shortFlag")
                        val remaining =
                            if (chIdx + 1 < token.length && shortSpec.action == "store") {
                                token.substring(chIdx + 1)
                            } else {
                                null
                            }
                        val step =
                            applyOption(
                                spec = shortSpec,
                                flag = shortFlag,
                                inlineVal = remaining,
                                tokens = tokens,
                                nextIndex = idx + 1,
                                result = result,
                                usedMutexGroups = usedMutexGroups,
                            )
                        if (remaining != null || step > 1) {
                            idx += step - 1
                            break
                        }
                    }
                    idx++
                }
                continue
            }
            positionals.add(token)
            idx++
        }

        assignPositionals(positionals, result)
        return PyNamespace(result)
    }

    private fun applyOption(
        spec: ArgumentSpec,
        flag: String,
        inlineVal: String?,
        tokens: List<String>,
        nextIndex: Int,
        result: MutableMap<String, Any?>,
        usedMutexGroups: MutableMap<Int, String>,
    ): Int {
        val gid = spec.mutexGroupId
        if (gid != null) {
            val prev = usedMutexGroups[gid]
            if (prev != null && prev != flag) {
                throw IllegalArgumentException("argument $flag: not allowed with argument $prev")
            }
            usedMutexGroups[gid] = flag
        }
        return when (spec.action) {
            "store_true" -> {
                result[spec.dest] = true
                1
            }
            "store_false" -> {
                result[spec.dest] = false
                1
            }
            "store_const" -> {
                result[spec.dest] = spec.constValue
                1
            }
            "version" -> {
                val msg = spec.version ?: prog.orEmpty()
                println(msg)
                throw PyArgparseExit(msg, code = 0)
            }
            "store" -> {
                if (inlineVal != null) {
                    result[spec.dest] = inlineVal
                    1
                } else {
                    if (nextIndex >= tokens.size) {
                        throw IllegalArgumentException("argument $flag: expected one argument")
                    }
                    result[spec.dest] = tokens[nextIndex]
                    2
                }
            }
            else -> throw IllegalArgumentException("Unsupported argparse action: ${spec.action}")
        }
    }

    private fun assignPositionals(
        positionals: List<String>,
        result: MutableMap<String, Any?>,
    ) {
        var posIdx = 0
        for (spec in positionalSpecs) {
            when (spec.nargs) {
                "*" -> {
                    result[spec.dest] = positionals.subList(posIdx, positionals.size).toList()
                    posIdx = positionals.size
                }
                "+" -> {
                    if (posIdx >= positionals.size) {
                        throw IllegalArgumentException(
                            "the following arguments are required: ${spec.positionalName}",
                        )
                    }
                    result[spec.dest] = positionals.subList(posIdx, positionals.size).toList()
                    posIdx = positionals.size
                }
                "?" -> {
                    result[spec.dest] = if (posIdx < positionals.size) positionals[posIdx++] else spec.defaultValue
                }
                else -> {
                    if (posIdx >= positionals.size) {
                        throw IllegalArgumentException(
                            "the following arguments are required: ${spec.positionalName}",
                        )
                    }
                    result[spec.dest] = positionals[posIdx++]
                }
            }
        }
        if (posIdx < positionals.size) {
            throw IllegalArgumentException(
                "unrecognized arguments: ${positionals.subList(posIdx, positionals.size).joinToString(" ")}",
            )
        }
    }
}
