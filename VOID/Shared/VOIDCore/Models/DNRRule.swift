import Foundation

public enum VoidError: Error, Equatable, LocalizedError {
    case invalidRulePack(String)
    case integrityFailure(expected: String, actual: String)
    case unsupportedSchema(Int)
    case ioFailure(String)

    public var errorDescription: String? {
        switch self {
        case .invalidRulePack(let reason): return "Invalid rule pack: \(reason)"
        case .integrityFailure(let expected, let actual):
            return "Checksum mismatch (expected \(expected.prefix(12))…, got \(actual.prefix(12))…)"
        case .unsupportedSchema(let version): return "Unsupported rule pack schema version \(version)"
        case .ioFailure(let reason): return "Storage failure: \(reason)"
        }
    }
}

/// Declarative Net Request rule, restricted to what Safari implements.
public struct DNRRule: Codable, Equatable, Sendable {
    public struct Action: Codable, Equatable, Sendable {
        public var type: String
        public init(type: String) { self.type = type }
    }

    public struct Condition: Codable, Equatable, Sendable {
        public var urlFilter: String?
        public var regexFilter: String?
        public var isUrlFilterCaseSensitive: Bool?
        public var resourceTypes: [String]?
        public var excludedResourceTypes: [String]?
        public var domains: [String]?
        public var excludedDomains: [String]?
        public var domainType: String?

        public init(
            urlFilter: String? = nil,
            regexFilter: String? = nil,
            isUrlFilterCaseSensitive: Bool? = nil,
            resourceTypes: [String]? = nil,
            excludedResourceTypes: [String]? = nil,
            domains: [String]? = nil,
            excludedDomains: [String]? = nil,
            domainType: String? = nil
        ) {
            self.urlFilter = urlFilter
            self.regexFilter = regexFilter
            self.isUrlFilterCaseSensitive = isUrlFilterCaseSensitive
            self.resourceTypes = resourceTypes
            self.excludedResourceTypes = excludedResourceTypes
            self.domains = domains
            self.excludedDomains = excludedDomains
            self.domainType = domainType
        }
    }

    public var id: Int
    public var priority: Int
    public var action: Action
    public var condition: Condition

    public init(id: Int, priority: Int, action: Action, condition: Condition) {
        self.id = id
        self.priority = priority
        self.action = action
        self.condition = condition
    }

    public static let allowedResourceTypes: Set<String> = [
        "main_frame", "sub_frame", "stylesheet", "script", "image", "font",
        "object", "xmlhttprequest", "ping", "csp_report", "media", "websocket", "other",
    ]

    public static let allowedActions: Set<String> = ["block", "allow", "upgradeScheme", "modifyHeaders", "redirect"]
}
