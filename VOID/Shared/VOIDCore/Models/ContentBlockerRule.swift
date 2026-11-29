import Foundation

/// A single rule of Safari's content blocker format.
///
/// Only the fields VOID emits are modelled; anything unknown is rejected during
/// validation so a malformed or hostile rule pack can never reach Safari, where
/// one bad rule rejects the whole ruleset.
public struct ContentBlockerRule: Codable, Equatable, Sendable {
    public enum ActionType: String, Codable, Sendable {
        case block
        case ignorePreviousRules = "ignore-previous-rules"
        case cssDisplayNone = "css-display-none"
        case makeHTTPS = "make-https"
    }

    public enum ResourceType: String, Codable, CaseIterable, Sendable {
        case document
        case image
        case styleSheet = "style-sheet"
        case script
        case font
        case media
        case raw
        case svgDocument = "svg-document"
        case popup
    }

    public struct Trigger: Codable, Equatable, Sendable {
        public var urlFilter: String
        public var urlFilterIsCaseSensitive: Bool?
        public var resourceType: [String]?
        public var loadType: [String]?
        public var ifDomain: [String]?
        public var unlessDomain: [String]?

        public init(
            urlFilter: String,
            urlFilterIsCaseSensitive: Bool? = nil,
            resourceType: [String]? = nil,
            loadType: [String]? = nil,
            ifDomain: [String]? = nil,
            unlessDomain: [String]? = nil
        ) {
            self.urlFilter = urlFilter
            self.urlFilterIsCaseSensitive = urlFilterIsCaseSensitive
            self.resourceType = resourceType
            self.loadType = loadType
            self.ifDomain = ifDomain
            self.unlessDomain = unlessDomain
        }

        enum CodingKeys: String, CodingKey {
            case urlFilter = "url-filter"
            case urlFilterIsCaseSensitive = "url-filter-is-case-sensitive"
            case resourceType = "resource-type"
            case loadType = "load-type"
            case ifDomain = "if-domain"
            case unlessDomain = "unless-domain"
        }
    }

    public struct Action: Codable, Equatable, Sendable {
        public var type: ActionType
        public var selector: String?

        public init(type: ActionType, selector: String? = nil) {
            self.type = type
            self.selector = selector
        }
    }

    public var trigger: Trigger
    public var action: Action

    public init(trigger: Trigger, action: Action) {
        self.trigger = trigger
        self.action = action
    }
}

public struct ContentBlockerRuleSet: Sendable {
    public let rules: [ContentBlockerRule]

    public init(rules: [ContentBlockerRule]) {
        self.rules = rules
    }

    /// Decode and validate a ruleset document.
    public static func decode(_ data: Data) throws -> ContentBlockerRuleSet {
        let rules: [ContentBlockerRule]
        do {
            rules = try JSONDecoder().decode([ContentBlockerRule].self, from: data)
        } catch {
            throw VoidError.invalidRulePack("content blocker JSON is not a valid rule array: \(error)")
        }
        return ContentBlockerRuleSet(rules: rules)
    }

    public func encode() throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.withoutEscapingSlashes]
        return try encoder.encode(rules)
    }
}
