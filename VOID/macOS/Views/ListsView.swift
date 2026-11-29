import AppKit
import SwiftUI
import VOIDCore

struct ListsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                activeCard
                historyCard
                sourcesCard
                importCard
            }
            .padding(24)
        }
        .navigationTitle("Filter Lists")
    }

    private var activeCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    SectionTitle(text: "Active rule pack")
                    Spacer()
                    if model.activePack != nil {
                        Button("Roll back") { model.rollback() }
                            .controlSize(.small)
                    }
                }

                if let pack = model.activePack {
                    HStack(alignment: .top, spacing: 18) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(pack.version)
                                .font(.system(size: 14, weight: .semibold, design: .monospaced))
                            Text("\(pack.manifest.ruleCounts.contentBlocker) content blocker rules · \(pack.manifest.ruleCounts.dnr) network rules")
                                .font(.system(size: 11))
                                .foregroundStyle(.secondary)
                            Text("Compiled \(pack.manifest.generatedAt)")
                                .font(.system(size: 10.5))
                                .foregroundStyle(.tertiary)
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 4) {
                            StatusRow(
                                status: pack.isValid ? DiagnosticCheck.Status.pass : DiagnosticCheck.Status.failure,
                                title: pack.isValid ? "Validated" : "Invalid",
                                detail: pack.isValid ? "hashes and rules verified" : "\(pack.validationIssues.count) issue(s)"
                            )
                            .frame(width: 220)
                        }
                    }
                } else {
                    EmptyHint(text: "No rule pack installed. Reinstall the app or import a pack below.")
                }
            }
        }
    }

    private var historyCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "Installed packs")
                if model.packs.isEmpty {
                    EmptyHint(text: "Nothing installed yet.")
                } else {
                    ForEach(model.packs, id: \.version) { pack in
                        HStack(spacing: 12) {
                            Image(systemName: pack.isActive ? "largecircle.fill.circle" : "circle")
                                .foregroundStyle(pack.isActive ? Color.voidAccent : Color.secondary)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(pack.version).font(.system(size: 11.5, design: .monospaced))
                                Text(pack.installedAt.formatted(date: .abbreviated, time: .shortened))
                                    .font(.system(size: 10))
                                    .foregroundStyle(.tertiary)
                            }
                            Spacer()
                            Text("\(pack.manifest.ruleCounts.contentBlocker) rules")
                                .font(.system(size: 10.5))
                                .foregroundStyle(.secondary)
                            if !pack.isActive {
                                Button("Activate") { model.activate(pack) }
                                    .controlSize(.small)
                            }
                        }
                    }
                }
            }
        }
    }

    private var sourcesCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "Sources and licences")
                if let pack = model.activePack, !pack.manifest.sources.isEmpty {
                    ForEach(pack.manifest.sources, id: \.id) { source in
                        HStack(spacing: 10) {
                            Text(source.name)
                                .font(.system(size: 12, weight: .medium))
                            Text(source.category.uppercased())
                                .font(.system(size: 8.5, weight: .semibold))
                                .tracking(0.6)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Capsule().fill(Color.primary.opacity(0.06)))
                            Spacer()
                            Text(source.license)
                                .font(.system(size: 10.5, design: .monospaced))
                                .foregroundStyle(.secondary)
                            Text("\(source.rules.network + source.rules.cosmetic) rules")
                                .font(.system(size: 10.5))
                                .foregroundStyle(.tertiary)
                        }
                    }
                } else {
                    EmptyHint(text: "The active pack does not declare its sources.")
                }
            }
        }
    }

    private var importCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "Import a compiled pack")
                Text("Select the folder produced by npm run build:lists. VOID validates hashes, rule syntax and budgets before anything is installed; a rejected pack leaves the current one untouched.")
                    .font(.system(size: 10.5))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                HStack {
                    Button("Choose folder…") { chooseFolder() }
                    if let error = model.importError {
                        Text(error)
                            .font(.system(size: 10.5))
                            .foregroundStyle(Color.voidBad)
                    }
                    Spacer()
                }
            }
        }
    }

    private func chooseFolder() {
        let panel = NSOpenPanel()
        panel.canChooseDirectories = true
        panel.canChooseFiles = false
        panel.allowsMultipleSelection = false
        panel.prompt = "Import"
        if panel.runModal() == .OK, let url = panel.url {
            model.importPack(from: url)
        }
    }
}
