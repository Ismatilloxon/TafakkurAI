import UIKit
import SwiftUI
import Shared

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Self.Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

struct ContentView: View {
    @Environment(\.scenePhase) private var scenePhase
    var body: some View {
        ComposeView()
            .ignoresSafeArea()
            .task { NativeSurfaceCoordinator.shared.refresh() }
            .onOpenURL { NativeSurfaceCoordinator.shared.open($0) }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active { NativeSurfaceCoordinator.shared.refresh() }
            }
    }
}