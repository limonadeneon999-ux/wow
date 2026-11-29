import Foundation

/// Validates compiled rule packs before they are installed.
///
/// This is the gate between "a file downloaded from the network" and "rules
/// Safari will enforce". It checks structure, hashes, budgets, duplicates and
/// contradictions, and never throws away a working pack on a warning alone.
public enum RuleValidator {
    public static let maxReportedIssues = 25

    public static func validate(
        contentBlockerData: Data,
        dnrData: Data,
        manifest: RulePackManifest,
        expectedContentBlockerHash: String? = nil,
        expectedDNRHash: String? = nil
    ) -> RulePackValidation {
        var issues: [ValidationIssue] = []

        func report(_ severity: ValidationIssue.Severity, _ code: String, _ detail: String) {
            guard issues.count < maxReportedIssues else { return }
            issues.append(ValidationIssue(severity: severity, code: code, detail: detail))
        }

        if manifest.schemaVersion > VoidConstants.rulePackSchemaVersion {
            report(.error, "schema-unsupported", "schemaVersion \(manifest.schemaVersion)")
        }

        let actualCBHash = SHA256.hexDigest(contentBlockerData)
        let actualDNRHash = SHA256.hexDigest(dnrData)
        let expectedCB = expectedContentBlockerHash ?? manifest.hashes.contentBlocker
        let expectedDNR = expectedDNRHash ?? manifest.hashes.dnr

        if actualCBHash != expectedCB {
            report(.error, "hash-mismatch", "content blocker \(actualCBHash.prefix(12))… ≠ \(expectedCB.prefix(12))…")
        }
        if actualDNRHash != expectedDNR {
            report(.error, "hash-mismatch", "dnr \(actualDNRHash.prefix(12))… ≠ \(expectedDNR.prefix(12))…")
        }

        var contentBlockerRules: [ContentBlockerRule] = []
        do {
            contentBlockerRules = try JSONDecoder().decode([ContentBlockerRule].self, from: contentBlockerData)
        } catch {
            report(.error, "content-blocker-decode", "\(error)")
        }

        var dnrRules: [DNRRule] = []
        do {
            dnrRules = try JSONDecoder().decode([DNRRule].self, from: dnrData)
        } catch {
            report(.error, "dnr-decode", "\(error)")
        }

        var seenContentBlocker = Set<String>()
        var duplicateCount = 0
        for (index, rule) in contentBlockerRules.enumerated() {
            if let issue = check(rule: rule) {
                report(.error, "content-blocker-rule", "rule \(index): \(issue)")
            }
            let key = fingerprint(rule)
            if !seenContentBlocker.insert(key).inserted {
                duplicateCount += 1
            }
        }

        var seenDNR = Set<String>()
        var seenDNRIDs = Set<Int>()
        for rule in dnrRules {
            if let issue = check(rule: rule) {
                report(.error, "dnr-rule", "rule \(rule.id): \(issue)")
            }
            if !seenDNRIDs.insert(rule.id).inserted {
                report(.error, "dnr-duplicate-id", "rule id \(rule.id)")
            }
            let key = dnrFingerprint(rule)
            if !seenDNR.insert(key).inserted {
                duplicateCount += 1
            }
        }

        let conflicts = conflictCount(contentBlockerRules)
        if conflicts > 0 {
            report(.warning, "conflicting-rules", "\(conflicts) url filters are both blocked and exempted")
        }

        if contentBlockerRules.count > manifest.budgets.contentBlocker {
            report(.warning, "content-blocker-budget", "\(contentBlockerRules.count) > \(manifest.budgets.contentBlocker)")
        }
        if dnrRules.count > manifest.budgets.dnr {
            report(.warning, "dnr-budget", "\(dnrRules.count) > \(manifest.budgets.dnr)")
        }
        if contentBlockerRules.count > VoidConstants.contentBlockerRuleBudget {
            report(.error, "content-blocker-hard-limit", "\(contentBlockerRules.count) rules exceed Safari's working limit")
        }
        if contentBlockerRules.count != manifest.ruleCounts.contentBlocker {
            report(.warning, "count-mismatch", "manifest says \(manifest.ruleCounts.contentBlocker), file has \(contentBlockerRules.count)")
        }
        if dnrRules.count != manifest.ruleCounts.dnr {
            report(.warning, "count-mismatch", "manifest says \(manifest.ruleCounts.dnr), file has \(dnrRules.count)")
        }
        if contentBlockerRules.isEmpty {
            report(.error, "empty-ruleset", "a pack with no content blocker rules would disable protection")
        }

        return RulePackValidation(
            issues: issues,
            contentBlockerRuleCount: contentBlockerRules.count,
            dnrRuleCount: dnrRules.count,
            duplicateContentBlockerRules: duplicateCount,
            conflictingRules: conflicts
        )
    }

