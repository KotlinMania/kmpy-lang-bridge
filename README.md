# kmpy-lang-bridge

Shared Kotlin Multiplatform protocols for Python transliteration, seeded
from KotlinMania template `95834cc`. Kotlin source is in `commonMain`.
The Gradle coordinate is `io.github.kotlinmania:kmpy-lang-bridge` and
packages use `io.github.kotlinmania.kmpy.lang`. Not published yet; use a
local Gradle composite when wiring up a consumer.

## Rich comparison

Translated classes can implement `PyRichComparison` beside a Kotlin
superclass. Lower Python comparisons to `pyCompare(left, op, right)`.
`PyComparison.Value(false)` is an answer, whereas
`PyComparison.Declined` is the Python protocol's `NotImplemented` return
value. It is not a stub and never stands in for missing translator work.

The dispatcher tries the reflected hook first for a strict nominal right
subtype, does not retry it, and preserves arbitrary hook results. After
both operands decline, equality uses identity and ordering raises
`PyTypeError`. Types have explicit nominal ancestry, not platform reflection.
Type registration, general Python MRO, builtin numeric/string behavior,
truth conversion, and emitter wiring are not part of this first slice.
The implementation follows the [Python rich comparison contract][comparison].

```sh
./gradlew --offline -Pproject.target.android=false \
  jvmTest macosArm64Test compileKotlinJs compileKotlinWasmJs compileKotlinWasmWasi
```

[comparison]: https://docs.python.org/3/reference/datamodel.html#object.__lt__

## Binary reads

`PyStruct.calcsize` and `PyStruct.unpack` provide a portable subset of
Python's unsigned binary layouts (`B/H/I/Q`, and padding `x`).
Multi-byte layouts must specify byte order. The result preserves all 64
bits of `Q` as `ULong`; the layout is bounded by Kotlin array indexing.
`PyBinaryReader` represents a binary stream read independent of platform.
