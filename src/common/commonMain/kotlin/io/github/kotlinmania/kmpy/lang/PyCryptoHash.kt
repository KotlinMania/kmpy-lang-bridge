package io.github.kotlinmania.kmpy.lang

import io.github.kotlinmania.constanttimeeq.constantTimeEq
import io.github.kotlinmania.hmac.Hmac
import io.github.kotlinmania.sha1.Sha1
import io.github.kotlinmania.sha2.Sha224
import io.github.kotlinmania.sha2.Sha256
import io.github.kotlinmania.sha2.Sha384
import io.github.kotlinmania.sha2.Sha512

public enum class PyDigestAlgorithm(
    public val algorithmName: String,
    public val digestSize: Int,
) {
    SHA1("sha1", 20),
    SHA224("sha224", 28),
    SHA256("sha256", 32),
    SHA384("sha384", 48),
    SHA512("sha512", 64),
    ;

    public companion object {
        public fun fromAny(value: Any?): PyDigestAlgorithm =
            when (value) {
                is PyDigestAlgorithm -> value
                is PyHashConstructor -> value.algorithm
                is PyHashObject -> value.algorithm
                is String ->
                    when (value.lowercase()) {
                        "sha1" -> SHA1
                        "sha224" -> SHA224
                        "sha256" -> SHA256
                        "sha384" -> SHA384
                        "sha512" -> SHA512
                        else -> throw IllegalArgumentException("Unsupported hash algorithm: $value")
                    }
                else -> throw IllegalArgumentException("Unsupported hash algorithm: $value")
            }
    }
}

public class PyHashObject(
    internal val algorithm: PyDigestAlgorithm,
    initialData: ByteArray = ByteArray(0),
) {
    private val chunks: MutableList<ByteArray> =
        if (initialData.isEmpty()) mutableListOf() else mutableListOf(initialData.copyOf())

    public val name: String
        get() = algorithm.algorithmName

    public val digestSize: Int
        get() = algorithm.digestSize

    public fun update(data: ByteArray) {
        if (data.isNotEmpty()) {
            chunks += data.copyOf()
        }
    }

    public fun digest(): ByteArray {
        val total = chunks.sumOf { it.size }
        val combined = ByteArray(total)
        var pos = 0
        for (chunk in chunks) {
            chunk.copyInto(combined, pos)
            pos += chunk.size
        }
        return PyHashlib.digest(algorithm, combined)
    }

    public fun hexdigest(): String = PyBinascii.b2aHex(digest()).decodeToString()
}

public class PyHashConstructor(
    public val algorithm: PyDigestAlgorithm,
) : PyVarargCallable {
    public val name: String
        get() = algorithm.algorithmName

    public val digestSize: Int
        get() = algorithm.digestSize

    public operator fun invoke(data: ByteArray = ByteArray(0)): PyHashObject = PyHashObject(algorithm, data)

    override fun call(
        args: List<Any?>,
        kwargs: Map<String, Any?>,
    ): PyHashObject {
        val raw = args.firstOrNull() ?: kwargs["data"]
        val bytes =
            when (raw) {
                null -> ByteArray(0)
                is ByteArray -> raw
                else -> throw IllegalArgumentException("hashlib expects bytes data")
            }
        return PyHashObject(algorithm, bytes)
    }
}

public object PyHashlib {
    public val SHA1: PyHashConstructor = PyHashConstructor(PyDigestAlgorithm.SHA1)
    public val SHA224: PyHashConstructor = PyHashConstructor(PyDigestAlgorithm.SHA224)
    public val SHA256: PyHashConstructor = PyHashConstructor(PyDigestAlgorithm.SHA256)
    public val SHA384: PyHashConstructor = PyHashConstructor(PyDigestAlgorithm.SHA384)
    public val SHA512: PyHashConstructor = PyHashConstructor(PyDigestAlgorithm.SHA512)

    public fun sha1(data: ByteArray = ByteArray(0)): ByteArray = Sha1.digest(data)

    public fun sha224(data: ByteArray = ByteArray(0)): ByteArray = Sha224.digest(data)

    public fun sha256(data: ByteArray = ByteArray(0)): ByteArray = Sha256.digest(data)

    public fun sha384(data: ByteArray = ByteArray(0)): ByteArray = Sha384.digest(data)

    public fun sha512(data: ByteArray = ByteArray(0)): ByteArray = Sha512.digest(data)