    /// Returns a human readable reason when the rule is unusable.
    static func check(rule: ContentBlockerRule) -> String? {
        let filter = rule.trigger.urlFilter
        if filter.isEmpty { return "empty url-filter" }
        if filter.count > 2048 { return "url-filter too long" }
        if (try? NSRegularExpression(pattern: filter)) == nil { return "invalid url-filter regex" }

        if let types = rule.trigger.resourceType {
            let allowed = Set(ContentBlockerRule.ResourceType.allCases.map(\.rawValue))
            for type in types where !allowed.contains(type) {
                return "unknown resource-type \(type)"
            }
        }
        if let loadTypes = rule.trigger.loadType {
            for type in loadTypes where !["first-party", "third-party"].contains(type) {
                return "unknown load-type \(type)"
            }
        }
        if let domains = rule.trigger.ifDomain {
            if domains.isEmpty { return "empty if-domain" }
            for domain in domains where domain.isEmpty { return "empty if-domain entry" }
        }
        if rule.action.type == .cssDisplayNone {
            guard let selector = rule.action.selector, !selector.isEmpty else {
                return "css-display-none without selector"
            }
            if selector.count > 512 { return "selector too long" }
            if selector.contains("\n") { return "selector contains a newline" }
        } else if rule.action.selector != nil {
            return "selector on non-css action"
        }
        return nil
    }

    static func check(rule: DNRRule) -> String? {
        if rule.id <= 0 { return "id must be positive" }
        if rule.id > Int(Int32.max) { return "id out of range" }
        guard DNRRule.allowedActions.contains(rule.action.type) else {
            return "unsupported action \(rule.action.type)"
        }
        if rule.condition.urlFilter == nil && rule.condition.regexFilter == nil {
            return "missing urlFilter or regexFilter"
        }
        if let regex = rule.condition.regexFilter, (try? NSRegularExpression(pattern: regex)) == nil {
            return "invalid regexFilter"
        }
        if let types = rule.condition.resourceTypes {
            for type in types where !DNRRule.allowedResourceTypes.contains(type) {
                return "unknown resource type \(type)"
            }
        }
        if rule.action.type == "allow" && rule.priority <= 0 {
            return "allow rules need a positive priority"
        }
        return nil
    }

    static func fingerprint(_ rule: ContentBlockerRule) -> String {
        "\(rule.trigger.urlFilter)|\(rule.trigger.resourceType?.joined(separator: ",") ?? "")|\(rule.trigger.ifDomain?.joined(separator: ",") ?? "")|\(rule.action.type.rawValue)|\(rule.action.selector ?? "")"
    }

    static func dnrFingerprint(_ rule: DNRRule) -> String {
        "\(rule.priority)|\(rule.action.type)|\(rule.condition.urlFilter ?? "")|\(rule.condition.regexFilter ?? "")|\(rule.condition.resourceTypes?.joined(separator: ",") ?? "")"
    }

    /// A filter that is blocked and exempted at the same priority is a rule
    /// authoring bug: one of the two rules can never take effect.
    static func conflictCount(_ rules: [ContentBlockerRule]) -> Int {
        var blocked = Set<String>()
        var allowed = Set<String>()
        for rule in rules {
            switch rule.action.type {
            case .block: blocked.insert(rule.trigger.urlFilter)
            case .ignorePreviousRules: allowed.insert(rule.trigger.urlFilter)
            default: break
            }
        }
        return blocked.intersection(allowed).count
    }
}
