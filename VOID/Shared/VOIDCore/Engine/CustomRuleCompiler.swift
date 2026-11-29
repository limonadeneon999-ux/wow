import Foundation

/// Compiles the small, documented VOID rule subset that users can type in the
/// app. Full EasyList syntax is handled offline by `tools/filterc`; this parser
/// only accepts constructs that map one-to-one onto a Safari API, so a typo can
/// never silently over-block.
///
/// Supported lines:
///   ||ads.example.com^          block a host and its subdomains
///   @@||cdn.example.com^        exempt a host
///   /ads/banner.js              block a URL substring
///   |https://cdn.example.com/x  block a URL prefix
///   example.com##.ad-slot       hide an element on a site
///   ##.ad-slot                  hide an element everywhere
///   @@example.com##.ad-slot     never hide an element on a site
///   ! comment                   ignored
public enum CustomRuleCompiler {
    public struct Result: Equatable, Sendable {
        public var dnrRules: [DNRRule] = []
        public var cosmeticSelectors: [String] = []
        public var cosmeticExceptions: [String] = []
        public var issues: [ValidationIssue] = []

        public var isEmpty: Bool {
            dnrRules.isEmpty && cosmeticSelectors.isEmpty && cosmeticExceptions.isEmpty
        }
    }

    public static let maximumRules = 2_000
    public static let firstRuleID = 900_000

    public static func compile(_ text: String) -> Result {
        var result = Result()
        var nextID = firstRuleID

        for (index, rawLine) in text.split(separator: "\n", omittingEmptySubsequences: false).enumerated() {
            let line = rawLine.trimmingCharacters(in: .whitespaces)
            guard !line.isEmpty, !line.hasPrefix("!") else { continue }

            if result.dnrRules.count + result.cosmeticSelectors.count >= maximumRules {
                result.issues.append(ValidationIssue(
                    severity: .error,
                    code: "custom-rules-limit",
                    detail: "stopped after \(maximumRules) rules"
                ))
                break
            }

            if let cosmetic = parseCosmetic(line) {
                switch cosmetic {
                case .hide(let selector):
                    if isValidSelector(selector) {
                        result.cosmeticSelectors.append(selector)
                    } else {
                        result.issues.append(invalid(index, "invalid selector: \(selector)"))
                    }
                case .unhide(let selector):
                    result.cosmeticExceptions.append(selector)
                }
                continue
            }

            if let network = parseNetwork(line) {
                guard let filter = extractHost(network.pattern) else {
                    result.issues.append(invalid(index, "rule needs a host or path"))
                    continue
                }
                let rule = DNRRule(
                    id: nextID,
                    priority: network.exception ? 500 : 400,
                    action: DNRRule.Action(type: network.exception ? "allow" : "block"),
                    condition: DNRRule.Condition(
                        urlFilter: filter,
                        resourceTypes: nil,
                        domainType: nil
                    )
                )
                result.dnrRules.append(rule)
                nextID += 1
                continue
            }

            result.issues.append(invalid(index, "unrecognised rule syntax"))
        }

        return result
    }

    private enum Cosmetic {
        case hide(String)
        case unhide(String)
    }

    private static func parseCosmetic(_ line: String) -> Cosmetic? {
        // "@@example.com##.ad" is the ABP spelling of "never hide this element
        // on this site", which VOID treats as a cosmetic exception.
        if line.hasPrefix("@@"), let range = line.range(of: "##") {
            let selector = String(line[range.upperBound...]).trimmingCharacters(in: .whitespaces)
            return selector.isEmpty ? nil : .unhide(selector)
        }
        if let range = line.range(of: "#@#") {
            let selector = String(line[range.upperBound...]).trimmingCharacters(in: .whitespaces)
            return selector.isEmpty ? nil : .unhide(selector)
        }
        if let range = line.range(of: "##") {
            let selector = String(line[range.upperBound...]).trimmingCharacters(in: .whitespaces)
            return selector.isEmpty ? nil : .hide(selector)
        }
        return nil
    }

    private struct NetworkRule {
        var pattern: String
        var exception: Bool
    }

    private static func parseNetwork(_ line: String) -> NetworkRule? {
        var body = line
        var exception = false
        if body.hasPrefix("@@") {
            exception = true
            body = String(body.dropFirst(2))
        }
        if body.isEmpty { return nil }
        if body.contains("$") { return nil }
        if body.hasPrefix("/") && body.hasSuffix("/") && body.count > 2 { return nil }
        return NetworkRule(pattern: body, exception: exception)
    }

    private static func extractHost(_ pattern: String) -> String? {
        if pattern.hasPrefix("||") {
            let host = pattern.dropFirst(2).trimmingCharacters(in: CharacterSet(charactersIn: "^"))
            guard isHost(host) else { return nil }
            return "||\(host)^"
        }
        if pattern.hasPrefix("|") {
            let url = String(pattern.dropFirst())
            guard url.contains("://") else { return nil }
            return "|\(url)"
        }
        if pattern.hasPrefix("/") {
            guard pattern.count > 2 else { return nil }
            return pattern
        }
        if isHost(pattern) {
            return "||\(pattern)^"
        }
        guard pattern.count >= 3, pattern.contains(".") else { return nil }
        return pattern
    }

    private static func isHost(_ value: String) -> Bool {
        guard !value.isEmpty, value.count <= 253, value.contains(".") else { return false }
        let allowed = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyz0123456789-.")
        return value.unicodeScalars.allSatisfy { allowed.contains($0) }
    }

    static func isValidSelector(_ selector: String) -> Bool {
        guard !selector.isEmpty, selector.count <= 512 else { return false }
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
