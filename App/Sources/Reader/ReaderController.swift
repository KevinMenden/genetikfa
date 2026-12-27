import GenetikCore
import Observation
import WebKit

/// Steuert die WKWebView des Readers: Kapitel laden, Markierungen setzen, Auswahl melden.
@MainActor
@Observable
final class ReaderController: NSObject {
    struct Selection: Equatable {
        var quote: String
        var prefix: String
        var suffix: String
        var progression: Double
    }

    enum PendingScroll: Equatable {
        case progression(Double)
        case fragment(String)
        case highlight(UUID)
    }

    let bookRoot: URL
    @ObservationIgnored let webView: WKWebView

    private(set) var currentHref: String? = nil
    private(set) var selection: Selection? = nil
    private(set) var isLoading = false
    private(set) var progression: Double = 0

    @ObservationIgnored var onTapHighlight: ((UUID) -> Void)?
    @ObservationIgnored var onProgression: ((String, Double) -> Void)?
    @ObservationIgnored private var pendingScroll: PendingScroll?
    @ObservationIgnored private var highlightPayload: [[String: Any]] = []

    init(bookRoot: URL) {
        self.bookRoot = bookRoot
        let config = WKWebViewConfiguration()
        config.dataDetectorTypes = []
        let content = WKUserContentController()
        content.addUserScript(WKUserScript(source: ReaderScript.source, injectionTime: .atDocumentEnd, forMainFrameOnly: true))
        config.userContentController = content
        webView = WKWebView(frame: .zero, configuration: config)
        webView.isOpaque = false
        webView.backgroundColor = .systemBackground
        webView.scrollView.contentInsetAdjustmentBehavior = .automatic
        webView.allowsLinkPreview = false
        super.init()
        content.add(WeakScriptHandler(self), name: "gfa")
        webView.navigationDelegate = self
        #if DEBUG
        if #available(iOS 16.4, *) { webView.isInspectable = true }
        #endif
    }

    // MARK: Steuerung

    func load(href: String, scroll: PendingScroll? = nil) {
        let file = String(href.split(separator: "#", maxSplits: 1).first ?? "")
        var target = scroll
        if target == nil, let frag = href.split(separator: "#", maxSplits: 1).dropFirst().first {
            target = .fragment(String(frag))
        }
        if file == currentHref, !isLoading {
            if let target { perform(target) }
            return
        }
        pendingScroll = target
        currentHref = file
        selection = nil
        isLoading = true
        let url = bookRoot.appendingPathComponent(file)
        print("[Reader] lade \(url.path) (existiert: \(FileManager.default.fileExists(atPath: url.path)))")
        webView.loadFileURL(url, allowingReadAccessTo: bookRoot)
    }

    func setHighlights(_ highlights: [Highlight]) {
        highlightPayload = highlights.map {
            ["href": $0.href, "id": $0.id.uuidString, "quote": $0.quote, "prefix": $0.prefix, "suffix": $0.suffix,
             "progression": $0.progression, "color": $0.color, "note": $0.hasNote]
        }
        if !isLoading { pushHighlights() }
    }

    func scrollTo(highlight id: UUID) { perform(.highlight(id)) }

    func clearSelection() {
        selection = nil
        webView.evaluateJavaScript("window.gfa && gfa.clearSelection()")
    }

    func setZoom(_ zoom: Double) {
        webView.pageZoom = zoom
    }

    func setFont(_ css: String) {
        let literal = (try? String(data: JSONEncoder().encode(css), encoding: .utf8)) ?? "\"\""
        webView.evaluateJavaScript("window.gfa && gfa.setFont(\(literal))")
    }

    // MARK: intern

    private func pushHighlights() {
        let forChapter = highlightPayload.filter { ($0["href"] as? String) == currentHref }
        guard let data = try? JSONSerialization.data(withJSONObject: forChapter),
              let json = String(data: data, encoding: .utf8) else { return }
        webView.evaluateJavaScript("window.gfa && gfa.setHighlights(\(json))")
    }

    private func perform(_ scroll: PendingScroll) {
        switch scroll {
        case .progression(let p):
            webView.evaluateJavaScript("window.gfa && gfa.scrollToProgression(\(p))")
        case .fragment(let id):
            let literal = (try? String(data: JSONEncoder().encode(id), encoding: .utf8)) ?? "\"\""
            webView.evaluateJavaScript("window.gfa && gfa.scrollToFragment(\(literal))")
        case .highlight(let id):
            webView.evaluateJavaScript("window.gfa && gfa.scrollToHighlight('\(id.uuidString)')")
        }
    }

    fileprivate func handle(_ body: [String: Any]) {
        guard let type = body["type"] as? String else { return }
        switch type {
        case "ready":
            print("[Reader] Skript bereit")
        case "highlightsPlaced":
            print("[Reader] Markierungen gesetzt: \(body["count"] ?? 0)/\(body["total"] ?? 0)")
            if LaunchOptions.inMemoryStore {
                // Signal für das Screenshot-Skript in CI: Seite ist fertig gezeichnet
                let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
                try? Data().write(to: docs.appendingPathComponent("reader-ready"))
            }
        case "selection":
            let quote = body["quote"] as? String ?? ""
            selection = quote.isEmpty ? nil : Selection(
                quote: quote,
                prefix: body["prefix"] as? String ?? "",
                suffix: body["suffix"] as? String ?? "",
                progression: body["progression"] as? Double ?? 0)
        case "tapHighlight":
            if let s = body["id"] as? String, let id = UUID(uuidString: s) { onTapHighlight?(id) }
        case "scroll":
            let p = body["progression"] as? Double ?? 0
            progression = p
            if let href = currentHref { onProgression?(href, p) }
        default:
            break
        }
    }

    fileprivate func didFinishLoading() {
        isLoading = false
        pushHighlights()
        if let pending = pendingScroll {
            pendingScroll = nil
            // kurz warten, bis Bilder und Layout stehen
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { [weak self] in self?.perform(pending) }
        } else {
            progression = 0
        }
    }
}

extension ReaderController: WKNavigationDelegate {
    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        print("[Reader] Kapitel geladen: \(currentHref ?? "-")")
        didFinishLoading()
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        print("[Reader] Fehler beim Laden: \(error)")
        isLoading = false
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        print("[Reader] Fehler beim Öffnen: \(error)")
        isLoading = false
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        print("[Reader] WebContent-Prozess beendet, lade neu")
        if let href = currentHref {
            currentHref = nil
            load(href: href)
        }
    }

    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction) async -> WKNavigationActionPolicy {
        guard let url = navigationAction.request.url else { return .cancel }
        guard url.isFileURL else {
            // Externe Links in Safari öffnen
            if navigationAction.navigationType == .linkActivated { _ = await UIApplication.shared.open(url) }
            return .cancel
        }
        // Interne Links (Fußnoten, Querverweise) als Kapitelwechsel behandeln
        if navigationAction.navigationType == .linkActivated {
            let path = url.standardizedFileURL.path
            let root = bookRoot.standardizedFileURL.path
            if path.hasPrefix(root) {
                var rel = String(path.dropFirst(root.count))
                if rel.hasPrefix("/") { rel.removeFirst() }
                if let frag = url.fragment { rel += "#" + frag }
                load(href: rel)
                return .cancel
            }
        }
        return .allow
    }
}

/// Verhindert einen Retain-Zyklus zwischen WKUserContentController und Controller.
@MainActor
private final class WeakScriptHandler: NSObject, WKScriptMessageHandler {
    weak var target: ReaderController?
    init(_ target: ReaderController) { self.target = target }

    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any] else { return }
        target?.handle(body)
    }
}
