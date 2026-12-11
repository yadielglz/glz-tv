// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "GlzTVCore",
    platforms: [
        .tvOS(.v16),
        .macOS(.v13)
    ],
    products: [
        .library(name: "GlzTVCore", targets: ["GlzTVCore"])
    ],
    targets: [
        .target(name: "GlzTVCore"),
        .testTarget(name: "GlzTVCoreTests", dependencies: ["GlzTVCore"])
    ]
)
