import Foundation

/// Minimal structured logger. Writes to stderr in debug builds and to a
/// rotating file in the shared container so users can attach diagnostics to a
/// bug report without any page content being recorded.
public final class VoidLog: @unchecked Sendable {
    public enum Level: String {
        case debug, info, warning, error
    }

    public static let shared = VoidLog()

    private let lock = NSLock()
    private let queue = DispatchQueue(label: "com.void.log", qos: .utility)
    private var fileURL: URL?
    private let maxBytes = 512 * 1024

    public func configure(directory: URL) {
        let url = directory.appendingPathComponent("void.log")
        lock.lock()
        fileURL = url
        lock.unlock()
    }

    public func log(_ level: Level, _ message: String, metadata: [String: String] = [:]) {
        let timestamp = ISO8601DateFormatter().string(from: Date())
        let extra = metadata.isEmpty ? "" : " " + metadata.sorted { $0.key < $1.key }.map { "\($0.key)=\($0.value)" }.joined(separator: " ")
        let line = "[\(timestamp)] \(level.rawValue.uppercased()) \(message)\(extra)\n"

        #if DEBUG
        FileHandle.standardError.write(Data(line.utf8))
        #endif

        lock.lock()
        let target = fileURL
        lock.unlock()

        guard let target else { return }
        queue.async { [weak self] in
            self?.append(line, to: target)
        }
    }

    private func append(_ line: String, to url: URL) {
        let manager = FileManager.default
        if let size = try? manager.attributesOfItem(atPath: url.path)[.size] as? Int, size > maxBytes {
            let rotated = url.deletingLastPathComponent().appendingPathComponent("void.log.1")
            try? manager.removeItem(at: rotated)
            try? manager.moveItem(at: url, to: rotated)
        }
        guard let data = line.data(using: .utf8) else { return }
        if let handle = try? FileHandle(forWritingTo: url) {
            defer { try? handle.close() }
            _ = try? handle.seekToEnd()
            try? handle.write(contentsOf: data)
        } else {
            try? data.write(to: url, options: .atomic)
        }
    }

    public func info(_ message: String, metadata: [String: String] = [:]) {
        log(.info, message, metadata: metadata)
    }

    public func warning(_ message: String, metadata: [String: String] = [:]) {
        log(.warning, message, metadata: metadata)
    }

    public func error(_ message: String, metadata: [String: String] = [:]) {
        log(.error, message, metadata: metadata)
    }
}
