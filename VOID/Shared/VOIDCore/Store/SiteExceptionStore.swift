import Foundation

/// Per-site exceptions. Pausing a site is expressed in two ways:
///   * an allow rule in the extension's session rules (stops network blocking),
///   * a message to the content script (stops cosmetic and heuristic hiding).
public struct SiteException: Codable, Equatable, Sendable, Identifiable {
    public enum Mode: String, Codable, Sendable {
        /// No filtering at all on this site.
        case paused
        /// Filtering stays on, but the user reported a false positive.
        case reportedIssue
    }

    public var id: String { domain }
    public var domain: String
    public var mode: Mode
    public var createdAt: Date
    public var note: String?

    public init(domain: String, mode: Mode, createdAt: Date = Date(), note: String? = nil) {
        self.domain = domain.lowercased()
        self.mode = mode
        self.createdAt = createdAt
        self.note = note
    }
}

public final class SiteExceptionStore: @unchecked Sendable {
    private let fileURL: URL
    private let lock = NSLock()
    private var entries: [String: SiteException]

    public init(directory: URL) {
        try? VoidPaths.ensureDirectory(directory)
        self.fileURL = directory.appendingPathComponent("site-exceptions.json")
        self.entries = SiteExceptionStore.load(fileURL)
    }

    public func all() -> [SiteException] {
        lock.lock()
        defer { lock.unlock() }
        return entries.values.sorted { $0.domain < $1.domain }
    }

    public func isPaused(domain: String) -> Bool {
        let normalized = domain.lowercased()
        lock.lock()
        defer { lock.unlock() }
        return entries.values.contains { exception in
            guard exception.mode == .paused else { return false }
            return normalized == exception.domain || normalized.hasSuffix("." + exception.domain)
        }
    }

    public func setPaused(_ paused: Bool, domain: String) {
        let normalized = domain.lowercased()
        lock.lock()
        if paused {
            entries[normalized] = SiteException(domain: normalized, mode: .paused)
        } else {
            entries.removeValue(forKey: normalized)
        }
        let snapshot = Array(entries.values)
        lock.unlock()
        persist(snapshot)
    }

    public func reportIssue(domain: String, note: String?) {
        let normalized = domain.lowercased()
        lock.lock()
        entries[normalized] = SiteException(domain: normalized, mode: .reportedIssue, note: note)
        let snapshot = Array(entries.values)
        lock.unlock()
        persist(snapshot)
    }

    public func remove(domain: String) {
        lock.lock()
        entries.removeValue(forKey: domain.lowercased())
        let snapshot = Array(entries.values)
        lock.unlock()
        persist(snapshot)
    }

    /// Allow rules that suspend every VOID rule for the paused sites.
    public func dnrAllowRules(startingAt firstID: Int = 800_000) -> [DNRRule] {
        let paused = all().filter { $0.mode == .paused }
        return paused.enumerated().map { index, exception in
            DNRRule(
                id: firstID + index,
                priority: 1_000,
                action: DNRRule.Action(type: "allow"),
                condition: DNRRule.Condition(
                    urlFilter: "*",
                    resourceTypes: nil,
                    domains: [exception.domain],
                    excludedDomains: nil,
                    domainType: nil
                )
            )
        }
    }

    private func persist(_ snapshot: [SiteException]) {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        encoder.dateEncodingStrategy = .iso8601
        guard let data = try? encoder.encode(snapshot) else { return }
        try? data.write(to: fileURL, options: .atomic)
    }

    private static func load(_ url: URL) -> [String: SiteException] {
        guard let data = try? Data(contentsOf: url) else { return [:] }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        guard let list = try? decoder.decode([SiteException].self, from: data) else { return [:] }
        return Dictionary(uniqueKeysWithValues: list.map { ($0.domain, $0) })
    }
}
