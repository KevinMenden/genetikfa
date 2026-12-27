import SwiftData
import SwiftUI
import UniformTypeIdentifiers

struct LibraryView: View {
    @Environment(AppRouter.self) private var router
    @Environment(\.modelContext) private var context
    @Query(sort: \Book.addedAt) private var books: [Book]
    @State private var importing = false
    @State private var message: String?
    @State private var bookToDelete: Book?

    var body: some View {
        @Bindable var router = router
        NavigationStack(path: $router.libraryPath) {
            Group {
                if books.isEmpty {
                    emptyState
                } else {
                    ScrollView {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 160, maximum: 220), spacing: 24)], spacing: 28) {
                            ForEach(books) { book in
                                NavigationLink(value: ReaderRoute(bookID: book.id)) {
                                    BookTile(book: book)
                                }
                                .buttonStyle(.plain)
                                .contextMenu {
                                    Button("Entfernen", systemImage: "trash", role: .destructive) { bookToDelete = book }
                                }
                            }
                        }
                        .padding(24)
                    }
                }
            }
            .navigationTitle("Bibliothek")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button("EPUB importieren …", systemImage: "square.and.arrow.down") { importing = true }
                        Button("Beispielbuch hinzufügen", systemImage: "text.book.closed") { addDemo() }
                    } label: {
                        Label("Hinzufügen", systemImage: "plus")
                    }
                }
            }
            .navigationDestination(for: ReaderRoute.self) { route in
                if let book = books.first(where: { $0.id == route.bookID }) {
                    ReaderView(book: book, initialHighlightID: route.highlightID, initialHref: route.href)
                } else {
                    ContentUnavailableView("Buch nicht gefunden", systemImage: "book.closed",
                                           description: Text("Bitte das Buch erneut importieren. Markierungen und Notizen bleiben erhalten."))
                }
            }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.epub, .zip, .folder]) { result in
                handleImport(result)
            }
            .alert("Bibliothek", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(message ?? "")
            }
            .confirmationDialog("Buch entfernen?", isPresented: Binding(get: { bookToDelete != nil }, set: { if !$0 { bookToDelete = nil } }),
                                titleVisibility: .visible) {
                Button("Entfernen", role: .destructive) {
                    if let b = bookToDelete { try? BookStore.delete(b, in: context) }
                    bookToDelete = nil
                }
            } message: {
                Text("Die Buchdatei wird vom Gerät gelöscht. Markierungen, Notizen und Karten bleiben erhalten und erscheinen wieder, wenn du das Buch erneut importierst.")
            }
        }
    }

    private var emptyState: some View {
        ContentUnavailableView {
            Label("Noch kein Buch", systemImage: "books.vertical")
        } description: {
            Text("Importiere das Lehrbuch als DRM-freies EPUB aus der Dateien-App. Das Buch bleibt nur auf diesem Gerät.")
        } actions: {
            Button("EPUB importieren") { importing = true }
                .buttonStyle(.borderedProminent)
            Button("Beispielbuch ausprobieren") { addDemo() }
        }
    }

    private func addDemo() {
        do { try BookStore.addDemoBook(into: context) } catch { message = error.localizedDescription }
    }

    private func handleImport(_ result: Result<URL, Error>) {
        switch result {
        case .failure(let error):
            message = error.localizedDescription
        case .success(let url):
            do {
                switch try BookStore.importEPUB(from: url, into: context) {
                case .added(let book):
                    router.libraryPath = [ReaderRoute(bookID: book.id)]
                case .alreadyPresent(let book):
                    message = "„\(book.title)“ ist bereits in der Bibliothek."
                }
            } catch {
                message = error.localizedDescription
            }
        }
    }
}

struct BookTile: View {
    let book: Book

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            cover
                .aspectRatio(2 / 3, contentMode: .fit)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .shadow(color: .black.opacity(0.18), radius: 8, y: 4)
            Text(book.title)
                .font(.subheadline.weight(.semibold))
                .lineLimit(2)
            if let author = book.author {
                Text(author).font(.caption).foregroundStyle(.secondary).lineLimit(1)
            }
        }
    }

    @ViewBuilder private var cover: some View {
        if let url = book.coverURL, let image = UIImage(contentsOfFile: url.path) {
            Image(uiImage: image).resizable().scaledToFill()
        } else {
            ZStack {
                LinearGradient(colors: [Color(red: 0.10, green: 0.30, blue: 0.45), Color(red: 0.20, green: 0.45, blue: 0.65)],
                               startPoint: .topLeading, endPoint: .bottomTrailing)
                VStack(spacing: 12) {
                    Image(systemName: "allergens").font(.system(size: 40, weight: .light))
                    Text(book.title)
                        .font(.system(.headline, design: .serif))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 12)
                }
                .foregroundStyle(.white)
            }
        }
    }
}
