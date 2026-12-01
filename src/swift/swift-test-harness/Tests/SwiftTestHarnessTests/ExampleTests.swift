#if canImport(Testing)
import Testing
import KmpyLangBridge

@Suite("KmpyLangBridge Swift Export Tests")
struct KmpyLangBridgeExportTests {
    @Test("String helpers and HTTP value types work via Swift Export")
    func testBridgeExports() throws {
        #expect(pyToCamel(text: "hello_world") == "helloWorld")
        #expect(pySplitWhitespace(text: "a  b\tc") == ["a", "b", "c"])
        #expect(PyHttpUrl(raw: "https://example.com/a").resolve(other: "/b").toString() == "https://example.com/b")
        #expect(PyHttpQueryParams(raw: "k=1&k=2").getList(key: "k") == ["1", "2"])
    }
}
#elseif canImport(XCTest)
import XCTest
import KmpyLangBridge

final class KmpyLangBridgeExportTests: XCTestCase {
    func testBridgeExports() throws {
        XCTAssertEqual(pyToCamel(text: "hello_world"), "helloWorld")
        XCTAssertEqual(pySplitWhitespace(text: "a  b\tc"), ["a", "b", "c"])
        XCTAssertEqual(
            PyHttpUrl(raw: "https://example.com/a").resolve(other: "/b").toString(),
            "https://example.com/b"
        )
        XCTAssertEqual(PyHttpQueryParams(raw: "k=1&k=2").getList(key: "k"), ["1", "2"])
    }
}
#endif
