// swift-tools-version:5.9
import PackageDescription

// Host-side (macOS) test harness for the pure logic shared with the watchOS target.
// Sources are symlinked from targets/watch/Core so the exact same files are tested and shipped.
let package = Package(
    name: "ArtZikrCore",
    platforms: [.macOS(.v13)],
    targets: [
        .target(name: "ArtZikrCore", path: "Sources/ArtZikrCore"),
        .testTarget(name: "ArtZikrCoreTests", dependencies: ["ArtZikrCore"], path: "Tests/ArtZikrCoreTests"),
    ]
)
