import Foundation

/// Liest Version und Buildnummer aus dem Bundle (gesetzt über Config/App.xcconfig bzw. CI).
enum AppInfo {
    static var version: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?"
    }

    static var build: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "?"
    }

    static var versionLabel: String { "Version \(version) (\(build))" }
}

/// Tage bis zum Prüfungstermin. Bewusst als reine Funktion, damit sie testbar ist.
enum ExamCountdown {
    static func daysRemaining(from today: Date, to exam: Date, calendar: Calendar = .current) -> Int {
        let start = calendar.startOfDay(for: today)
        let end = calendar.startOfDay(for: exam)
        return max(0, calendar.dateComponents([.day], from: start, to: end).day ?? 0)
    }
}
