import Foundation
import ObjectiveC

/// Språkval i appen. Tom kod betyder telefonens språk.
/// Bundle.main byts mot en underklass som slår upp texterna i det valda språkets .lproj,
/// så att både Text("nyckel") och String(localized:) följer valet utan omstart.
enum AppLanguage {
    static let all: [(code: String, name: String)] = [
        ("sv", "Svenska"), ("en", "English"), ("nb", "Norsk bokmål"), ("nn", "Norsk nynorsk"),
        ("da", "Dansk"), ("is", "Íslenska"), ("fi", "Suomi"), ("de", "Deutsch"),
        ("fr", "Français"), ("it", "Italiano"), ("es", "Español"), ("pt", "Português"),
        ("nl", "Nederlands"), ("pl", "Polski"), ("cs", "Čeština"), ("hu", "Magyar"),
        ("uk", "Українська"), ("tr", "Türkçe"),
    ]

    static var code: String {
        get { UserDefaults.standard.string(forKey: "lang") ?? "" }
        set { UserDefaults.standard.set(newValue, forKey: "lang"); apply() }
    }

    /// Språket för datum och siffror (telefonens om inget är valt).
    static var locale: Locale { code.isEmpty ? .current : Locale(identifier: code) }

    fileprivate static var bundle: Bundle?

    static func apply() {
        if object_getClass(Bundle.main) != ChosenLanguageBundle.self {
            object_setClass(Bundle.main, ChosenLanguageBundle.self)
        }
        bundle = code.isEmpty ? nil : Bundle.main.path(forResource: code, ofType: "lproj").flatMap(Bundle.init(path:))
    }
}

private final class ChosenLanguageBundle: Bundle {
    override func localizedString(forKey key: String, value: String?, table tableName: String?) -> String {
        if let b = AppLanguage.bundle { return b.localizedString(forKey: key, value: value, table: tableName) }
        return super.localizedString(forKey: key, value: value, table: tableName)
    }
}
