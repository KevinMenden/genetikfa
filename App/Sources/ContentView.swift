import SwiftUI

struct ContentView: View {
    var body: some View {
        NavigationSplitView {
            List {
                Section("Lernen") {
                    Label("Buch", systemImage: "book")
                    Label("Notizen", systemImage: "pencil.and.scribble")
                    Label("Karteikarten", systemImage: "rectangle.on.rectangle.angled")
                }
                Section("Üben") {
                    Label("Fälle", systemImage: "person.2.wave.2")
                    Label("Prüfungssimulator", systemImage: "waveform")
                }
            }
            .navigationTitle("GenetikFA")
        } detail: {
            WelcomeView()
        }
    }
}

struct WelcomeView: View {
    var body: some View {
        VStack(spacing: 20) {
            Image(systemName: "allergens")
                .font(.system(size: 72, weight: .light))
                .foregroundStyle(.tint)
                .symbolEffect(.pulse)
            Text("Facharzt Humangenetik")
                .font(.largeTitle.weight(.semibold))
            Text("Die App läuft. Bald gibt es hier Buch, Notizen und Karteikarten.")
                .font(.title3)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
            Text(AppInfo.versionLabel)
                .font(.footnote.monospaced())
                .foregroundStyle(.tertiary)
                .accessibilityIdentifier("versionLabel")
        }
        .padding(40)
        .frame(maxWidth: 600)
    }
}

#Preview {
    ContentView()
}
