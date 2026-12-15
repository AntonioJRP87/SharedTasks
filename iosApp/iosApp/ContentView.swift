import UIKit
import SwiftUI
import Shared

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Self.Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

#if GALLERY
struct GalleryView: UIViewControllerRepresentable {
    func makeUIViewController(context: Self.Context) -> UIViewController {
        GalleryViewControllerKt.GalleryViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}
#endif

struct ContentView: View {
    var body: some View {
        #if GALLERY
        // Dev builds only: launch with the argument -gallery to see the component gallery
        if CommandLine.arguments.contains("-gallery") {
            GalleryView()
                .ignoresSafeArea()
        } else {
            ComposeView()
                .ignoresSafeArea()
        }
        #else
        ComposeView()
            .ignoresSafeArea()
        #endif
    }
}
