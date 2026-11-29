import Foundation

public final class SettingsStore: @unchecked Sendable {
    private let fileURL: URL
    private let lock = NSLock()
    private var cached: VoidSettings

    public init(directory: URL) {
        try? VoidPaths.ensureDirectory(directory)
        self.fileURL = directory.appendingPathComponent("settings.json")
        self.cached = SettingsStore.load(fileURL) ?? VoidSettings()
    }

    public func current() -> VoidSettings {
        lock.lock()
        defer { lock.unlock() }
        return cached
    }

    public func save(_ settings: VoidSettings) {
        lock.lock()
        cached = settings
        lock.unlock()
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? encoder.encode(settings) else { return }
        try? data.write(to: fileURL, options: .atomic)
    }

    public func mutate(_ change: (inout VoidSettings) -> Void) {
        var settings = current()
        change(&settings)
        save(settings)
    }

    private static func load(_ url: URL) -> VoidSettings? {
        guard let data = try? Data(contentsOf: url) else { return nil }
        if let settings = try? JSONDecoder().decode(VoidSettings.self, from: data) {
            return settings
        }
        // A corrupt file must never disable protection: keep a copy for
        // diagnosis and fall back to defaults.
        let backup = url.deletingPathExtension().appendingPathExtension("corrupt.json")
        try? FileManager.default.removeItem(at: backup)
        try? FileManager.default.copyItem(at: url, to: backup)
        return nil
    }
}
