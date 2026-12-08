#if canImport(Testing)
import Testing
import KmpyLangBridge

@Suite("KmpyLangBridge Swift Export Tests")
struct KmpyLangBridgeExportTests {
    @Test("Python stdlib helpers work via Swift Export")
    func testBridgeExports() throws {
        #expect(pySplitWhitespace(text: "a  b\tc") == ["a", "b", "c"])
        #expect(pyUrlQuote(string: "a/b c", safe: "/") == "a/b%20c")
        #expect(pyUrlQuote(string: "a/b c", safe: "") == "a%2Fb%20c")
        #expect(PyUnicodeData.shared.normalize(form: "NFC", unistr: "e\u{0301}") == "\u{00E9}")
        #expect(pyBytesDecode(data: pyStrEncode(text: "bücher", encoding: "punycode", errors: "strict"), encoding: "punycode", errors: "strict") == "bücher")
        #expect(PyBisect.shared.bisectLeft(a: [Int32(10), Int32(20), Int32(30)], x: Int32(20), lo: Int32(0), hi: nil) == Int32(1))
        let big = PyBigInt.Companion.shared.of(text: "123456789012345678901234567890", radix: Int32(10))
        #expect(big.bitLength() == Int32(97))
        #expect(PyHashObject(algorithm: PyDigestAlgorithm.SHA1, initialData: pyStrEncode(text: "abc", encoding: "utf-8", errors: "strict")).hexdigest() == "a9993e364706816aba3e25717850c26c9cd0d89d")
    }
}
#elseif canImport(XCTest)
import XCTest
import KmpyLangBridge

final class KmpyLangBridgeExportTests: XCTestCase {
    func testBridgeExports() throws {
        XCTAssertEqual(pySplitWhitespace(text: "a  b\tc"), ["a", "b", "c"])
        XCTAssertEqual(pyUrlQuote(string: "a/b c", safe: "/"), "a/b%20c")
        XCTAssertEqual(pyUrlQuote(string: "a/b c", safe: ""), "a%2Fb%20c")
        XCTAssertEqual(PyUnicodeData.shared.normalize(form: "NFC", unistr: "e\u{0301}"), "\u{00E9}")
        XCTAssertEqual(pyBytesDecode(data: pyStrEncode(text: "bücher", encoding: "punycode", errors: "strict"), encoding: "punycode", errors: "strict"), "bücher")
        XCTAssertEqual(PyBisect.shared.bisectLeft(a: [Int32(10), Int32(20), Int32(30)], x: Int32(20), lo: Int32(0), hi: nil), Int32(1))
        let big = PyBigInt.Companion.shared.of(text: "123456789012345678901234567890", radix: Int32(10))
        XCTAssertEqual(big.bitLength(), Int32(97))
        XCTAssertEqual(PyHashObject(algorithm: PyDigestAlgorithm.SHA1, initialData: pyStrEncode(text: "abc", encoding: "utf-8", errors: "strict")).hexdigest(), "a9993e364706816aba3e25717850c26c9cd0d89d")
    }
}
#endif
