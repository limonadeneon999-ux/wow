import Foundation

/// A cosmetic rule the user typed, with the sites it applies to.
public struct CosmeticRule: Equatable, Sendable {
    public var selector: String
    public var domains: [String]
    public var excludedDomains: [String]
    public var exception: Bool

    public init(selector: String, domains: [String] = [], excludedDomains: [String] = [], exception: Bool = false) {
        self.selector = selector
        self.domains = domains
        self.excludedDomains = excludedDomains
        self.exception = exception
    }

    /// True when the rule applies on `hostname`.
    public func applies(to hostname: String) -> Bool {
        let host = hostname.lowercased()
        func matches(_ domain: String) -> Bool { host == domain || host.hasSuffix(".\(domain)") }
        if excludedDomains.contains(where: matches) { return false }
        if domains.isEmpty { return true }
        return domains.contains(where: matches)
    }
}

/// Compiles the small, documented VOID rule subset that users can type in the
/// app. Full EasyList syntax is handled offline by `tools/filterc`; this parser
/// only accepts constructs that map one-to-one onto a Safari API, so a typo can
/// never silently over-block.
///
/// The JavaScript twin is `SafariExtension/Sources/core/custom-rules.js`; both
/// are tested against the same cases because a rule the app accepts and the
/// extension ignores is worse than no rule at all.
///
/// Supported lines:
///   ||ads.example.com^          block a host and its subdomains
///   @@||cdn.example.com^        exempt a host
///   |https://cdn.example.com/x  block a URL prefix
///   /ads/banner.js              block a URL substring
///   example.com##.ad-slot       hide an element on a site
///   ##.ad-slot                  hide an element everywhere
///   a.example,~b.example##.x    hide on a.example except b.example
///   @@example.com##.ad-slot     never hide an element on a site
///   ! comment                   ignored
public enum CustomRuleCompiler {
    public struct Result: Equatable, Sendable {
        public var dnrRules: [DNRRule] = []
        public var cosmeticRules: [CosmeticRule] = []
        public var issues: [ValidationIssue] = []

        public var cosmeticSelectors: [String] { cosmeticRules.filter { !$0.exception }.map(\.selector) }
        public var cosmeticExceptions: [String] { cosmeticRules.filter(\.exception).map(\.selector) }
        public var isEmpty: Bool { dnrRules.isEmpty && cosmeticRules.isEmpty }
    }

    public static let maximumRules = 2_000
    public static let firstRuleID = 900_000
    private static let maxSelectorLength = 512

    public static func compile(_ text: String) -> Result {
        var result = Result()
        var nextID = firstRuleID

        for (index, rawLine) in text.split(separator: "\n", omittingEmptySubsequences: false).enumerated() {
            let line = rawLine.trimmingCharacters(in: .whitespaces)
            guard !line.isEmpty, !line.hasPrefix("!") else { continue }

            if result.dnrRules.count + result.cosmeticRules.count >= maximumRules {
                result.issues.append(ValidationIssue(
                    severity: .error,
                    code: "custom-rules-limit",
                    detail: "stopped after \(maximumRules) rules"
                ))
                break
            }

            if line.contains("##") || line.contains("#@#") {
                let (rule, message) = parseCosmetic(line)
                if let rule {
                    result.cosmeticRules.append(rule)
                } else {
                    result.issues.append(invalid(index, message ?? "invalid cosmetic rule"))
                }
                continue
            }

            if line.contains("$") {
                result.issues.append(invalid(index, "rule options ($) are not supported"))
                continue
            }

            let (network, message) = parseNetwork(line)
            guard let network else {
                result.issues.append(invalid(index, message ?? "unrecognised rule syntax"))
                continue
            }

            result.dnrRules.append(DNRRule(
                id: nextID,
                priority: network.exception ? 500 : 400,
                action: DNRRule.Action(type: network.exception ? "allow" : "block"),
                condition: DNRRule.Condition(urlFilter: network.filter, resourceTypes: nil, domainType: nil)
            ))
            nextID += 1
        }

        return result
    }

