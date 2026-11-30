import Foundation

/// Versioned, rollback-capable storage for compiled rule packs.
///
/// Layout inside the shared container:
///   RulePacks/<version>/manifest.json
///   RulePacks/<version>/content-blocker.json
///   RulePacks/<version>/dnr.json
///   RulePacks/active.json          {"version": "...", "previous": "..."}
///   RulePacks/history.jsonl        one line per install / activate / rollback
///
/// Every install is validated and written to a staging directory before it is
/// moved into place, so an interrupted update can never leave a half-written
/// pack that Safari would reject.
public final class RulePackStore: @unchecked Sendable {
    public struct InstallRequest: Sendable {
        public var manifest: RulePackManifest
        public var contentBlockerJSON: Data
        public var dnrJSON: Data

        public init(manifest: RulePackManifest, contentBlockerJSON: Data, dnrJSON: Data) {
            self.manifest = manifest
            self.contentBlockerJSON = contentBlockerJSON
            self.dnrJSON = dnrJSON
        }
    }

    public struct HistoryEntry: Codable, Equatable, Sendable, Identifiable {
        public var id: String { "\(timestamp.timeIntervalSince1970)-\(action)-\(version)" }
        public var timestamp: Date
        public var action: String
        public var version: String
        public var note: String?
    }

    private struct ActivePointer: Codable {
        var version: String
        var previous: String?
    }

    private let root: URL
    private let lock = NSLock()
    // Validation hashes every rule file, so repeated reads of an unchanged pack
    // must not repeat it. The stamp covers size and modification date of the
    // three files that make up a pack.
    private let cacheLock = NSLock()
    private var packCache: [String: (stamp: String, pack: InstalledRulePack)] = [:]

    public init(root: URL) {
        self.root = root.appendingPathComponent("RulePacks", isDirectory: true)
        try? VoidPaths.ensureDirectory(self.root)
    }

    public var packsDirectory: URL { root }

    public func activeVersion() -> String? {
        pointer()?.version
    }

    public func installedPacks() -> [InstalledRulePack] {
        let active = pointer()
        let directories = (try? FileManager.default.contentsOfDirectory(
            at: root,
            includingPropertiesForKeys: [.contentModificationDateKey, .isDirectoryKey],
            options: [.skipsHiddenFiles]
        )) ?? []

        var packs: [InstalledRulePack] = []
        for directory in directories where directory.lastPathComponent != "active.json" {
            guard var pack = loadPack(at: directory) else { continue }
            pack.isActive = pack.version == active?.version
            packs.append(pack)
        }
        return packs.sorted { $0.installedAt > $1.installedAt }
    }

    public func activePack() -> InstalledRulePack? {
        installedPacks().first { $0.isActive }
    }

    public func validate(_ request: InstallRequest) -> RulePackValidation {
        RuleValidator.validate(
            contentBlockerData: request.contentBlockerJSON,
            dnrData: request.dnrJSON,
            manifest: request.manifest
        )
    }

    /// Install a pack and make it active. Throws if validation fails; nothing is
    /// written in that case.
    @discardableResult
    public func install(_ request: InstallRequest, makeActive: Bool = true) throws -> InstalledRulePack {
        let validation = validate(request)
        guard validation.isValid else {
            let detail = validation.issues.filter { $0.severity == .error }.map(\.detail).joined(separator: "; ")
            throw VoidError.invalidRulePack(detail.isEmpty ? "validation failed" : detail)
        }

        let version = versionIdentifier(for: request.manifest)
        let destination = root.appendingPathComponent(version, isDirectory: true)
        let staging = root.appendingPathComponent(".staging-\(UUID().uuidString)", isDirectory: true)

        do {
            try VoidPaths.ensureDirectory(staging)
            let encoder = JSONEncoder()
            encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
            try encoder.encode(request.manifest).write(to: staging.appendingPathComponent("manifest.json"))
            try request.contentBlockerJSON.write(to: staging.appendingPathComponent("content-blocker.json"))
            try request.dnrJSON.write(to: staging.appendingPathComponent("dnr.json"))
            try validationIssuesJSON(validation).write(to: staging.appendingPathComponent("validation.json"))

            lock.lock()
            defer { lock.unlock() }
            try? FileManager.default.removeItem(at: destination)
            try FileManager.default.moveItem(at: staging, to: destination)
            if makeActive {
                let current = pointer()
                writePointer(ActivePointer(version: version, previous: current?.version))
                appendHistory(action: "install", version: version, note: "\(validation.contentBlockerRuleCount) rules")
            } else {
                appendHistory(action: "install-inactive", version: version, note: nil)
            }
        } catch {
            try? FileManager.default.removeItem(at: staging)
            throw VoidError.ioFailure("could not write rule pack: \(error.localizedDescription)")
        }

        guard let pack = loadPack(at: destination) else {
            throw VoidError.ioFailure("rule pack disappeared after install")
        }
        return pack
    }

