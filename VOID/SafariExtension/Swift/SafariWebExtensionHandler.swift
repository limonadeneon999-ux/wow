import Foundation
import SafariServices
import VOIDCore

/// Native side of the extension bridge.
///
/// Safari delivers `browser.runtime.sendNativeMessage` calls here. The payload
/// is treated as untrusted input: it is decoded into `BridgeMessage`, events are
/// sanitised, and only aggregates ever reach the statistics store.
final class SafariWebExtensionHandler: NSObject, NSExtensionRequestHandling {
    private let environment = VoidEnvironment.shared

    func beginRequest(with context: NSExtensionContext) {
        let item = context.inputItems.first as? NSExtensionItem
        let message = (item?.userInfo?[SFExtensionMessageKey] as? [String: Any]) ?? [:]

        let reply = handle(message)

        let response = NSExtensionItem()
        response.userInfo = [SFExtensionMessageKey: BridgeCodec.encodeReply(reply)]
        context.completeRequest(returningItems: [response], completionHandler: nil)
    }

    private func handle(_ message: [String: Any]) -> BridgeReply {
        guard let decoded = BridgeCodec.decodeMessage(message) else {
            return BridgeReply(ok: false, message: "malformed message")
        }

        switch decoded.action {
        case .ping:
            return BridgeReply(
                ok: true,
                activeVersion: environment.rulePacks.activeVersion(),
                message: "pong"
            )

        case .recordEvents:
            guard let domain = decoded.domain, !domain.isEmpty else {
                return BridgeReply(ok: false, message: "missing domain")
            }
            let events = BridgeCodec.sanitize(decoded.events ?? []).map { event in
                BlockEvent(
                    timestamp: event.timestamp,
                    domain: domain,
                    resourceHost: event.resourceHost,
                    kind: event.kind,
                    count: event.count
                )
            }
            if !events.isEmpty, environment.settings.current().statisticsEnabled {
                environment.stats.record(events)
            }
            let snapshot = environment.stats.currentSnapshot()
            return BridgeReply(
                ok: true,
                totalBlocked: snapshot.total,
                totalTrackers: snapshot.tracker,
                activeVersion: environment.rulePacks.activeVersion()
            )

        case .siteStatus:
            let domain = decoded.domain ?? ""
            return BridgeReply(
                ok: true,
                paused: domain.isEmpty ? false : environment.exceptions.isPaused(domain: domain),
                totalBlocked: environment.stats.currentSnapshot().total,
                activeVersion: environment.rulePacks.activeVersion()
            )

        case .totals:
            let snapshot = environment.stats.currentSnapshot()
            return BridgeReply(
                ok: true,
                totalBlocked: snapshot.total,
                totalTrackers: snapshot.tracker,
                activeVersion: environment.rulePacks.activeVersion()
            )

        case .activePack:
            guard let payload = environment.rulePacks.activePackPayload() else {
                return BridgeReply(ok: false, message: "no active rule pack")
            }
            return BridgeReply(
                ok: true,
                activeVersion: payload.version,
                dnrRulesJSON: payload.dnrRulesJSON,
                cosmeticRulesJSON: payload.cosmeticRulesJSON
            )

        case .reportIssue:
            guard let domain = decoded.domain, !domain.isEmpty else {
                return BridgeReply(ok: false, message: "missing domain")
            }
            environment.exceptions.reportIssue(domain: domain, note: decoded.note)
            VoidLog.shared.info("false positive reported", metadata: ["domain": domain])
            return BridgeReply(ok: true, message: "recorded locally")
        }
    }
}
