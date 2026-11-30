import Charts
import SwiftUI
import VOIDCore

struct DashboardView: View {
    @EnvironmentObject private var model: AppModel

    private var week: [DayBucket] { model.snapshot.lastSevenDays() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                header
                tiles
                HStack(alignment: .top, spacing: 16) {
                    chartCard
                    statusCard
                }
                HStack(alignment: .top, spacing: 16) {
                    topSitesCard
                    recentCard
                }
                footnote
            }
            .padding(24)
        }
        .navigationTitle("Dashboard")
    }

    private var header: some View {
        HStack(alignment: .firstTextBaseline) {
            VStack(alignment: .leading, spacing: 4) {
                Text("Blocked so far")
                    .font(.system(size: 12))
                    .foregroundStyle(.secondary)
                Text(model.totalBlocked.voidCompact)
                    .font(.system(size: 52, weight: .semibold, design: .rounded))
                    .monospacedDigit()
                    .contentTransition(.numericText())
                    .accessibilityLabel("Blocked so far: \(model.totalBlocked.voidFormatted)")
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 3) {
                Text("Today")
                    .font(.system(size: 10.5, weight: .semibold))
                    .tracking(0.8)
                    .foregroundStyle(.secondary)
                Text(model.snapshot.today.total.voidFormatted)
                    .font(.system(size: 20, weight: .semibold, design: .rounded))
                    .monospacedDigit()
            }
        }
    }

    private var tiles: some View {
        HStack(spacing: 12) {
            StatTile(
                title: "Network requests",
                value: model.snapshot.network.voidCompact,
                caption: "stopped before download"
            )
            StatTile(
                title: "Elements hidden",
                value: (model.snapshot.cosmetic + model.snapshot.heuristic).voidCompact,
                caption: "\(model.snapshot.heuristic.voidCompact) found by heuristics",
                tint: .voidGood
            )
            StatTile(
                title: "Trackers",
                value: model.snapshot.tracker.voidCompact,
                caption: "advertising and analytics",
                tint: .voidWarning
            )
            StatTile(
                title: "Estimated data saved",
                value: Int64(model.estimatedSavedBytes).voidByteString,
                caption: "estimate, not a measurement",
                tint: .secondary
            )
        }
    }

    private var chartCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    SectionTitle(text: "Last seven days")
                    Spacer()
                    Text("\(week.reduce(0) { $0 + $1.total }.voidFormatted) blocked")
                        .font(.system(size: 10.5))
                        .foregroundStyle(.secondary)
                }
                Chart(week) { bucket in
                    BarMark(
                        x: .value("Day", bucket.day),
                        y: .value("Blocked", bucket.total)
                    )
                    .foregroundStyle(Color.voidAccent.gradient)
                    .cornerRadius(4)
                }
                .chartYAxis {
                    AxisMarks(position: .leading) { value in
                        AxisGridLine().foregroundStyle(Color.primary.opacity(0.06))
                        AxisValueLabel {
                            if let number = value.as(Int.self) {
                                Text(number.voidCompact)
                                    .font(.system(size: 9))
                            }
                        }
                    }
                }
                .chartXAxis {
                    AxisMarks(values: .automatic(desiredCount: 7)) { value in
                        AxisValueLabel {
                            if let day = value.as(String.self) {
                                Text(String(day.suffix(5)))
                                    .font(.system(size: 9))
                            }
                        }
                    }
                }
                .frame(height: 150)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("Blocked per day, last seven days")
                .accessibilityValue(
                    week.map { "\(String($0.day.suffix(5))): \($0.total.voidFormatted)" }.joined(separator: ", ")
                )
            }
        }
    }

    private var statusCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(text: "Protection")
                HStack(spacing: 10) {
                    Image(systemName: model.extensionEnabled == true ? "checkmark.shield.fill" : "exclamationmark.shield.fill")
                        .font(.system(size: 22))
                        .foregroundStyle(model.extensionEnabled == true ? Color.voidGood : Color.voidWarning)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(model.extensionEnabled == true ? "Active in Safari" : "Needs attention")
                            .font(.system(size: 13, weight: .semibold))
                        Text(model.extensionStateDetail)
                            .font(.system(size: 10.5))
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }

                Divider().opacity(0.4)

                VStack(alignment: .leading, spacing: 6) {
                    Text(model.settings.aggressiveness.title + " mode")
                        .font(.system(size: 12, weight: .medium))
                    Text(model.settings.aggressiveness.detail)
                        .font(.system(size: 10.5))
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }

                if model.extensionEnabled != true {
                    Button("Open Safari Settings") {
                        model.openSafariExtensionPreferences()
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.voidAccent)
                    .controlSize(.small)
                }

                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(width: 300)
    }

    private var topSitesCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "Most affected sites")
                let sites = Array(model.snapshot.sites.prefix(6))
                if sites.isEmpty {
                    EmptyHint(text: "No activity yet. Browse with VOID enabled and numbers appear here.")
                } else {
                    ForEach(sites) { site in
                        HStack(spacing: 10) {
                            Text(site.domain)
                                .font(.system(size: 12))
                                .lineLimit(1)
                            Spacer(minLength: 8)
                            GeometryReader { geometry in
                                ZStack(alignment: .leading) {
                                    Capsule().fill(Color.primary.opacity(0.06))
                                    Capsule()
                                        .fill(Color.voidAccent.opacity(0.65))
                                        .frame(width: max(3, geometry.size.width * ratio(for: site)))
                                }
                            }
                            .frame(width: 90, height: 5)
                            Text(site.total.voidCompact)
                                .font(.system(size: 11, weight: .medium, design: .rounded))
                                .monospacedDigit()
                                .frame(width: 46, alignment: .trailing)
                        }
                    }
                }
            }
        }
    }

    private var recentCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "Engine state")
                StatusRow(
                    status: model.settings.protectionEnabled ? DiagnosticCheck.Status.pass : DiagnosticCheck.Status.warning,
                    title: "Filtering",
                    detail: model.settings.protectionEnabled ? "Enabled" : "Disabled in settings"
                )
                StatusRow(
                    status: model.activePack?.isValid == true ? DiagnosticCheck.Status.pass : DiagnosticCheck.Status.failure,
                    title: "Rule pack",
                    detail: model.activePack.map { "\($0.version) · \($0.manifest.ruleCounts.contentBlocker) rules" }
                        ?? "No pack installed"
                )
                StatusRow(
                    status: model.diagnostics?.worstStatus ?? DiagnosticCheck.Status.warning,
                    title: "Diagnostics",
                    detail: "Health score \(model.diagnostics?.healthScore ?? 0)/100"
                )
                if let last = model.lastRefresh {
                    Text("Updated \(last.formatted(date: .omitted, time: .standard))")
                        .font(.system(size: 9.5))
                        .foregroundStyle(.tertiary)
                }
            }
        }
    }

    private var footnote: some View {
        Text("Counts come from Safari's rule reports and from the extension's own element log. Nothing is estimated except the data-saved figure, which uses a configurable average response size.")
            .font(.system(size: 10))
            .foregroundStyle(.tertiary)
            .fixedSize(horizontal: false, vertical: true)
    }

    private func ratio(for site: SiteStat) -> Double {
        let max = model.snapshot.sites.first?.total ?? 1
        return max == 0 ? 0 : Double(site.total) / Double(max)
    }
}
