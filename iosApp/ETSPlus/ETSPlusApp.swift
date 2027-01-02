import SwiftUI
import Shared
import WidgetKit

@main
struct ETSPlusApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate
    @Environment(\.scenePhase) private var phase
    @StateObject private var bars = Bars()

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
                .preferredColorScheme(bars.light ? .light : .dark)

                .onOpenURL { url in IosDocumentPickerKt.openShared(url: url) }
        }
        .onChange(of: phase) { now in
            if now == .background { IosWidgetsKt.writeWidgets() }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosAppKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        IosWidgetsKt.onWidgetsWritten { WidgetCenter.shared.reloadAllTimelines() }
        IosBackgroundKt.registerBackgroundRefresh()
        return true
    }
}

final class Bars: ObservableObject {
    @Published var light = true

    init() {
        IosBars.shared.listener = { [weak self] light in
            DispatchQueue.main.async { self?.light = light.boolValue }
        }
    }
}