    public func activate(version: String) throws {
        let directory = root.appendingPathComponent(version, isDirectory: true)
        guard FileManager.default.fileExists(atPath: directory.path) else {
            throw VoidError.ioFailure("no such rule pack \(version)")
        }
        lock.lock()
        defer { lock.unlock() }
        let current = pointer()
        writePointer(ActivePointer(version: version, previous: current?.version))
        appendHistory(action: "activate", version: version, note: nil)
    }

    /// Return to the pack that was active before the last change.
    @discardableResult
    public func rollback() throws -> InstalledRulePack? {
        lock.lock()
        guard let current = pointer() else {
            lock.unlock()
            throw VoidError.ioFailure("no active rule pack")
        }
        guard let previous = current.previous,
              FileManager.default.fileExists(atPath: root.appendingPathComponent(previous).path) else {
            lock.unlock()
            throw VoidError.ioFailure("no previous rule pack to roll back to")
        }
        writePointer(ActivePointer(version: previous, previous: nil))
        appendHistory(action: "rollback", version: previous, note: "from \(current.version)")
        lock.unlock()
        return loadPack(at: root.appendingPathComponent(previous, isDirectory: true))
    }

    public func remove(version: String) throws {
        guard version != activeVersion() else {
            throw VoidError.ioFailure("cannot remove the active rule pack")
        }
        try FileManager.default.removeItem(at: root.appendingPathComponent(version, isDirectory: true))
    }

    public func history(limit: Int = 50) -> [HistoryEntry] {
        guard let data = try? Data(contentsOf: root.appendingPathComponent("history.jsonl")),
              let text = String(data: data, encoding: .utf8) else {
            return []
        }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        let entries = text.split(separator: "\n").compactMap { line -> HistoryEntry? in
            guard let data = line.data(using: .utf8) else { return nil }
            return try? decoder.decode(HistoryEntry.self, from: data)
        }
        return entries.suffix(limit).reversed()
    }

    // MARK: - Loading

    public func loadPack(at directory: URL) -> InstalledRulePack? {
        let key = directory.path
        let stamp = Self.stamp(for: directory)
        cacheLock.lock()
        let cached = packCache[key]
        cacheLock.unlock()
        if let cached, cached.stamp == stamp {
            return cached.pack
        }

        let manifestURL = directory.appendingPathComponent("manifest.json")
        let cbURL = directory.appendingPathComponent("content-blocker.json")
        let dnrURL = directory.appendingPathComponent("dnr.json")

        guard let manifestData = try? Data(contentsOf: manifestURL),
              let manifest = try? JSONDecoder().decode(RulePackManifest.self, from: manifestData),
              let cbData = try? Data(contentsOf: cbURL),
              let dnrData = try? Data(contentsOf: dnrURL) else {
            return nil
        }

        let validation = RuleValidator.validate(contentBlockerData: cbData, dnrData: dnrData, manifest: manifest)
        let attributes = try? FileManager.default.attributesOfItem(atPath: directory.path)
        let installedAt = (attributes?[.creationDate] as? Date) ?? Date(timeIntervalSince1970: 0)

        let pack = InstalledRulePack(
            version: directory.lastPathComponent,
            manifest: manifest,
            directory: directory,
            installedAt: installedAt,
            isValid: validation.isValid,
            validationIssues: validation.issues
        )
        cacheLock.lock()
        packCache[key] = (stamp, pack)
        cacheLock.unlock()
        return pack
    }

