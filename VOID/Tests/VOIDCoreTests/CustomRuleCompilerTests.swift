import XCTest
@testable import VOIDCore

final class SHA256Tests: XCTestCase {
    func testKnownVectors() {
        XCTAssertEqual(
            SHA256.hexDigest(""),
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        )
        XCTAssertEqual(
            SHA256.hexDigest("abc"),
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        )
        XCTAssertEqual(
            SHA256.hexDigest("The quick brown fox jumps over the lazy dog"),
            "d7a8fbb307d7809469ca9abcb0082e4f8d5651e46d3cdb762d02d0bf37c9e592"
        )
    }

    func testLongInputIsChunked() {
        let input = String(repeating: "void", count: 5_000)
        XCTAssertEqual(SHA256.hexDigest(input).count, 64)
        XCTAssertNotEqual(SHA256.hexDigest(input), SHA256.hexDigest(input + "x"))
    }
}

final class CustomRuleCompilerTests: XCTestCase {
    func testHostRuleBecomesAnchoredDNRRule() {
        let result = CustomRuleCompiler.compile("||ads.example.com^")
        XCTAssertEqual(result.dnrRules.count, 1)
        XCTAssertEqual(result.dnrRules[0].condition.urlFilter, "||ads.example.com^")
        XCTAssertEqual(result.dnrRules[0].action.type, "block")
        XCTAssertEqual(result.dnrRules[0].priority, 400)
    }

    func testExceptionHasHigherPriority() {
        let result = CustomRuleCompiler.compile("@@||cdn.example.com^")
        XCTAssertEqual(result.dnrRules[0].action.type, "allow")
        XCTAssertGreaterThan(result.dnrRules[0].priority, 400)
    }

    func testCosmeticAndExceptionSelectors() {
        let result = CustomRuleCompiler.compile("example.com##.ad-slot\n##.adsbygoogle\n@@example.com##.sponsor")
        XCTAssertEqual(result.cosmeticSelectors, [".ad-slot", ".adsbygoogle"])
        XCTAssertEqual(result.cosmeticExceptions, [".sponsor"])
        XCTAssertTrue(result.dnrRules.isEmpty)
    }

    func testInvalidLinesAreReportedNotGuessed() {
        let result = CustomRuleCompiler.compile("not a rule\n||bad host^\n##.ok")
        XCTAssertEqual(result.cosmeticSelectors, [".ok"])
        XCTAssertTrue(result.dnrRules.isEmpty)
        XCTAssertEqual(result.issues.count, 2)
        XCTAssertEqual(result.issues.first?.code, "custom-rule-invalid")
    }

    func testSelectorValidationRejectsUnbalancedBrackets() {
        XCTAssertTrue(CustomRuleCompiler.isValidSelector("div:has(> .ad)"))
        XCTAssertFalse(CustomRuleCompiler.isValidSelector("div:has(.ad"))
        XCTAssertFalse(CustomRuleCompiler.isValidSelector("div[data-ad"))
    }

    func testRuleIDRangeDoesNotCollideWithPackRules() {
        let result = CustomRuleCompiler.compile("||a.example^\n||b.example^")
        XCTAssertEqual(result.dnrRules.map(\.id), [900_000, 900_001])
        XCTAssertGreaterThan(CustomRuleCompiler.firstRuleID, VoidConstants.dnrRuleBudget)
    }

    func testUnsupportedABPSyntaxIsRejected() {
        let result = CustomRuleCompiler.compile("||ads.example^$redirect=noop.js")
        XCTAssertTrue(result.dnrRules.isEmpty)
        XCTAssertEqual(result.issues.count, 1)
        XCTAssertTrue(result.issues[0].detail.contains("options"))
    }

    func testCosmeticRuleKeepsDomainAndExclusions() {
        let result = CustomRuleCompiler.compile("news.example,~live.news.example##.promo")
        XCTAssertEqual(result.cosmeticRules.count, 1)
        let rule = result.cosmeticRules[0]
        XCTAssertEqual(rule.selector, ".promo")
        XCTAssertEqual(rule.domains, ["news.example"])
        XCTAssertEqual(rule.excludedDomains, ["live.news.example"])
        XCTAssertFalse(rule.exception)
        XCTAssertTrue(rule.applies(to: "news.example"))
        XCTAssertTrue(rule.applies(to: "world.news.example"))
        XCTAssertFalse(rule.applies(to: "live.news.example"))
        XCTAssertFalse(rule.applies(to: "other.example"))
    }

    func testExclusionOnlyRuleAppliesEverywhereElse() {
        let result = CustomRuleCompiler.compile("~quiet.example##.noise")
        let rule = result.cosmeticRules[0]
        XCTAssertTrue(rule.domains.isEmpty)
        XCTAssertTrue(rule.applies(to: "news.example"))
        XCTAssertFalse(rule.applies(to: "quiet.example"))
    }

    func testRegularExpressionsAreRejectedWithAReason() {
        let result = CustomRuleCompiler.compile("/ad[0-9]+/")
        XCTAssertTrue(result.dnrRules.isEmpty)
        XCTAssertEqual(result.issues.count, 1)
        XCTAssertTrue(result.issues[0].detail.contains("regular expressions"))
    }

    func testPathSubstringRuleStillWorks() {
        let result = CustomRuleCompiler.compile("/ads/banner.js")
        XCTAssertEqual(result.dnrRules[0].condition.urlFilter, "/ads/banner.js")
    }
}
