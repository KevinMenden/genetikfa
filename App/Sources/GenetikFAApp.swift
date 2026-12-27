import SwiftData
import SwiftUI

@main
struct GenetikFAApp: App {
    let container: ModelContainer
    @State private var router = AppRouter()

    init() {
        let inMemory = LaunchOptions.inMemoryStore
        let config = ModelConfiguration(isStoredInMemoryOnly: inMemory)
        do {
            container = try ModelContainer(for: Schema(AppSchema.models), configurations: config)
        } catch {
            fatalError("Datenbank konnte nicht geöffnet werden: \(error)")
        }
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(router)
                .task { await LaunchOptions.apply(router: router, context: container.mainContext) }
        }
        .modelContainer(container)
    }
}
