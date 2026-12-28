import Foundation
import GenetikCore
import Security

/// API-Schlüssel nur im Schlüsselbund, nie im Code, in Exporten oder Sicherungen.
enum Keychain {
    private static let service = "de.kevinmenden.genetikfa.openrouter"
    private static let account = "api-key"

    static func read() -> String? {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                kSecAttrAccount as String: account, kSecReturnData as String: true,
                                kSecMatchLimit as String: kSecMatchLimitOne]
        var item: CFTypeRef?
        guard SecItemCopyMatching(q as CFDictionary, &item) == errSecSuccess, let data = item as? Data else { return nil }
        let key = String(decoding: data, as: UTF8.self)
        return key.isEmpty ? nil : key
    }

    @discardableResult
    static func save(_ key: String) -> Bool {
        delete()
        let trimmed = key.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return true }
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                kSecAttrAccount as String: account, kSecValueData as String: Data(trimmed.utf8),
                                kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        return SecItemAdd(q as CFDictionary, nil) == errSecSuccess
    }

    static func delete() {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                kSecAttrAccount as String: account]
        SecItemDelete(q as CFDictionary)
    }
}

enum AISettings {
    static let defaultModel = "anthropic/claude-sonnet-4.6"
    /// Vorschläge; jedes andere OpenRouter-Modell mit „structured outputs“ geht auch
    static let suggestedModels = ["mistralai/mistral-5-flash", "anthropic/claude-sonnet-4.6", "anthropic/claude-sonnet-5"]
    static let defaultMonthlyLimit = 5.0

    static var model: String {
        let m = UserDefaults.standard.string(forKey: SettingsKeys.aiModel)?.trimmingCharacters(in: .whitespaces) ?? ""
        return m.isEmpty ? defaultModel : m
    }

    static var monthlyLimit: Double {
        let v = UserDefaults.standard.double(forKey: SettingsKeys.aiMonthlyLimit)
        return v > 0 ? v : defaultMonthlyLimit
    }

    static var ledger: SpendingLedger {
        get {
            let data = UserDefaults.standard.data(forKey: SettingsKeys.aiLedger) ?? Data()
            return ((try? JSONDecoder().decode(SpendingLedger.self, from: data)) ?? SpendingLedger()).current(at: .now)
        }
        set { UserDefaults.standard.set(try? JSONEncoder().encode(newValue), forKey: SettingsKeys.aiLedger) }
    }

    static func formatUSD(_ v: Double) -> String {
        v.formatted(.currency(code: "USD").precision(.fractionLength(v < 1 ? 3 : 2)))
    }
}

/// Fragt OpenRouter nach einer Visualisierung. Ein Korrekturversuch, wenn die App Fehler findet.
enum AIService {
    struct Result {
        var spec: VisualSpec
        var problems: [String]
        var cost: Double
        /// Hinweis, wenn gelockert werden musste
        var note: String?
    }

    static func generate(topic rawTopic: String, kind: VisualGeneration.Kind) async throws -> Result {
        let topic = try VisualGeneration.checkTopic(rawTopic)
        guard let key = Keychain.read() else { throw VisualGeneration.GenerationError.noKey }
        guard AISettings.ledger.total < AISettings.monthlyLimit else { throw VisualGeneration.GenerationError.budgetExceeded }
        let model = AISettings.model

        var messages = VisualGeneration.messages(topic: topic, kind: kind)
        var totalCost = 0.0
        var last: (VisualSpec, [String])?
        var routing = VisualGeneration.Routing.strict
        var attempt = 0
        while attempt < 2 {
            let reply: VisualGeneration.Reply
            do {
                reply = try await send(model: model, key: key, messages: messages, routing: routing)
            } catch where VisualGeneration.isNoEndpoint(error) {
                // Kein Anbieter für diese Vorgaben: lockern und gleich noch einmal
                guard let next = VisualGeneration.Routing(rawValue: routing.rawValue + 1) else { throw error }
                routing = next
                continue
            }
            attempt += 1
            totalCost += reply.cost ?? 0
            AISettings.ledger = AISettings.ledger.adding(reply.cost, at: .now)

            do {
                let parsed = try VisualGeneration.parseSpec(reply.content, model: reply.model ?? model, date: .now)
                last = parsed
                if parsed.1.isEmpty || attempt == 2 { break }
                messages = VisualGeneration.messages(topic: topic, kind: kind, previous: (reply.content, parsed.1))
            } catch {
                if attempt == 2 { throw error }
                messages = VisualGeneration.messages(topic: topic, kind: kind,
                                                     previous: (reply.content, [error.localizedDescription]))
            }
        }
        guard let last else { throw VisualGeneration.GenerationError.noContent }
        return Result(spec: last.0, problems: last.1, cost: totalCost, note: routing.note)
    }

    private static func send(model: String, key: String, messages: [VisualGeneration.Message],
                             routing: VisualGeneration.Routing) async throws -> VisualGeneration.Reply {
        let body = try VisualGeneration.requestBody(model: model, messages: messages, routing: routing)
        var request = VisualGeneration.request(apiKey: key, body: body)
        request.httpBody = body
        let (data, response) = try await URLSession.shared.data(for: request)
        return try VisualGeneration.parseReply(status: (response as? HTTPURLResponse)?.statusCode ?? 0, data: data)
    }
}