    private static func stamp(for directory: URL) -> String {
        ["manifest.json", "content-blocker.json", "dnr.json"].map { name -> String in
            let path = directory.appendingPathComponent(name).path
            let attributes = try? FileManager.default.attributesOfItem(atPath: path)
            let size = (attributes?[.size] as? Int) ?? -1
            let modified = (attributes?[.modificationDate] as? Date)?.timeIntervalSince1970 ?? 0
            return "\(name):\(size):\(modified)"
        }.joined(separator: "|")
    }

    public func contentBlockerData(for pack: InstalledRulePack) -> Data? {
        try? Data(contentsOf: pack.directory.appendingPathComponent("content-blocker.json"))
    }

    public func dnrData(for pack: InstalledRulePack) -> Data? {
        try? Data(contentsOf: pack.directory.appendingPathComponent("dnr.json"))
    }

    /// The active pack as text the Safari extension can consume directly.
    ///
    /// Only the cosmetic rules are filtered here: `css-display-none` entries are
    /// the only content-blocker action a content script can act on.
    public struct ExtensionPayload: Sendable {
        public var version: String
        public var dnrRulesJSON: String
        public var cosmeticRulesJSON: String
    }

    public func activePackPayload(maxBytes: Int = 4 * 1024 * 1024) -> ExtensionPayload? {
        guard let pack = activePack(),
              let dnr = dnrData(for: pack),
              let blocker = contentBlockerData(for: pack),
              dnr.count + blocker.count <= maxBytes,
              let dnrText = String(data: dnr, encoding: .utf8) else { return nil }

        let cosmetic: String
        if let object = try? JSONSerialization.jsonObject(with: blocker) as? [[String: Any]] {
            let filtered = object.filter { rule in
                guard let action = rule["action"] as? [String: Any] else { return false }
                return (action["type"] as? String) == "css-display-none"
            }
            guard let data = try? JSONSerialization.data(withJSONObject: filtered),
                  let text = String(data: data, encoding: .utf8) else { return nil }
            cosmetic = text
        } else {
            cosmetic = "[]"
        }

        return ExtensionPayload(
            version: pack.version,
            dnrRulesJSON: dnrText,
            cosmeticRulesJSON: cosmetic
        )
    }

    // MARK: - Helpers

    private func pointer() -> ActivePointer? {
        guard let data = try? Data(contentsOf: root.appendingPathComponent("active.json")) else { return nil }
        return try? JSONDecoder().decode(ActivePointer.self, from: data)
    }

    private func writePointer(_ pointer: ActivePointer) {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? encoder.encode(pointer) else { return }
        try? data.write(to: root.appendingPathComponent("active.json"), options: .atomic)
    }

    private func appendHistory(action: String, version: String, note: String?) {
        let entry = HistoryEntry(timestamp: Date(), action: action, version: version, note: note)
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        guard let data = try? encoder.encode(entry),
              let line = String(data: data, encoding: .utf8) else { return }
        let url = root.appendingPathComponent("history.jsonl")
        if let handle = try? FileHandle(forWritingTo: url) {
            defer { try? handle.close() }
            _ = try? handle.seekToEnd()
            try? handle.write(contentsOf: Data((line + "\n").utf8))
        } else {
            try? Data((line + "\n").utf8).write(to: url)
        }
    }

    private func validationIssuesJSON(_ validation: RulePackValidation) -> Data {
        (try? JSONEncoder().encode(validation.issues)) ?? Data("[]".utf8)
    }

    func versionIdentifier(for manifest: RulePackManifest) -> String {
        let stamp = manifest.generatedAt
            .replacingOccurrences(of: ":", with: "")
            .replacingOccurrences(of: "-", with: "")
            .replacingOccurrences(of: ".", with: "")
            .prefix(14)
        let hash = manifest.hashes.contentBlocker.prefix(8)
        return "\(manifest.identifier)-\(stamp)-\(hash)"
    }
}
