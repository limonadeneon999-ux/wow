import Foundation

/// User-facing settings. Every field has a defensive default so a corrupted or
/// partially written settings file never disables protection.
public struct VoidSettings: Codable, Equatable, Sendable {
    public enum Aggressiveness: String, Codable, CaseIterable, Sendable {
        case balanced
        case strict
        case conservative

        public var title: String {
            switch self {
            case .balanced: return "Balanced"
            case .strict: return "Strict"
            case .conservative: return "Conservative"
            }
        }

        public var detail: String {
            switch self {
            case .balanced: return "Blocks advertising and tracking while keeping site features intact."
            case .strict: return "Adds extra cosmetic and third-party rules. Some sites may complain."
            case .conservative: return "Network rules only. Best compatibility, fewer elements hidden."
            }
        }

        /// Score an element must reach before VOID hides it.
        public var heuristicThreshold: Double {
            switch self {
            case .balanced: return 0.62
            case .strict: return 0.48
            case .conservative: return 0.9
            }
        }
    }

    public var protectionEnabled: Bool = true
    public var aggressiveness: Aggressiveness = .balanced
    public var networkFilteringEnabled: Bool = true
    public var cosmeticFilteringEnabled: Bool = true
    public var heuristicDetectionEnabled: Bool = true
    public var cleanupContainersEnabled: Bool = true
    public var hideNotificationBadge: Bool = false
    public var updateListsAutomatically: Bool = true
    public var telemetryEnabled: Bool = false
    public var statisticsEnabled: Bool = true
    public var logRetentionDays: Int = 14
    public var pausedDomains: [String] = []
    public var customRules: String = ""
    public var estimatedAverageResponseBytes: Int = 45_000

    public init() {}

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let defaults = VoidSettings()
        protectionEnabled = try container.decodeIfPresent(Bool.self, forKey: .protectionEnabled) ?? defaults.protectionEnabled
        aggressiveness = try container.decodeIfPresent(Aggressiveness.self, forKey: .aggressiveness) ?? defaults.aggressiveness
        networkFilteringEnabled = try container.decodeIfPresent(Bool.self, forKey: .networkFilteringEnabled) ?? defaults.networkFilteringEnabled
        cosmeticFilteringEnabled = try container.decodeIfPresent(Bool.self, forKey: .cosmeticFilteringEnabled) ?? defaults.cosmeticFilteringEnabled
        heuristicDetectionEnabled = try container.decodeIfPresent(Bool.self, forKey: .heuristicDetectionEnabled) ?? defaults.heuristicDetectionEnabled
        cleanupContainersEnabled = try container.decodeIfPresent(Bool.self, forKey: .cleanupContainersEnabled) ?? defaults.cleanupContainersEnabled
        hideNotificationBadge = try container.decodeIfPresent(Bool.self, forKey: .hideNotificationBadge) ?? defaults.hideNotificationBadge
        updateListsAutomatically = try container.decodeIfPresent(Bool.self, forKey: .updateListsAutomatically) ?? defaults.updateListsAutomatically
        telemetryEnabled = try container.decodeIfPresent(Bool.self, forKey: .telemetryEnabled) ?? defaults.telemetryEnabled
        statisticsEnabled = try container.decodeIfPresent(Bool.self, forKey: .statisticsEnabled) ?? defaults.statisticsEnabled
        logRetentionDays = min(max(try container.decodeIfPresent(Int.self, forKey: .logRetentionDays) ?? defaults.logRetentionDays, 1), 365)
        pausedDomains = try container.decodeIfPresent([String].self, forKey: .pausedDomains) ?? defaults.pausedDomains
        customRules = try container.decodeIfPresent(String.self, forKey: .customRules) ?? defaults.customRules
        estimatedAverageResponseBytes = min(
            max(try container.decodeIfPresent(Int.self, forKey: .estimatedAverageResponseBytes) ?? defaults.estimatedAverageResponseBytes, 1_000),
            5_000_000
        )
    }

    public func isPaused(domain: String) -> Bool {
        let normalized = domain.lowercased()
        return pausedDomains.contains { entry in
            let paused = entry.lowercased()
            return normalized == paused || normalized.hasSuffix("." + paused)
        }
    }

    public mutating func setPaused(_ paused: Bool, for domain: String) {
        let normalized = domain.lowercased()
        if paused {
            guard !pausedDomains.contains(normalized) else { return }
            pausedDomains.append(normalized)
            pausedDomains.sort()
        } else {
            pausedDomains.removeAll { $0 == normalized }
        }
    }
}
