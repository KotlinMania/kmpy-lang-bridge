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
    }
}
#endif
