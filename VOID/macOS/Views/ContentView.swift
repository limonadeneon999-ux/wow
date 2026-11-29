import SwiftUI

enum VoidSection: String, CaseIterable, Identifiable {
    case dashboard
    case protection
    case lists
    case diagnostics
    case settings
    case about

    var id: String { rawValue }

    var title: String {
        switch self {
        case .dashboard: return "Dashboard"
        case .protection: return "Protection"
        case .lists: return "Filter Lists"
        case .diagnostics: return "Diagnostics"
        case .settings: return "Settings"
        case .about: return "About"
        }
    }

    var symbol: String {
        switch self {
        case .dashboard: return "chart.bar.xaxis"
        case .protection: return "shield.lefthalf.filled"
        case .lists: return "list.bullet.rectangle"
        case .diagnostics: return "stethoscope"
        case .settings: return "slider.horizontal.3"
        case .about: return "info.circle"
        }
    }
}

struct ContentView: View {
    @EnvironmentObject private var model: AppModel
    @State private var selection: VoidSection = .dashboard

    var body: some View {
        NavigationSplitView {
            List(VoidSection.allCases, selection: $selection) { section in
                Label(section.title, systemImage: section.symbol)
                    .tag(section)
            }
            .navigationSplitViewColumnWidth(min: 190, ideal: 210, max: 240)
            .safeAreaInset(edge: .top) {
                VoidBrandHeader()
                    .padding(.horizontal, 14)
                    .padding(.top, 8)
            }
        } detail: {
            Group {
                switch selection {
                case .dashboard: DashboardView()
                case .protection: ProtectionView()
                case .lists: ListsView()
                case .diagnostics: DiagnosticsView()
                case .settings: SettingsView()
                case .about: AboutView()
                }
            }
            .background(Color.voidBackground)
        }
        .frame(minWidth: 900, minHeight: 620)
        .toolbar {
            ToolbarItem(placement: .status) {
                ProtectionPill(enabled: model.settings.protectionEnabled)
            }
        }
    }
}

struct VoidBrandHeader: View {
    var body: some View {
        HStack(spacing: 10) {
            VoidMark(size: 30)
            VStack(alignment: .leading, spacing: 1) {
                Text("VOID")
                    .font(.system(size: 15, weight: .semibold, design: .rounded))
                    .tracking(1.4)
                Text("A cleaner web")
                    .font(.system(size: 10))
                    .foregroundStyle(.secondary)
            }
            Spacer()
        }
        .padding(.bottom, 6)
    }
}

struct VoidMark: View {
    var size: CGFloat = 28

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.26, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [Color(red: 0.11, green: 0.11, blue: 0.15), Color(red: 0.02, green: 0.02, blue: 0.04)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
            Circle()
                .fill(
                    LinearGradient(
                        colors: [Color(red: 0.55, green: 0.49, blue: 1.0), Color(red: 0.36, green: 0.88, blue: 1.0)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .frame(width: size * 0.62, height: size * 0.62)
            Circle()
                .fill(Color(red: 0.05, green: 0.05, blue: 0.09))
                .frame(width: size * 0.38, height: size * 0.38)
                .offset(x: size * 0.1, y: -size * 0.1)
            Circle()
                .fill(Color(red: 0.36, green: 0.88, blue: 1.0))
                .frame(width: size * 0.09, height: size * 0.09)
                .offset(x: size * 0.26, y: -size * 0.28)
        }
        .frame(width: size, height: size)
        .overlay(
            RoundedRectangle(cornerRadius: size * 0.26, style: .continuous)
                .strokeBorder(Color.white.opacity(0.08), lineWidth: 1)
        )
        .accessibilityLabel("VOID")
    }
}

struct ProtectionPill: View {
    let enabled: Bool

    var body: some View {
        HStack(spacing: 6) {
            Circle()
                .fill(enabled ? Color.voidGood : Color.voidWarning)
                .frame(width: 7, height: 7)
            Text(enabled ? "Protection on" : "Protection off")
                .font(.system(size: 11, weight: .medium))
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 5)
        .background(Capsule().fill(Color.primary.opacity(0.06)))
    }
}

extension Color {
    static let voidBackground = Color(nsColor: .windowBackgroundColor)
    static let voidAccent = Color(red: 0.486, green: 0.424, blue: 1.0)
    static let voidGood = Color(red: 0.29, green: 0.87, blue: 0.5)
    static let voidWarning = Color(red: 0.98, green: 0.75, blue: 0.14)
    static let voidBad = Color(red: 0.97, green: 0.44, blue: 0.44)
}
