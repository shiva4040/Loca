// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "LocaApp",
    platforms: [.iOS(.v16)],
    products: [
        .library(name: "LocaApp", targets: ["LocaApp"]),
    ],
    targets: [
        .target(
            name: "LocaApp",
            path: "Sources/LocaApp"
        )
    ]
)
