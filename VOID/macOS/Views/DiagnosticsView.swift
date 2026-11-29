import SwiftUI
import VOIDCore

struct DiagnosticsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                scoreCard
                checksCard
                explanationCard
            }
            .padding(24)
        }
        .navigationTitle("Diagnostics")
    }

    private var scoreCard: some View {
        VoidCard {
            HStack(spacing: 20) {
                ZStack {
                    Circle()
                        .stroke(Color.primary.opacity(0.08), lineWidth: 9)
                    Circle()
                        .trim(from: 0, to: CGFloat(model.diagnostics?.healthScore ?? 0) / 100)
                        .stroke(scoreColor, style: StrokeStyle(lineWidth: 9, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                    Text("\(model.diagnostics?.healthScore ?? 0)")
                        .font(.system(size: 20, weight: .semibold, design: .rounded))
                        .monospacedDigit()
                }
                .frame(width: 72, height: 72)

                VStack(alignment: .leading, spacing: 4) {
                    Text("Configuration health")
                        .font(.system(size: 14, weight: .semibold))
                    Text(summary)
                        .font(.system(size: 11))
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                    if let report = model.diagnostics {
                        Text("\(report.contentBlockerRuleCount) content blocker rules · \(report.dnrRuleCount) network rules")
                            .font(.system(size: 10.5))
                            .foregroundStyle(.tertiary)
                    }
                }
                Spacer()
                VStack(spacing: 8) {
                    Button("Export report") { model.exportDiagnostics() }
                        .controlSize(.small)
                    Button("Refresh") {
                        Task { await model.refresh() }
                    }
                    .controlSize(.small)
                }
            }
        }
    }

    private var checksCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 14) {
                SectionTitle(text: "Checks")
                if let report = model.diagnostics {
                    ForEach(report.checks) { check in
                        StatusRow(status: check.status, title: check.title, detail: check.detail)
                        if check.id != report.checks.last?.id {
                            Divider().opacity(0.3)
                        }
                    }
                } else {
                    EmptyHint(text: "No report yet.")
                }
            }
        }
    }

    private var explanationCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 8) {
                SectionTitle(text: "What these checks mean")
                Text("Every check reads real on-disk state: the installed rule pack and its hashes, the statistics pipeline, your exceptions and the compiled custom rules. A missing or unknown value is reported as a warning, never as a pass.")
                    .font(.system(size: 11))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                Text("A high score does not prove that a given site is clean. Only Safari can confirm which rules it applied; VOID reports those matches when Safari exposes them.")
                    .font(.system(size: 11))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private var scoreColor: Color {
        guard let status = model.diagnostics?.worstStatus else { return .secondary }
        switch status {
        case .pass: return .voidGood
        case .warning: return .voidWarning
        case .failure: return .voidBad
        }
    }

    private var summary: String {
        guard let report = model.diagnostics else { return "Waiting for the first report." }
        switch report.worstStatus {
        case .pass: return "Every check passed. VOID is configured as expected."
        case .warning: return "VOID is protecting you, but one check needs attention."
        case .failure: return "Protection is not fully operational. Fix the failing check below."
        }
    }
}
