import XCTest
@testable import VOIDCore

final class RulePackStoreTests: XCTestCase {
    private var directory: URL!
    private var store: RulePackStore!

    override func setUpWithError() throws {
        directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("void-packs-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        store = RulePackStore(root: directory)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(at: directory)
    }

    func makePack(
        generatedAt: String = "2026-01-01T00:00:00.000Z",
        rules: [ContentBlockerRule]? = nil,
        dnr: [DNRRule]? = nil
    ) -> RulePackStore.InstallRequest {
        let contentBlocker = rules ?? [
            ContentBlockerRule(
                trigger: .init(urlFilter: "^https://ads\\.example\\.com/.*", resourceType: ["script"]),
                action: .init(type: .block)
            ),
            ContentBlockerRule(
                trigger: .init(urlFilter: ".*", ifDomain: ["*news.example"]),
                action: .init(type: .cssDisplayNone, selector: ".ad-slot")
            ),
        ]
        let dnrRules = dnr ?? [
            DNRRule(id: 1, priority: 10, action: .init(type: "block"), condition: .init(urlFilter: "||ads.example.com^"))
        ]
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        let cbData = try! encoder.encode(contentBlocker)
        let dnrData = try! encoder.encode(dnrRules)
        let manifest = RulePackManifest(
            identifier: "void-core",
            displayName: "VOID Core",
            generatedAt: generatedAt,
            ruleCounts: .init(contentBlocker: contentBlocker.count, dnr: dnrRules.count),
            budgets: .init(contentBlocker: 60_000, dnr: 12_000),
            sources: [
                .init(
                    id: "void-base",
                    name: "VOID Base",
                    license: "MIT",
                    homepage: nil,
                    category: "ads",
                    priority: 10,
                    sha256: "abc",
                    rules: .init(network: 1, cosmetic: 0, dropped: 0)
                )
            ],
            diagnostics: [:],
            hashes: .init(
                contentBlocker: SHA256.hexDigest(cbData),
                dnr: SHA256.hexDigest(dnrData)
            )
        )
        return RulePackStore.InstallRequest(manifest: manifest, contentBlockerJSON: cbData, dnrJSON: dnrData)
    }

    func testActivePackPayloadExposesOnlyCosmeticRules() throws {
        _ = try store.install(makePack())
        guard let payload = store.activePackPayload() else {
            return XCTFail("expected a payload for the active pack")
        }
        XCTAssertEqual(payload.version, store.activeVersion())

        let dnr = try XCTUnwrap(
            JSONSerialization.jsonObject(with: Data(payload.dnrRulesJSON.utf8)) as? [[String: Any]]
        )
        XCTAssertEqual(dnr.count, 1, "network rules travel verbatim")

        let cosmetic = try XCTUnwrap(
            JSONSerialization.jsonObject(with: Data(payload.cosmeticRulesJSON.utf8)) as? [[String: Any]]
        )
        XCTAssertEqual(cosmetic.count, 1)
        let action = try XCTUnwrap(cosmetic.first?["action"] as? [String: Any])
        XCTAssertEqual(action["type"] as? String, "css-display-none")
        XCTAssertEqual(action["selector"] as? String, ".ad-slot")
    }

    func testActivePackPayloadIsRefusedWithoutAPack() {
        XCTAssertNil(RulePackStore(root: directory.appendingPathComponent("empty")).activePackPayload())
    }

    func testInstallMakesPackActiveAndLoadable() throws {
        let pack = try store.install(makePack())
        XCTAssertTrue(pack.isValid)
        XCTAssertEqual(store.activeVersion(), pack.version)
        XCTAssertEqual(store.installedPacks().count, 1)
        XCTAssertEqual(store.activePack()?.manifest.ruleCounts.contentBlocker, 2)
        XCTAssertNotNil(store.contentBlockerData(for: pack))
    }

    func testTamperedRulePackIsRejectedAndNothingIsWritten() {
        var request = makePack()
        request.contentBlockerJSON = Data("[]".utf8)
        XCTAssertThrowsError(try store.install(request)) { error in
            guard case VoidError.invalidRulePack = error else {
                return XCTFail("unexpected error \(error)")
            }
        }
        XCTAssertNil(store.activeVersion())
        XCTAssertTrue(store.installedPacks().isEmpty)
    }

    func testInvalidRuleIsRejected() {
        let broken = [
            ContentBlockerRule(
                trigger: .init(urlFilter: "(unclosed"),
                action: .init(type: .block)
            )
        ]
        XCTAssertThrowsError(try store.install(makePack(rules: broken)))
    }

    func testRollbackReturnsToPreviousPack() throws {
        let first = try store.install(makePack(generatedAt: "2026-01-01T00:00:00.000Z"))
        let second = try store.install(makePack(generatedAt: "2026-02-01T00:00:00.000Z"))
        XCTAssertNotEqual(first.version, second.version)
        XCTAssertEqual(store.activeVersion(), second.version)

        let rolledBack = try store.rollback()
        XCTAssertEqual(rolledBack?.version, first.version)
        XCTAssertEqual(store.activeVersion(), first.version)
        XCTAssertEqual(store.history().first?.action, "rollback")
    }

    func testRollbackWithoutPreviousPackThrows() throws {
        try store.install(makePack())
        XCTAssertThrowsError(try store.rollback())
    }

    func testActivateSwitchesBetweenInstalledPacks() throws {
        let first = try store.install(makePack(generatedAt: "2026-01-01T00:00:00.000Z"))
        let second = try store.install(makePack(generatedAt: "2026-02-01T00:00:00.000Z"))
        try store.activate(version: first.version)
        XCTAssertEqual(store.activeVersion(), first.version)
        try store.activate(version: second.version)
        XCTAssertEqual(store.activeVersion(), second.version)
    }

    func testCannotRemoveActivePack() throws {
        let pack = try store.install(makePack())
        XCTAssertThrowsError(try store.remove(version: pack.version))
    }

    func testDuplicateInstallIsIdempotent() throws {
        let pack = try store.install(makePack())
        let again = try store.install(makePack())
        XCTAssertEqual(pack.version, again.version)
        XCTAssertEqual(store.installedPacks().count, 1)
    }

    func testManifestRoundTripPreservesLicenses() throws {
        let pack = try store.install(makePack())
        let reloaded = try XCTUnwrap(store.loadPack(at: pack.directory))
        XCTAssertEqual(reloaded.manifest.sources.first?.license, "MIT")
        XCTAssertEqual(reloaded.manifest.schemaVersion, VoidConstants.rulePackSchemaVersion)
    }
    func testPackValidationIsCachedUntilTheFilesChange() throws {
        let request = makePack()
        let pack = try store.install(request)

        let first = try XCTUnwrap(store.installedPacks().first)
        XCTAssertEqual(first.version, pack.version)
        XCTAssertTrue(first.isValid)

        // Rewrite the content blocker file with a rule the validator rejects:
        // the cache must notice the change and re-validate.
        let broken = try JSONEncoder().encode([
            ContentBlockerRule(
                trigger: .init(urlFilter: "([unclosed"),
                action: .init(type: .block)
            ),
        ])
        try broken.write(to: pack.directory.appendingPathComponent("content-blocker.json"))

        let second = try XCTUnwrap(store.installedPacks().first)
        XCTAssertFalse(second.isValid, "a changed pack must be validated again")
    }
}

final class RuleValidatorTests: XCTestCase {
    func testRejectsUnknownResourceType() {
        let rule = ContentBlockerRule(
            trigger: .init(urlFilter: ".*", resourceType: ["hologram"]),
            action: .init(type: .block)
        )
        XCTAssertNotNil(RuleValidator.check(rule: rule))
    }

