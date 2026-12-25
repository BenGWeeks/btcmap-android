import BTCMapKit
import SwiftUI

private struct MapHost: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainKt.mainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

@main
struct BTCMapApp: App {
    var body: some Scene {
        WindowGroup {
            MapHost().ignoresSafeArea()
        }
    }
}
