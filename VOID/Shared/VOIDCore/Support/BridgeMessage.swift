import Foundation

/// Message contract between the Safari web extension and the containing app.
///
/// The extension only ever sends aggregates: page host, blocked host, kind and
/// count. No URL path, no page content, no user identifier.
public struct BridgeMessage: Codable, Equatable, Sendable {
    public enum Action: String, Codable, Sendable {
        case ping
        case recordEvents
        case siteStatus
        case totals
        case reportIssue
        case activePack
    }

    public var action: Action
    public var domain: String?
    public var events: [BlockEvent]?
    public var note: String?

    public init(action: Action, domain: String? = nil, events: [BlockEvent]? = nil, note: String? = nil) {
        self.action = action
        self.domain = domain
        self.events = events
        self.note = note
    }
}

public struct BridgeReply: Codable, Equatable, Sendable {
    public var ok: Bool
    public var paused: Bool?
    public var totalBlocked: Int?
    public var totalTrackers: Int?
    public var activeVersion: String?
    public var message: String?
    /// Raw JSON text of the active pack, so the extension can apply exactly the
    /// rules the app has installed instead of a stale bundled copy.
    public var dnrRulesJSON: String?
    public var cosmeticRulesJSON: String?

    public init(
        ok: Bool,
        paused: Bool? = nil,
        totalBlocked: Int? = nil,
        totalTrackers: Int? = nil,
        activeVersion: String? = nil,
        message: String? = nil,
        dnrRulesJSON: String? = nil,
        cosmeticRulesJSON: String? = nil
    ) {
        self.ok = ok
        self.paused = paused
        self.totalBlocked = totalBlocked
        self.totalTrackers = totalTrackers
        self.activeVersion = activeVersion
        self.message = message
        self.dnrRulesJSON = dnrRulesJSON
        self.cosmeticRulesJSON = cosmeticRulesJSON
    }
}

/// Decodes bridge traffic defensively: the extension is a separate process and
/// its messages are treated as untrusted input.
public enum BridgeCodec {
    public static let encoder: JSONEncoder = {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        return encoder
    }()

    public static let decoder: JSONDecoder = {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return decoder
    }()

    public static func decodeMessage(_ object: Any) -> BridgeMessage? {
        guard JSONSerialization.isValidJSONObject(object),
              let data = try? JSONSerialization.data(withJSONObject: object) else {
            return nil
        }
        return try? decoder.decode(BridgeMessage.self, from: data)
    }

    public static func encodeReply(_ reply: BridgeReply) -> [String: Any] {
        guard let data = try? encoder.encode(reply),
              let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return ["ok": false]
        }
        return object
    }

    /// Keep a defensive cap on payload size: a compromised or buggy extension
    /// must not be able to fill the disk in one message.
    public static func sanitize(_ events: [BlockEvent], limit: Int = 500) -> [BlockEvent] {
        events.prefix(limit).compactMap { event in
            let domain = event.domain.lowercased()
            guard !domain.isEmpty, domain.count <= 253, !domain.contains(" ") else { return nil }
            let resource = event.resourceHost?.lowercased()
            guard resource == nil || (resource!.count <= 253 && !resource!.contains(" ")) else { return nil }
            return BlockEvent(
                timestamp: event.timestamp,
                domain: domain,
                resourceHost: resource,
                kind: event.kind,
                count: min(max(1, event.count), 1_000)
            )
        }
    }
}
