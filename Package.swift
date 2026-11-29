// swift-tools-version:5.9
//
// Local development manifest for VOIDCore.
//
// The shipping product is built with the Xcode project (VOID/VOID.xcodeproj).
// This manifest exists so the platform-independent core (rule validation,
// statistics, rule-pack versioning, custom rule compiler) can be type-checked
// and unit tested on Linux and macOS with `swift test`.

import PackageDescription

let package = Package(
    name: "VOIDCore",
    platforms: [.macOS(.v14)],
    products: [
        .library(name: "VOIDCore", targets: ["VOIDCore"])
    ],
    targets: [
        .target(
            name: "VOIDCore",
            path: "VOID/Shared/VOIDCore"
        ),
        .testTarget(
            name: "VOIDCoreTests",
            dependencies: ["VOIDCore"],
            path: "VOID/Tests/VOIDCoreTests"
        )
    ]
)
