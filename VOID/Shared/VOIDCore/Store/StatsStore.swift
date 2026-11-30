import Foundation

/// Append-only statistics store with an aggregated snapshot for fast reads.
///
/// Raw events live in a size-capped JSONL file so the history is auditable,
/// while the snapshot keeps the UI responsive without re-reading everything.
public final class StatsStore: @unchecked Sendable {
    private let directory: URL
    private let lock = NSLock()
    private var snapshot: StatsSnapshot
    private let maxSites = 500
    private let maxEventFileBytes = 4 * 1024 * 1024

    public init(directory: URL) {
        self.directory = directory
        try? VoidPaths.ensureDirectory(directory)
        self.snapshot = StatsStore.loadSnapshot(directory.appendingPathComponent("stats-snapshot.json")) ?? StatsSnapshot()
    }

    public var eventFileURL: URL { directory.appendingPathComponent("stats-events.jsonl") }
    private var snapshotURL: URL { directory.appendingPathComponent("stats-snapshot.json") }

    public func currentSnapshot() -> StatsSnapshot {
        lock.lock()
        defer { lock.unlock() }
        return snapshot
    }

    /// Record events, update the snapshot and append them to the event log.
    ///
    /// The lock covers the write as well: two concurrent batches writing
    /// snapshots out of order would silently lose the older one's totals.
    public func record(_ events: [BlockEvent]) {
        guard !events.isEmpty else { return }
        lock.lock()
        defer { lock.unlock() }
        for event in events {
            apply(event, to: &snapshot)
        }
        // One sort per batch instead of one per event: a batch can carry 200
        // events and the site list holds up to 500 entries.
        snapshot.sites.sort { $0.total > $1.total }
        persist(events: events, snapshot: snapshot)
    }

    public func clear() {
        lock.lock()
        snapshot = StatsSnapshot()
        lock.unlock()
        try? FileManager.default.removeItem(at: eventFileURL)
        try? FileManager.default.removeItem(at: snapshotURL)
    }

    /// Drop day buckets older than the retention window and trim the site list.
    public func prune(olderThanDays days: Int) {
        lock.lock()
        let calendar = Calendar(identifier: .gregorian)
        guard let cutoff = calendar.date(byAdding: .day, value: -max(1, days), to: Date()) else {
            lock.unlock()
            return
        }
        let cutoffKey = VoidDate.dayFormatter.string(from: cutoff)
        snapshot.days.removeAll { $0.day < cutoffKey }
        snapshot.sites.removeAll { $0.lastSeen < cutoff }
        snapshot.sites = Array(snapshot.sites.sorted { $0.total > $1.total }.prefix(maxSites))
        let updated = snapshot
        lock.unlock()
        writeSnapshot(updated)
    }

    private func apply(_ event: BlockEvent, to snapshot: inout StatsSnapshot) {
        let key = VoidDate.dayFormatter.string(from: event.timestamp)

        if let index = snapshot.days.firstIndex(where: { $0.day == key }) {
            snapshot.days[index].add(event)
        } else {
            var bucket = DayBucket(day: key)
            bucket.add(event)
            snapshot.days.append(bucket)
            snapshot.days.sort { $0.day < $1.day }
        }

        if let index = snapshot.sites.firstIndex(where: { $0.domain == event.domain }) {
            snapshot.sites[index].total += event.count
            snapshot.sites[index].lastSeen = max(snapshot.sites[index].lastSeen, event.timestamp)
        } else {
            snapshot.sites.append(SiteStat(domain: event.domain, total: event.count, lastSeen: event.timestamp))
            if snapshot.sites.count > maxSites {
                snapshot.sites.sort { $0.total > $1.total }
                snapshot.sites = Array(snapshot.sites.prefix(maxSites))
            }
        }

        switch event.kind {
        case .network: snapshot.network += event.count
        case .cosmetic: snapshot.cosmetic += event.count
        case .heuristic: snapshot.heuristic += event.count
        case .tracker: snapshot.tracker += event.count
        }

        snapshot.firstEventAt = min(snapshot.firstEventAt ?? event.timestamp, event.timestamp)
        snapshot.lastEventAt = max(snapshot.lastEventAt ?? event.timestamp, event.timestamp)
    }

    private func persist(events: [BlockEvent], snapshot: StatsSnapshot) {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601

        let lines = events.compactMap { event -> String? in
            guard let data = try? encoder.encode(event) else { return nil }
            return String(data: data, encoding: .utf8)
        }.joined(separator: "\n") + "\n"

        rotateIfNeeded()
        if let handle = try? FileHandle(forWritingTo: eventFileURL) {
            defer { try? handle.close() }
            _ = try? handle.seekToEnd()
            try? handle.write(contentsOf: Data(lines.utf8))
        } else {
            try? Data(lines.utf8).write(to: eventFileURL)
        }

        writeSnapshot(snapshot)
    }

    private func rotateIfNeeded() {
        let attributes = try? FileManager.default.attributesOfItem(atPath: eventFileURL.path)
        guard let size = attributes?[.size] as? Int, size > maxEventFileBytes else { return }
        let rotated = directory.appendingPathComponent("stats-events.1.jsonl")
        try? FileManager.default.removeItem(at: rotated)
        try? FileManager.default.moveItem(at: eventFileURL, to: rotated)
    }

    private func writeSnapshot(_ snapshot: StatsSnapshot) {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        encoder.outputFormatting = [.sortedKeys]
        guard let data = try? encoder.encode(snapshot) else { return }
        try? data.write(to: snapshotURL, options: .atomic)
    }

    private static func loadSnapshot(_ url: URL) -> StatsSnapshot? {
        guard let data = try? Data(contentsOf: url) else { return nil }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try? decoder.decode(StatsSnapshot.self, from: data)
    }
}
