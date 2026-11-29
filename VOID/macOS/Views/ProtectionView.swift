import SwiftUI
import VOIDCore

struct ProtectionView: View {
    @EnvironmentObject private var model: AppModel
    @State private var newDomain: String = ""
    @State private var customRules: String = ""
    @State private var rulesLoaded = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                masterSwitch
                engines
                pausedSites
                customRulesCard
            }
            .padding(24)
        }
        .navigationTitle("Protection")
        .onAppear {
            guard !rulesLoaded else { return }
            customRules = model.settings.customRules
            rulesLoaded = true
        }
    }

    private var masterSwitch: some View {
        VoidCard {
            HStack(spacing: 14) {
                Image(systemName: "shield.lefthalf.filled")
                    .font(.system(size: 26))
                    .foregroundStyle(model.settings.protectionEnabled ? Color.voidAccent : Color.secondary)
                VStack(alignment: .leading, spacing: 3) {
                    Text("VOID protection")
                        .font(.system(size: 14, weight: .semibold))
                    Text("Disabling this stops both engines immediately, in every tab.")
                        .font(.system(size: 11))
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Toggle("", isOn: Binding(
                    get: { model.settings.protectionEnabled },
                    set: { model.setProtection($0) }
                ))
                .labelsHidden()
                .toggleStyle(.switch)
            }
        }
    }

    private var engines: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 14) {
                SectionTitle(text: "Engines")
                engineRow(
                    title: "Network engine",
                    detail: "Declarative Net Request rules evaluated by Safari before a request leaves the page.",
                    enabled: model.settings.networkFilteringEnabled,
                    symbol: "network"
                ) { value in
                    model.update { $0.networkFilteringEnabled = value }
                }
                engineRow(
                    title: "Cosmetic engine",
                    detail: "Selector lists from the compiled pack, applied to every frame.",
                    enabled: model.settings.cosmeticFilteringEnabled,
                    symbol: "rectangle.dashed"
                ) { value in
                    model.update { $0.cosmeticFilteringEnabled = value }
                }
                engineRow(
                    title: "Heuristic engine",
                    detail: "Scores unknown elements by structure and hides only what it can justify.",
                    enabled: model.settings.heuristicDetectionEnabled,
                    symbol: "sparkle.magnifyingglass"
                ) { value in
                    model.update { $0.heuristicDetectionEnabled = value }
                }
                engineRow(
                    title: "Cleanup",
                    detail: "Collapses wrappers left empty after an ad is hidden.",
                    enabled: model.settings.cleanupContainersEnabled,
                    symbol: "rectangle.compress.vertical"
                ) { value in
                    model.update { $0.cleanupContainersEnabled = value }
                }

                Divider().opacity(0.4)

                HStack {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Mode")
                            .font(.system(size: 12, weight: .medium))
                        Text(model.settings.aggressiveness.detail)
                            .font(.system(size: 10.5))
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer()
                    Picker("", selection: Binding(
                        get: { model.settings.aggressiveness },
                        set: { value in model.update { $0.aggressiveness = value } }
                    )) {
                        ForEach(VoidSettings.Aggressiveness.allCases, id: \.self) { mode in
                            Text(mode.title).tag(mode)
                        }
                    }
                    .labelsHidden()
                    .frame(width: 160)
                }
            }
        }
    }

    private func engineRow(
        title: String,
        detail: String,
        enabled: Bool,
        symbol: String,
        onChange: @escaping (Bool) -> Void
    ) -> some View {
        HStack(spacing: 12) {
            Image(systemName: symbol)
                .frame(width: 20)
                .foregroundStyle(.secondary)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 12.5, weight: .medium))
                Text(detail)
                    .font(.system(size: 10.5))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 8)
            Toggle("", isOn: Binding(get: { enabled }, set: onChange))
                .labelsHidden()
                .toggleStyle(.switch)
                .controlSize(.small)
        }
    }

    private var pausedSites: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 12) {
                SectionTitle(text: "Paused sites")
                Text("Pausing a site removes every VOID rule there until you resume it. Use it when a site refuses to work.")
                    .font(.system(size: 10.5))
                    .foregroundStyle(.secondary)

                HStack {
                    TextField("example.com", text: $newDomain)
                        .textFieldStyle(.roundedBorder)
                        .frame(width: 240)
                        .onSubmit(addDomain)
                    Button("Pause site", action: addDomain)
                        .disabled(newDomain.trimmingCharacters(in: .whitespaces).isEmpty)
                    Spacer()
                }

                if model.pausedSites.isEmpty {
                    EmptyHint(text: "No paused sites.")
                } else {
                    ForEach(model.pausedSites) { exception in
                        HStack(spacing: 10) {
                            Image(systemName: exception.mode == .paused ? "pause.circle" : "exclamationmark.bubble")
                                .foregroundStyle(.secondary)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(exception.domain).font(.system(size: 12))
                                if let note = exception.note {
                                    Text(note).font(.system(size: 10)).foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            Text(exception.createdAt.formatted(date: .abbreviated, time: .omitted))
                                .font(.system(size: 10))
                                .foregroundStyle(.tertiary)
                            Button("Resume") {
                                model.setPaused(false, domain: exception.domain)
                            }
                            .controlSize(.small)
                        }
                    }
                }
            }
        }
    }

    private var customRulesCard: some View {
        VoidCard {
            VStack(alignment: .leading, spacing: 10) {
                SectionTitle(text: "Custom rules")
                Text("One rule per line: ||ads.example.com^ to block, @@||cdn.example.com^ to exempt, example.com##.ad-slot to hide. Unsupported syntax is reported, never guessed.")
                    .font(.system(size: 10.5))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)

                TextEditor(text: $customRules)
                    .font(.system(size: 11.5, design: .monospaced))
                    .frame(minHeight: 120)
                    .padding(8)
                    .background(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .fill(Color.primary.opacity(0.04))
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .strokeBorder(Color.primary.opacity(0.08), lineWidth: 1)
                    )

                HStack {
                    let compiled = CustomRuleCompiler.compile(customRules)
                    Text("\(compiled.dnrRules.count) network · \(compiled.cosmeticSelectors.count) cosmetic · \(compiled.issues.count) issue(s)")
                        .font(.system(size: 10.5))
                        .foregroundStyle(compiled.issues.isEmpty ? .secondary : Color.voidWarning)
                    Spacer()
                    Button("Save rules") {
                        model.update { $0.customRules = customRules }
                        model.statusMessage = "Custom rules saved"
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.voidAccent)
                    .controlSize(.small)
                }
            }
        }
    }

    private func addDomain() {
        let domain = newDomain.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !domain.isEmpty, domain.contains("."), !domain.contains(" ") else { return }
        model.setPaused(true, domain: domain)
        newDomain = ""
    }
}
