import Foundation

/// Shared constants and the on-disk layout used by the app, the content
/// blocker extension and the web extension bridge.
public enum VoidConstants {
    public static let appBundleIdentifier = "com.void.adblock"
    public static let extensionBundleIdentifier = "com.void.adblock.Extension"
    public static let contentBlockerBundleIdentifier = "com.void.adblock.ContentBlocker"
    public static let appGroupIdentifier = "group.com.void.adblock"

    public static let version = "1.0.0"
    public static let statsSchemaVersion = 1
    public static let rulePackSchemaVersion = 1

    /// Safari rejects a content blocker ruleset above 150 000 rules and slows
    /// down noticeably long before that, so VOID ships a lower working budget.
    public static let contentBlockerRuleBudget = 60_000
    public static let dnrRuleBudget = 12_000
}

public enum VoidPaths {
    /// Root directory shared between the app and its extensions when an App
    /// Group container is available, otherwise a per-user Application Support
    /// directory (used for unsigned local builds).
    public static func sharedRoot() -> URL {
        #if canImport(Darwin)
        if let group = FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: VoidConstants.appGroupIdentifier
        ) {
            return group.appendingPathComponent("VOID", isDirectory: true)
        }
        #endif
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSTemporaryDirectory())
        return base.appendingPathComponent("VOID", isDirectory: true)
    }

    public static func ensureDirectory(_ url: URL) throws {
        try FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
    }
}
