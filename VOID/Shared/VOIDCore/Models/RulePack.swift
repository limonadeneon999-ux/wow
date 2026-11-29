import Foundation

/// Metadata describing a compiled rule pack. Produced by `tools/filterc` and
/// verified by the app before anything is installed.
public struct RulePackManifest: Codable, Equatable, Sendable {
    public struct RuleCounts: Codable, Equatable, Sendable {
        public var contentBlocker: Int
        public var dnr: Int
    }

    public struct Budgets: Codable, Equatable, Sendable {
        public var contentBlocker: Int
        public var dnr: Int
    }

    public struct Source: Codable, Equatable, Sendable {
        public struct Counts: Codable, Equatable, Sendable {
            public var network: Int
            public var cosmetic: Int
            public var dropped: Int
        }

        public var id: String
        public var name: String
        public var license: String
        public var homepage: String?
        public var category: String
        public var priority: Int
        public var sha256: String
        public var rules: Counts
    }

    public struct Hashes: Codable, Equatable, Sendable {
        public var contentBlocker: String
        public var dnr: String
    }

    public var schemaVersion: Int
    public var identifier: String
    public var displayName: String
    public var generatedAt: String
    public var ruleCounts: RuleCounts
    public var budgets: Budgets
    public var sources: [Source]
    public var diagnostics: [String: Int]
    public var hashes: Hashes

    public init(
        schemaVersion: Int = VoidConstants.rulePackSchemaVersion,
        identifier: String,
        displayName: String,
        generatedAt: String,
        ruleCounts: RuleCounts,
        budgets: Budgets,
        sources: [Source],
        diagnostics: [String: Int],
        hashes: Hashes
    ) {
        self.schemaVersion = schemaVersion
        self.identifier = identifier
        self.displayName = displayName
        self.generatedAt = generatedAt
        self.ruleCounts = ruleCounts
        self.budgets = budgets
        self.sources = sources
        self.diagnostics = diagnostics
        self.hashes = hashes
    }

    public var generatedDate: Date? {
        ISO8601DateFormatter().date(from: generatedAt)
    }

    public var totalDiagnostics: Int {
        diagnostics.values.reduce(0, +)
    }
}

/// A rule pack that is present on disk.
public struct InstalledRulePack: Identifiable, Equatable, Sendable {
    public var id: String { version }
    public let version: String
    public let manifest: RulePackManifest
    public let directory: URL
    public let installedAt: Date
    public let isValid: Bool
    public let validationIssues: [ValidationIssue]

    public var isActive: Bool = false

    public init(
        version: String,
        manifest: RulePackManifest,
        directory: URL,
        installedAt: Date,
        isValid: Bool,
        validationIssues: [ValidationIssue]
    ) {
        self.version = version
        self.manifest = manifest
        self.directory = directory
        self.installedAt = installedAt
        self.isValid = isValid
        self.validationIssues = validationIssues
    }
}

public struct ValidationIssue: Codable, Equatable, Sendable, Identifiable {
    public enum Severity: String, Codable, Sendable {
        case warning
        case error
    }

    public var id: String { "\(severity.rawValue):\(code):\(detail)" }
    public let severity: Severity
    public let code: String
    public let detail: String

    public init(severity: Severity, code: String, detail: String) {
        self.severity = severity
        self.code = code
        self.detail = detail
    }
}

public struct RulePackValidation: Equatable, Sendable {
    public var issues: [ValidationIssue]
    public var contentBlockerRuleCount: Int
    public var dnrRuleCount: Int
    public var duplicateContentBlockerRules: Int
    public var conflictingRules: Int

    public var isValid: Bool {
        !issues.contains { $0.severity == .error }
    }

    public static let empty = RulePackValidation(
        issues: [],
        contentBlockerRuleCount: 0,
        dnrRuleCount: 0,
        duplicateContentBlockerRules: 0,
        conflictingRules: 0
    )
}