    func testRejectsCssRuleWithoutSelector() {
        let rule = ContentBlockerRule(trigger: .init(urlFilter: ".*"), action: .init(type: .cssDisplayNone))
        XCTAssertNotNil(RuleValidator.check(rule: rule))
    }

    func testAcceptsValidRule() {
        let rule = ContentBlockerRule(
            trigger: .init(urlFilter: ".*", resourceType: ["script"], loadType: ["third-party"]),
            action: .init(type: .block)
        )
        XCTAssertNil(RuleValidator.check(rule: rule))
    }

    func testDetectsConflictingFilters() {
        let rules = [
            ContentBlockerRule(trigger: .init(urlFilter: "||ads.example^"), action: .init(type: .block)),
            ContentBlockerRule(trigger: .init(urlFilter: "||ads.example^"), action: .init(type: .ignorePreviousRules)),
        ]
        XCTAssertEqual(RuleValidator.conflictCount(rules), 1)
    }

    func testDNRRequiresAFilter() {
        let rule = DNRRule(id: 1, priority: 1, action: .init(type: "block"), condition: .init())
        XCTAssertNotNil(RuleValidator.check(rule: rule))
    }
}

final class SettingsTests: XCTestCase {
    func testCorruptSettingsFallBackToSafeDefaults() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("void-settings-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }

        try Data("{not json".utf8).write(to: directory.appendingPathComponent("settings.json"))
        let store = SettingsStore(directory: directory)
        XCTAssertTrue(store.current().protectionEnabled)
        XCTAssertEqual(store.current().aggressiveness, .balanced)
        XCTAssertTrue(FileManager.default.fileExists(
            atPath: directory.appendingPathComponent("settings.corrupt.json").path
        ))
    }

