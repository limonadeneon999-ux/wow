import Foundation

/// Single entry point for the shared container. The app and both extensions
/// resolve the same directories through this type, which keeps the on-disk
/// contract in one place.
public final class VoidEnvironment: @unchecked Sendable {
    public static let shared = VoidEnvironment()

    public let root: URL
    public let settings: SettingsStore
    public let stats: StatsStore
    public let rulePacks: RulePackStore
    public let exceptions: SiteExceptionStore

    public init(root: URL = VoidPaths.sharedRoot()) {
        self.root = root
        try? VoidPaths.ensureDirectory(root)
        self.settings = SettingsStore(directory: root)
        self.stats = StatsStore(directory: root.appendingPathComponent("Stats", isDirectory: true))
        self.rulePacks = RulePackStore(root: root)
        self.exceptions = SiteExceptionStore(directory: root)
        VoidLog.shared.configure(directory: root)
    }

    public func diagnostics() -> DiagnosticReport {
        VoidDiagnostics.report(
            store: rulePacks,
            stats: stats,
            exceptions: exceptions,
            settings: settings.current()
        )
    }

    /// First-launch bootstrap: install the rule pack shipped inside the app
    /// bundle so protection works before any network request happens.
    @discardableResult
    public func installBundledPackIfNeeded(bundle: Bundle = .main) -> Bool {
        guard rulePacks.activePack() == nil else { return false }
        guard let packURL = bundle.url(forResource: "void-filters-manifest", withExtension: "json"),
              let manifestData = try? Data(contentsOf: packURL),
              let manifest = try? JSONDecoder().decode(RulePackManifest.self, from: manifestData),
              let cbURL = bundle.url(forResource: "void-content-blocker", withExtension: "json"),
              let dnrURL = bundle.url(forResource: "void-dnr", withExtension: "json"),
              let cbData = try? Data(contentsOf: cbURL),
              let dnrData = try? Data(contentsOf: dnrURL) else {
            VoidLog.shared.warning("bundled rule pack not found in app bundle")
            return false
        }

        do {
            try rulePacks.install(
                RulePackStore.InstallRequest(
                    manifest: manifest,
                    contentBlockerJSON: cbData,
                    dnrJSON: dnrData
                )
            )
            VoidLog.shared.info("installed bundled rule pack", metadata: ["rules": "\(manifest.ruleCounts.contentBlocker)"])
            return true
        } catch {
            VoidLog.shared.error("bundled rule pack rejected", metadata: ["reason": "\(error)"])
            return false
        }
    }
}
