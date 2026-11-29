import SwiftUI
import VOIDCore

struct SettingsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                behaviorCard
                statisticsCard
                privacyCard
            }
            .padding(24)
        }
        .navigationTitle("Settings")
    }

    private var behaviorCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(text: "Behaviour")
                Toggle("Show today's count on the Safari toolbar icon", isOn: Binding(
                    get: { !model.settings.hideNotificationBadge },
                    set: { value in model.update { $0.hideNotificationBadge = !value } }
                ))
                Toggle("Keep statistics locally", isOn: Binding(
                    get: { model.settings.statisticsEnabled },
                    set: { value in model.update { $0.statisticsEnabled = value } }
                ))
                Text("Statistics are written to this Mac only. There is no server and no account.")
                    .font(.system(size: 10.5))
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var statisticsCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(text: "Statistics")
                HStack {
                    Text("Keep daily history for")
                        .font(.system(size: 12))
                    Spacer()
                    Stepper(
                        "\(model.settings.logRetentionDays) days",
                        value: Binding(
                            get: { model.settings.logRetentionDays },
                            set: { value in
                                model.update { $0.logRetentionDays = value }
                                model.pruneStatistics()
                            }
                        ),
                        in: 1...90
                    )
                    .frame(width: 160)
                }

                HStack {
                    Text("Average response size used for the data estimate")
                        .font(.system(size: 12))
                    Spacer()
                    TextField("", value: Binding(
                        get: { model.settings.estimatedAverageResponseBytes },
                        set: { value in model.update { $0.estimatedAverageResponseBytes = max(1_000, value) } }
                    ), format: .number)
                    .textFieldStyle(.roundedBorder)
                    .frame(width: 100)
                    Text("bytes").font(.system(size: 11)).foregroundStyle(.secondary)
                }

                HStack {
                    Button("Clear statistics") { model.clearStatistics() }
                        .controlSize(.small)
                    Spacer()
                    if let last = model.lastRefresh {
                        Text("Updated \(last.formatted(date: .omitted, time: .standard))")
                            .font(.system(size: 10))
                            .foregroundStyle(.tertiary)
                    }
                }
            }
        }
    }

    private var privacyCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 8) {
                SectionTitle(text: "Privacy")
                bullet("No telemetry, no analytics, no remote endpoint.")
                bullet("Stored per event: page host, blocked host, kind, count, timestamp.")
                bullet("Never stored: full URLs, page text, form data, identifiers.")
                bullet("Safari permissions are limited to what the engines need; each one is documented in VOID/Documentation/Permissions.md.")
            }
        }
    }

    private func bullet(_ text: String) -> some View {
        HStack(alignment: .top, spacing: 8) {
            Circle()
                .fill(Color.voidAccent)
                .frame(width: 4, height: 4)
                .padding(.top, 5)
            Text(text)
                .font(.system(size: 11))
                .foregroundStyle(.secondary)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}

struct AboutView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack(spacing: 16) {
                    VoidMark(size: 64)
                    VStack(alignment: .leading, spacing: 4) {
                        Text("VOID")
                            .font(.system(size: 26, weight: .semibold, design: .rounded))
                            .tracking(2)
                        Text("A cleaner web. Without compromise.")
                            .font(.system(size: 12))
                            .foregroundStyle(.secondary)
                        Text("Version \(VoidConstants.version) · build \(VoidConstants.version)")
                            .font(.system(size: 10.5, design: .monospaced))
                            .foregroundStyle(.tertiary)
                    }
                }

                VoidCard {
                    VStack(alignment: .leading, spacing: 10) {
                        SectionTitle(text: "How it works")
                        Text("VOID ships a Safari web extension built on Declarative Net Request for network blocking, compiled selector lists for cosmetic filtering, and a local heuristic engine that scores unknown elements before hiding anything. Nothing is sent to a server.")
                            .font(.system(size: 11.5))
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                        Text("A native content blocker extension was evaluated and deliberately not shipped: it cannot express per-site exceptions at runtime, cannot merge user rules, and cannot report which rule matched. The web extension covers all three.")
                            .font(.system(size: 11.5))
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }

                VoidCard {
                    VStack(alignment: .leading, spacing: 8) {
                        SectionTitle(text: "Licences")
                        Text("VOID is released under the MIT licence. Filter sources keep their own licences, listed in the Filter Lists screen and in VOID/Documentation/FilterLists.md.")
                            .font(.system(size: 11))
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }

                Spacer()
            }
            .padding(24)
        }
        .navigationTitle("About")
    }
}
