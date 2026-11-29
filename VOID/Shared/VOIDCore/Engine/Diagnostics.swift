import Foundation

/// Result of a self-check shown in the app's Diagnostics tab.
public struct DiagnosticCheck: Codable, Equatable, Sendable, Identifiable {
    public enum Status: String, Codable, Sendable {
        case pass
        case warning
        case failure

        var score: Int {
            switch self {
            case .pass: return 100
            case .warning: return 60
            case .failure: return 0
            }
        }
    }

    public var id: String { code }
    public let code: String
    public let title: String
    public let status: Status
    public let detail: String

    public init(code: String, title: String, status: Status, detail: String) {
        self.code = code
        self.title = title
        self.status = status
        self.detail = detail
    }
}

public struct DiagnosticReport: Codable, Equatable, Sendable {
    public var generatedAt: Date
    public var activeVersion: String?
    public var contentBlockerRuleCount: Int
    public var dnrRuleCount: Int
    public var checks: [DiagnosticCheck]

    public var healthScore: Int {
        guard !checks.isEmpty else { return 0 }
        let total = checks.map { $0.status.score }.reduce(0, +)
        return total / checks.count
    }

    public var worstStatus: DiagnosticCheck.Status {
        if checks.contains(where: { $0.status == .failure }) { return .failure }
        if checks.contains(where: { $0.status == .warning }) { return .warning }
        return .pass
    }
}

public enum VoidDiagnostics {
    /// Build a report from real on-disk state. No value here is fabricated: an
    /// unknown state is reported as a warning, never as a pass.
    public static func report(
        store: RulePackStore,
        stats: StatsStore,
        exceptions: SiteExceptionStore,
        settings: VoidSettings
    ) -> DiagnosticReport {
        var checks: [DiagnosticCheck] = []
        let packs = store.installedPacks()
        let active = packs.first { $0.isActive }
        let snapshot = stats.currentSnapshot()

        if let active {
            checks.append(DiagnosticCheck(
                code: "rule-pack",
                title: "Rule pack loaded",
                status: active.isValid ? .pass : .failure,
                detail: "\(active.version) · \(active.manifest.ruleCounts.contentBlocker) rules"
            ))
            let budget = max(1, active.manifest.budgets.contentBlocker)
            let usage = Double(active.manifest.ruleCounts.contentBlocker) / Double(budget)
            checks.append(DiagnosticCheck(
                code: "rule-budget",
                title: "Rule budget",
                status: usage > 0.95 ? .warning : .pass,
                detail: "\(Int(usage * 100))% of the \(budget) rule budget used"
            ))
            if let date = active.manifest.generatedDate {
                let age = Calendar.current.dateComponents([.day], from: date, to: Date()).day ?? 0
                checks.append(DiagnosticCheck(
                    code: "list-freshness",
                    title: "List freshness",
                    status: age > 30 ? .warning : .pass,
                    detail: "compiled \(age) day(s) ago"
                ))
            }
            let errorIssues = active.validationIssues.filter { $0.severity == .error }
            checks.append(DiagnosticCheck(
                code: "rule-validation",
                title: "Rule validation",
                status: errorIssues.isEmpty ? .pass : .failure,
                detail: errorIssues.isEmpty ? "all rules valid" : "\(errorIssues.count) invalid rule(s)"
            ))
        } else {
            checks.append(DiagnosticCheck(
                code: "rule-pack",
                title: "Rule pack loaded",
                status: .failure,
                detail: "no active rule pack in the shared container"
            ))
        }

        checks.append(DiagnosticCheck(
            code: "statistics",
            title: "Statistics pipeline",
            status: snapshot.total > 0 ? .pass : .warning,
            detail: snapshot.total > 0
                ? "\(snapshot.total) events recorded since \(VoidDate.dayFormatter.string(from: snapshot.firstEventAt ?? Date()))"
                : "no events yet — open Safari with VOID enabled"
        ))

        let paused = exceptions.all().filter { $0.mode == .paused }
        checks.append(DiagnosticCheck(
            code: "exceptions",
            title: "Site exceptions",
            status: paused.count > 25 ? .warning : .pass,
            detail: paused.isEmpty ? "none" : "\(paused.count) paused site(s)"
        ))

        let custom = CustomRuleCompiler.compile(settings.customRules)
        checks.append(DiagnosticCheck(
            code: "custom-rules",
            title: "Custom rules",
            status: custom.issues.isEmpty ? .pass : .warning,
            detail: custom.issues.isEmpty
                ? "\(custom.dnrRules.count) network · \(custom.cosmeticSelectors.count) cosmetic"
                : "\(custom.issues.count) line(s) need attention"
        ))

        checks.append(DiagnosticCheck(
            code: "protection",
            title: "Protection enabled",
            status: settings.protectionEnabled ? .pass : .warning,
            detail: settings.protectionEnabled ? settings.aggressiveness.title : "disabled in settings"
        ))

        return DiagnosticReport(
            generatedAt: Date(),
            activeVersion: active?.version,
            contentBlockerRuleCount: active?.manifest.ruleCounts.contentBlocker ?? 0,
            dnrRuleCount: active?.manifest.ruleCounts.dnr ?? 0,
            checks: checks
        )
    }
}
