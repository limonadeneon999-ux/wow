import SwiftUI

@main
struct VOIDApp: App {
    @StateObject private var model = AppModel()
    @NSApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(model)
                .frame(minWidth: 900, minHeight: 620)
                .task {
                    appDelegate.model = model
                    await model.bootstrap()
                }
        }
        .windowToolbarStyle(.unifiedCompact)
        .commands { VoidCommands(model: model) }

        Settings {
            SettingsView()
                .environmentObject(model)
                .frame(width: 520)
        }
    }
}

final class AppDelegate: NSObject, NSApplicationDelegate {
    weak var model: AppModel?

    func applicationDidFinishLaunching(_ notification: Notification) {
        NSApp.appearance = nil
        model?.startMonitoring()
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
        false
    }

    func applicationWillTerminate(_ notification: Notification) {
        model?.stopMonitoring()
    }
}

struct VoidCommands: Commands {
    @ObservedObject var model: AppModel

    var body: some Commands {
        CommandGroup(after: .toolbar) {
            Button("Refresh Statistics") {
                Task { await model.refresh() }
            }
            .keyboardShortcut("r", modifiers: .command)

            Button("Open Safari Extension Settings") {
                model.openSafariExtensionPreferences()
            }
            .keyboardShortcut(",", modifiers: [.command, .shift])
        }

        CommandGroup(replacing: .help) {
            Link("VOID Documentation", destination: URL(string: "https://github.com/limonadeneon999-ux/wow/tree/main/VOID/Documentation")!)
        }
    }
}
