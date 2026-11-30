import XCTest
@testable import VOIDCore

final class StatsStoreTests: XCTestCase {
    private var directory: URL!

    override func setUpWithError() throws {
        directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("void-stats-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(at: directory)
    }

    func testEventsAggregateIntoSnapshot() {
        let store = StatsStore(directory: directory)
        store.record([
            BlockEvent(domain: "news.example", resourceHost: "ads.example", kind: .network, count: 3),
            BlockEvent(domain: "news.example", kind: .cosmetic),
            BlockEvent(domain: "video.example", kind: .tracker, count: 2),
        ])

        let snapshot = store.currentSnapshot()
        XCTAssertEqual(snapshot.network, 3)
        XCTAssertEqual(snapshot.cosmetic, 1)
        XCTAssertEqual(snapshot.tracker, 2)
        XCTAssertEqual(snapshot.total, 6)
        XCTAssertEqual(snapshot.sites.first?.domain, "news.example")
        XCTAssertEqual(snapshot.sites.first?.total, 4)
        XCTAssertEqual(snapshot.today.total, 6)
    }

    func testSnapshotSurvivesRestart() {
        let store = StatsStore(directory: directory)
        store.record([BlockEvent(domain: "a.example", kind: .network, count: 5)])

        let reopened = StatsStore(directory: directory)
        XCTAssertEqual(reopened.currentSnapshot().total, 5)
        XCTAssertEqual(reopened.currentSnapshot().sites.first?.domain, "a.example")
    }

    func testEventLogIsAppendOnlyJSONLines() throws {
        let store = StatsStore(directory: directory)
        store.record([
            BlockEvent(domain: "a.example", kind: .network),
            BlockEvent(domain: "b.example", kind: .heuristic),
        ])
        let text = try String(contentsOf: store.eventFileURL, encoding: .utf8)
        let lines = text.split(separator: "\n")
        XCTAssertEqual(lines.count, 2)
        for line in lines {
            let data = try XCTUnwrap(line.data(using: .utf8))
            XCTAssertNoThrow(try BridgeCodec.decoder.decode(BlockEvent.self, from: data))
        }
    }

    func testEstimatedSavingsAreDerivedFromNetworkEvents() {
        let store = StatsStore(directory: directory)
        store.record([
            BlockEvent(domain: "a.example", kind: .network, count: 10),
            BlockEvent(domain: "a.example", kind: .cosmetic, count: 10),
        ])
        let snapshot = store.currentSnapshot()
        XCTAssertEqual(snapshot.estimatedBytesSaved(averageResponseBytes: 10_000), 100_000)
        XCTAssertEqual(snapshot.estimatedBytesSaved(averageResponseBytes: 0), 10_000)
    }

    func testClearResetsEverything() {
        let store = StatsStore(directory: directory)
        store.record([BlockEvent(domain: "a.example", kind: .network)])
        store.clear()
        XCTAssertEqual(store.currentSnapshot().total, 0)
        XCTAssertFalse(FileManager.default.fileExists(atPath: store.eventFileURL.path))
    }

    func testPruneKeepsRecentDaysOnly() {
        let store = StatsStore(directory: directory)
        store.record([BlockEvent(domain: "a.example", kind: .network)])
        store.prune(olderThanDays: 30)
        XCTAssertEqual(store.currentSnapshot().days.count, 1)
    }

    func testLastSevenDaysAlwaysReturnsSevenBuckets() {
        let store = StatsStore(directory: directory)
        store.record([BlockEvent(domain: "a.example", kind: .network, count: 4)])
        let week = store.currentSnapshot().lastSevenDays()
        XCTAssertEqual(week.count, 7)
        XCTAssertEqual(week.last?.total, 4)
    }

    func testConcurrentBatchesDoNotLoseCounts() {
        let store = StatsStore(directory: directory)
        let batches = 8
        let perBatch = 50
        let group = DispatchGroup()

        for _ in 0..<batches {
            DispatchQueue.global().async(group: group) {
                for index in 0..<perBatch {
                    store.record([BlockEvent(domain: "site\(index % 5).example", kind: .network)])
                }
            }
        }
        group.wait()

        let snapshot = store.currentSnapshot()
        XCTAssertEqual(snapshot.network, batches * perBatch)
        XCTAssertEqual(snapshot.total, batches * perBatch)
        XCTAssertEqual(snapshot.sites.count, 5)
        XCTAssertTrue(snapshot.sites[0].total >= snapshot.sites[1].total, "sites stay sorted by volume")
    }
}
