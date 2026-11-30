import AppKit
import Foundation
import SafariServices
import SwiftUI
import UniformTypeIdentifiers
import VOIDCore

/// Everything the UI reads and writes. The model owns no state of its own: it
/// reads VOIDCore stores and republishes snapshots, so the app can be relaunched
/// at any time without losing data.
@MainActor
final class AppModel: ObservableObject {
    @Published private(set) var snapshot: StatsSnapshot = StatsSnapshot()
    @Published private(set) var settings: VoidSettings = VoidSettings()
    @Published private(set) var packs: [InstalledRulePack] = []
    @Published private(set) var diagnostics: DiagnosticReport?
    @Published private(set) var extensionEnabled: Bool?
    @Published private(set) var extensionStateDetail: String = "Checking Safari…"
    @Published private(set) var lastRefresh: Date?
    @Published var importError: String?
    @Published var statusMessage: String?

    private let environment = VoidEnvironment.shared
    private var timer: Timer?
    // Diagnostics hash every rule pack on first read; recomputing them on every
    // tick would burn CPU for a report that has not changed.
    private var diagnosticsSignature = ""

    /// How often the dashboard re-reads the on-disk snapshot. The store is
    /// append-only and the UI does not need sub-second freshness.
    private static let refreshInterval: TimeInterval = 10

    var activePack: InstalledRulePack? {
        packs.first { $0.isActive }
    }

    var totalBlocked: Int { snapshot.total }

    var estimatedSavedBytes: Int {
        snapshot.estimatedBytesSaved(averageResponseBytes: settings.estimatedAverageResponseBytes)
    }

    // MARK: - Lifecycle

    func bootstrap() async {
        environment.installBundledPackIfNeeded()
        refreshFromDisk()
        await refreshExtensionState()
    }

    func startMonitoring() {
        guard timer == nil else { return }
        timer = Timer.scheduledTimer(withTimeInterval: Self.refreshInterval, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.refreshFromDisk() }
        }
        timer?.tolerance = 3
    }

    func stopMonitoring() {
        timer?.invalidate()
        timer = nil
    }

    func refresh() async {
        refreshFromDisk()
        await refreshExtensionState()
    }

    // MARK: - Reading

    func refreshFromDisk() {
        snapshot = environment.stats.currentSnapshot()
        settings = environment.settings.current()
        packs = environment.rulePacks.installedPacks()

        // Pack validation is cached by the store, so this signature is cheap and
        // the diagnostics report is only rebuilt when its inputs changed.
        let signature = [
            packs.first(where: { $0.isActive })?.version ?? "-",
            String(settings.protectionEnabled),
            settings.aggressiveness.rawValue,
            String(settings.customRules.hashValue),
            String(snapshot.lastEventAt?.timeIntervalSince1970 ?? 0),
        ].joined(separator: "|")
        if signature != diagnosticsSignature {
            diagnostics = environment.diagnostics()
            diagnosticsSignature = signature
        }
        lastRefresh = Date()
    }

    func refreshExtensionState() async {
        let state = await withCheckedContinuation { (continuation: CheckedContinuation<SFSafariExtensionState?, Never>) in
            SFSafariExtensionManager.getStateOfSafariExtension(
                withIdentifier: VoidConstants.extensionBundleIdentifier
            ) { state, _ in
                continuation.resume(returning: state)
            }
        }

        guard let state else {
            extensionEnabled = nil
            extensionStateDetail = "VOID extension not found. Build and run the app once, then enable VOID in Safari."
            return
        }
        extensionEnabled = state.isEnabled
        extensionStateDetail = state.isEnabled
            ? "Enabled in Safari"
            : "Disabled. Turn VOID on in Safari Settings › Extensions."
    }

    // MARK: - Settings

    func update(_ change: (inout VoidSettings) -> Void) {
        var updated = environment.settings.current()
        change(&updated)
        environment.settings.save(updated)
        settings = updated
        diagnostics = environment.diagnostics()
    }

    func setProtection(_ enabled: Bool) {
        update { $0.protectionEnabled = enabled }
    }

    func setPaused(_ paused: Bool, domain: String) {
        environment.exceptions.setPaused(paused, domain: domain)
        update { settings in
            if paused {
                if !settings.pausedDomains.contains(domain.lowercased()) {
                    settings.pausedDomains.append(domain.lowercased())
                }
            } else {
                settings.pausedDomains.removeAll { $0 == domain.lowercased() }
            }
        }
    }

    func isPaused(_ domain: String) -> Bool {
        environment.exceptions.isPaused(domain: domain)
    }

    var pausedSites: [SiteException] {
        environment.exceptions.all()
    }

    // MARK: - Rule packs

    func activate(_ pack: InstalledRulePack) {
        do {
            try environment.rulePacks.activate(version: pack.version)
            statusMessage = "Activated \(pack.version)"
            refreshFromDisk()
        } catch {
            statusMessage = "Could not activate: \(error.localizedDescription)"
        }
    }

    func rollback() {
        do {
            guard let pack = try environment.rulePacks.rollback() else { return }
            statusMessage = "Rolled back to \(pack.version)"
            refreshFromDisk()
        } catch {
            statusMessage = "Rollback failed: \(error.localizedDescription)"
        }
    }

    /// Import a rule pack produced by `npm run build:lists`.
    func importPack(from directory: URL) {
        let manifestURL = directory.appendingPathComponent("void-filters-manifest.json")
        let contentBlockerURL = directory.appendingPathComponent("void-content-blocker.json")
        let dnrURL = directory.appendingPathComponent("void-dnr.json")

        do {
            let manifest = try JSONDecoder().decode(RulePackManifest.self, from: Data(contentsOf: manifestURL))
            let request = RulePackStore.InstallRequest(
                manifest: manifest,
                contentBlockerJSON: try Data(contentsOf: contentBlockerURL),
                dnrJSON: try Data(contentsOf: dnrURL)
            )
            let pack = try environment.rulePacks.install(request)
            statusMessage = "Installed \(pack.version)"
            importError = nil
            refreshFromDisk()
        } catch {
            importError = "This folder is not a valid VOID rule pack: \(error.localizedDescription)"
        }
    }

    func pruneStatistics() {
        environment.stats.prune(olderThanDays: environment.settings.current().logRetentionDays)
        refreshFromDisk()
    }

    func clearStatistics() {
        environment.stats.clear()
        refreshFromDisk()
    }

    // MARK: - Safari

    func openSafariExtensionPreferences() {
        SFSafariApplication.showPreferencesForExtension(
            withIdentifier: VoidConstants.extensionBundleIdentifier
        ) { _ in }
    }

    func exportDiagnostics() {
        guard let diagnostics else { return }
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        encoder.dateEncodingStrategy = .iso8601
        guard let data = try? encoder.encode(diagnostics) else { return }
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "void-diagnostics.json"
        panel.allowedContentTypes = [.json]
        if panel.runModal() == .OK, let url = panel.url {
            try? data.write(to: url)
        }
    }
}