    public fun digest(
        algorithm: PyDigestAlgorithm,
        data: ByteArray,
    ): ByteArray =
        when (algorithm) {
            PyDigestAlgorithm.SHA1 -> sha1(data)
            PyDigestAlgorithm.SHA224 -> sha224(data)
            PyDigestAlgorithm.SHA256 -> sha256(data)
            PyDigestAlgorithm.SHA384 -> sha384(data)
            PyDigestAlgorithm.SHA512 -> sha512(data)
        }
}

public class PyHmacObject(
    private val key: ByteArray,
    initialMsg: ByteArray = ByteArray(0),
    private val algorithm: PyDigestAlgorithm,
) {
    private val chunks: MutableList<ByteArray> =
        if (initialMsg.isEmpty()) mutableListOf() else mutableListOf(initialMsg.copyOf())

    public fun update(data: ByteArray) {
        if (data.isNotEmpty()) {
            chunks += data.copyOf()
        }
    }

    public fun digest(): ByteArray {
        val total = chunks.sumOf { it.size }
        val combined = ByteArray(total)
        var pos = 0
        for (chunk in chunks) {
            chunk.copyInto(combined, pos)
            pos += chunk.size
        }
        return PyHmac.digest(key, combined, algorithm)
    }

    public fun hexdigest(): String = PyBinascii.b2aHex(digest()).decodeToString()
}

public object PyHmac {
    public fun new(
        key: ByteArray,
        msg: ByteArray? = null,
        digestmod: Any? = null,
    ): PyHmacObject {
        val alg = PyDigestAlgorithm.fromAny(digestmod)
        return PyHmacObject(key.copyOf(), msg ?: ByteArray(0), alg)
    }

    public fun digest(
        key: ByteArray,
        msg: ByteArray,
        algorithm: PyDigestAlgorithm,
    ): ByteArray =
        when (algorithm) {
            PyDigestAlgorithm.SHA1 ->
                Hmac
                    .fromDigest(blockSize = 64, outputSize = 20, algName = "Sha1", key = key, digest = Sha1::digest)
                    .chain(msg)
                    .finalizeFixed()
            PyDigestAlgorithm.SHA224 ->
                Hmac
                    .fromDigest(blockSize = 64, outputSize = 28, algName = "Sha224", key = key, digest = Sha224::digest)
                    .chain(msg)
                    .finalizeFixed()
            PyDigestAlgorithm.SHA256 ->
                Hmac
                    .fromDigest(blockSize = 64, outputSize = 32, algName = "Sha256", key = key, digest = Sha256::digest)
                    .chain(msg)
                    .finalizeFixed()
            PyDigestAlgorithm.SHA384 ->
                Hmac
                    .fromDigest(blockSize = 128, outputSize = 48, algName = "Sha384", key = key, digest = Sha384::digest)
                    .chain(msg)
                    .finalizeFixed()
            PyDigestAlgorithm.SHA512 ->
                Hmac
                    .fromDigest(blockSize = 128, outputSize = 64, algName = "Sha512", key = key, digest = Sha512::digest)
                    .chain(msg)
                    .finalizeFixed()
        }

    public fun digest(
        key: ByteArray,
        msg: ByteArray,
        digestmod: Any?,
    ): ByteArray = digest(key, msg, PyDigestAlgorithm.fromAny(digestmod))

    public fun compareDigest(
        a: ByteArray,
        b: ByteArray,
    ): Boolean = constantTimeEq(a, b)

    public fun compareDigest(
        a: String,
        b: String,
    ): Boolean = constantTimeEq(a.encodeToByteArray(), b.encodeToByteArray())
}

public fun pyDigest(obj: Any?): ByteArray =
    when (obj) {
        is PyHashObject -> obj.digest()
        is PyHmacObject -> obj.digest()
        else -> throw IllegalArgumentException("Object has no digest(): $obj")
    }

public fun pyHashDigestSize(obj: Any?): Int =
    when (obj) {
        is PyHashObject -> obj.digestSize
        is PyHashConstructor -> obj.digestSize
        is PyDigestAlgorithm -> obj.digestSize
        else -> throw IllegalArgumentException("Object has no digest_size: $obj")
    }

public fun pyHashName(obj: Any?): String =
    when (obj) {
        is PyHashObject -> obj.name
        is PyHashConstructor -> obj.name
        is PyDigestAlgorithm -> obj.algorithmName
        else -> throw IllegalArgumentException("Object has no name: $obj")
    }
