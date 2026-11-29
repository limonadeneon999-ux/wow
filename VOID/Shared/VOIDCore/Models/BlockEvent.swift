import Foundation

/// A single measurement reported by the extension. VOID only ever records the
/// page host, the blocked resource host and a count: never URLs, never content.
public struct BlockEvent: Codable, Equatable, Sendable {
    public enum Kind: String, Codable, CaseIterable, Sendable {
        case network
        case cosmetic
        case heuristic
        case tracker
    }

    public var timestamp: Date
    public var domain: String
    public var resourceHost: String?
    public var kind: Kind
    public var count: Int

    public init(timestamp: Date = Date(), domain: String, resourceHost: String? = nil, kind: Kind, count: Int = 1) {
        self.timestamp = timestamp
        self.domain = domain.lowercased()
        self.resourceHost = resourceHost?.lowercased()
        self.kind = kind
        self.count = max(1, count)
    }
}

public struct DayBucket: Codable, Equatable, Sendable, Identifiable {
    public var id: String { day }
    public var day: String
    public var network: Int = 0
    public var cosmetic: Int = 0
    public var heuristic: Int = 0
    public var tracker: Int = 0

    public var total: Int { network + cosmetic + heuristic + tracker }

    public init(day: String) {
        self.day = day
    }

    mutating func add(_ event: BlockEvent) {
        switch event.kind {
        case .network: network += event.count
        case .cosmetic: cosmetic += event.count
        case .heuristic: heuristic += event.count
        case .tracker: tracker += event.count
        }
    }
}

public struct SiteStat: Codable, Equatable, Sendable, Identifiable {
    public var id: String { domain }
    public var domain: String
    public var total: Int
    public var lastSeen: Date

    public init(domain: String, total: Int, lastSeen: Date) {
        self.domain = domain
        self.total = total
        self.lastSeen = lastSeen
    }
}

/// Aggregated statistics shown in the app and in the extension popup.
public struct StatsSnapshot: Codable, Equatable, Sendable {
    public var schemaVersion: Int = VoidConstants.statsSchemaVersion
    public var network: Int = 0
    public var cosmetic: Int = 0
    public var heuristic: Int = 0
    public var tracker: Int = 0
    public var days: [DayBucket] = []
    public var sites: [SiteStat] = []
    public var firstEventAt: Date?
    public var lastEventAt: Date?

    public var total: Int { network + cosmetic + heuristic + tracker }

    public init() {}

    public func count(for kind: BlockEvent.Kind) -> Int {
        switch kind {
        case .network: return network
        case .cosmetic: return cosmetic
        case .heuristic: return heuristic
        case .tracker: return tracker
        }
    }

    /// Estimated bytes that never had to be downloaded. This is explicitly an
    /// estimate based on a configurable average response size, and the UI says
    /// so; VOID does not claim to measure transfer sizes.
    public func estimatedBytesSaved(averageResponseBytes: Int) -> Int {
        (network + tracker) * max(1_000, averageResponseBytes)
    }

    public var today: DayBucket {
        let formatter = VoidDate.dayFormatter
        let key = formatter.string(from: Date())
        return days.first { $0.day == key } ?? DayBucket(day: key)
    }

    public func lastSevenDays() -> [DayBucket] {
        let formatter = VoidDate.dayFormatter
        let calendar = Calendar(identifier: .gregorian)
        let today = calendar.startOfDay(for: Date())
        return (0..<7).reversed().compactMap { offset -> DayBucket? in
            guard let date = calendar.date(byAdding: .day, value: -offset, to: today) else { return nil }
            let key = formatter.string(from: date)
            return days.first { $0.day == key } ?? DayBucket(day: key)
        }
    }
}

public enum VoidDate {
    public static let dayFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = TimeZone.current
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }()

    public static let iso8601 = ISO8601DateFormatter()

    public static let iso8601WithFractionalSeconds: ISO8601DateFormatter = {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return formatter
    }()
}
