import SwiftData
import SwiftUI

@main
struct GenetikFAApp: App {
    @State private var router = AppRouter()
    @Environment(\.scenePhase) private var scenePhase
    private let store = Store.open()

    var body: some Scene {
        WindowGroup {
            switch store {
            case .ready(let container):
                RootView()
                    .environment(router)
                    .modelContainer(container)
                    .task {
                        await LaunchOptions.apply(router: router, context: container.mainContext)
                        BackupService.backUpIfNeeded(context: container.mainContext)
                    }
                    .onChange(of: scenePhase) {
                        if scenePhase == .background { BackupService.backUpIfNeeded(context: container.mainContext, force: true) }
                    }
            case .failed(let message):
                StoreErrorView(message: message)
            }
        }
    }
}

/// Öffnet die Datenbank. Schlägt das fehl, wird NICHTS gelöscht: Die App zeigt einen Hinweis,
/// die Datei bleibt erhalten und automatische Sicherungen liegen im Dateien-App-Ordner.
enum Store {
    case ready(ModelContainer)
    case failed(String)

    static func open() -> Store {
        let config = ModelConfiguration(isStoredInMemoryOnly: LaunchOptions.inMemoryStore)
        do {
            let container = try ModelContainer(for: Schema(versionedSchema: CurrentSchema.self),
                                               migrationPlan: AppMigrationPlan.self,
                                               configurations: config)
            return .ready(container)
        } catch {
            print("[Store] Datenbank konnte nicht geöffnet werden: \(error)")
            return .failed(String(describing: error))
        }
    }
}

struct StoreErrorView: View {
    let message: String

    var body: some View {
        ContentUnavailableView {
            Label("Daten konnten nicht geladen werden", systemImage: "exclamationmark.triangle")
        } description: {
            Text("Es wurde nichts gelöscht. Bitte nicht neu installieren. Automatische Sicherungen liegen in der Dateien-App unter „Auf meinem iPad › GenetikFA › Sicherungen“. Bitte Kevin Bescheid geben.\n\n\(message)")
                .textSelection(.enabled)
        }
    }
}