    func testPartialSettingsKeepDefaults() throws {
        let json = #"{"aggressiveness":"strict"}"#
        let settings = try JSONDecoder().decode(VoidSettings.self, from: Data(json.utf8))
        XCTAssertEqual(settings.aggressiveness, .strict)
        XCTAssertTrue(settings.networkFilteringEnabled)
        XCTAssertEqual(settings.logRetentionDays, 14)
    }

    func testPausedDomainsMatchSubdomains() {
        var settings = VoidSettings()
        settings.setPaused(true, for: "example.com")
        XCTAssertTrue(settings.isPaused(domain: "example.com"))
        XCTAssertTrue(settings.isPaused(domain: "www.example.com"))
        XCTAssertFalse(settings.isPaused(domain: "notexample.com"))
        settings.setPaused(false, for: "example.com")
        XCTAssertFalse(settings.isPaused(domain: "www.example.com"))
    }

    func testAggressivenessThresholdsAreOrdered() {
        XCTAssertLessThan(VoidSettings.Aggressiveness.strict.heuristicThreshold,
                          VoidSettings.Aggressiveness.balanced.heuristicThreshold)
        XCTAssertLessThan(VoidSettings.Aggressiveness.balanced.heuristicThreshold,
                          VoidSettings.Aggressiveness.conservative.heuristicThreshold)
    }

    func testExceptionStoreGeneratesAllowRules() {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("void-exceptions-\(UUID().uuidString)", isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }

        let store = SiteExceptionStore(directory: directory)
        store.setPaused(true, domain: "news.example")
        XCTAssertTrue(store.isPaused(domain: "news.example"))
        let rules = store.dnrAllowRules()
        XCTAssertEqual(rules.count, 1)
        XCTAssertEqual(rules[0].action.type, "allow")
        XCTAssertEqual(rules[0].condition.domains, ["news.example"])
        XCTAssertGreaterThan(rules[0].priority, 400)
    }

    func testDiagnosticsNeverReportPassWithoutAPack() {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("void-diag-\(UUID().uuidString)", isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }

        let report = VoidDiagnostics.report(
            store: RulePackStore(root: directory),
            stats: StatsStore(directory: directory),
            exceptions: SiteExceptionStore(directory: directory),
            settings: VoidSettings()
        )
        XCTAssertEqual(report.worstStatus, .failure)
        XCTAssertEqual(report.checks.first?.status, .failure)
    }

}
