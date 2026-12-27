// swift-tools-version:6.0
import PackageDescription

let package = Package(
    name: "GenetikCore",
    platforms: [.iOS(.v18), .macOS(.v14)],
    products: [
        .library(name: "GenetikCore", targets: ["GenetikCore"]),
    ],
    dependencies: [
        .package(url: "https://github.com/weichsel/ZIPFoundation.git", from: "0.9.19"),
    ],
    targets: [
        .target(name: "GenetikCore", dependencies: ["ZIPFoundation"]),
        .testTarget(name: "GenetikCoreTests", dependencies: ["GenetikCore", "ZIPFoundation"]),
    ]
)