    // MARK: - Cosmetic

    private static func parseCosmetic(_ line: String) -> (CosmeticRule?, String?) {
        let marker = line.contains("#@#") ? "#@#" : "##"
        guard let range = line.range(of: marker) else { return (nil, "not a cosmetic rule") }

        let domainPart = String(line[..<range.lowerBound]).trimmingCharacters(in: .whitespaces)
        let selector = String(line[range.upperBound...]).trimmingCharacters(in: .whitespaces)
        let exception = marker == "#@#" || domainPart.hasPrefix("@@")

        guard !selector.isEmpty else { return (nil, "missing selector") }
        guard selector.count <= maxSelectorLength else { return (nil, "selector too long") }
        guard isValidSelector(selector) else { return (nil, "unbalanced selector") }

        var domains: [String] = []
        var excluded: [String] = []
        let cleaned = domainPart.hasPrefix("@@") ? String(domainPart.dropFirst(2)) : domainPart
        for entry in cleaned.split(separator: ",") {
            let domain = entry.trimmingCharacters(in: .whitespaces).lowercased()
            guard !domain.isEmpty else { continue }
            if domain.hasPrefix("~") {
                let value = String(domain.dropFirst())
                if !value.isEmpty { excluded.append(value) }
            } else {
                domains.append(domain)
            }
        }

        return (CosmeticRule(selector: selector, domains: domains, excludedDomains: excluded, exception: exception), nil)
    }

    // MARK: - Network

    private struct NetworkRule {
        var filter: String
        var exception: Bool
    }

    private static func parseNetwork(_ line: String) -> (NetworkRule?, String?) {
        var body = line
        var exception = false
        if body.hasPrefix("@@") {
            exception = true
            body = String(body.dropFirst(2))
        }
        guard !body.isEmpty else { return (nil, "empty rule") }

        if body.hasPrefix("/") && body.hasSuffix("/") && body.count > 2 {
            return (nil, "regular expressions are not supported")
        }

        if body.hasPrefix("||") {
            let host = String(body.dropFirst(2)).replacingOccurrences(of: "^", with: "").lowercased()
            guard isHost(host) else { return (nil, "not a valid host") }
            return (NetworkRule(filter: "||\(host)^", exception: exception), nil)
        }
        if body.hasPrefix("|") {
            let url = String(body.dropFirst())
            guard url.contains("://") else { return (nil, "a | rule needs a full URL") }
            return (NetworkRule(filter: "|\(url)", exception: exception), nil)
        }
        if body.hasPrefix("/") {
            guard body.count > 2 else { return (nil, "empty path rule") }
            return (NetworkRule(filter: body, exception: exception), nil)
        }
        if isHost(body.lowercased()) {
            return (NetworkRule(filter: "||\(body.lowercased())^", exception: exception), nil)
        }
        if body.count >= 3, body.contains(".") {
            return (NetworkRule(filter: body, exception: exception), nil)
        }
        return (nil, "unrecognised rule syntax")
    }

    private static func isHost(_ value: String) -> Bool {
        guard !value.isEmpty, value.count <= 253, value.contains(".") else { return false }
        let allowed = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyz0123456789-.")
        return value.unicodeScalars.allSatisfy { allowed.contains($0) }
    }

    static func isValidSelector(_ selector: String) -> Bool {
        guard !selector.isEmpty, selector.count <= maxSelectorLength else { return false }
        guard !selector.contains("\n") else { return false }
        var depth = 0
        var quote: Character?
        for character in selector {
            if let active = quote {
                if character == active { quote = nil }
                continue
            }
            if character == "\"" || character == "'" {
                quote = character
            } else if character == "[" || character == "(" {
                depth += 1
            } else if character == "]" || character == ")" {
                depth -= 1
                if depth < 0 { return false }
            }
        }
        return depth == 0 && quote == nil
    }

    private static func invalid(_ index: Int, _ detail: String) -> ValidationIssue {
        ValidationIssue(severity: .warning, code: "custom-rule-invalid", detail: "line \(index + 1): \(detail)")
    }
}
