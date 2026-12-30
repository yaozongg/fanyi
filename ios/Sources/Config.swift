import Foundation

/// 用户选项。只做标准普通话和英文互译。
struct Config: Codable, Equatable {
    static let chinese = "zh-CN", english = "en-US"
    enum Direction: Int, Codable, CaseIterable { case auto, toChinese, toEnglish }

    var direction = Direction.auto
    var male = false, cloud = false
    var key = "", region = ""

    func azureVoice(_ toChinese: Bool) -> String {
        toChinese ? (male ? "zh-CN-YunxiNeural" : "zh-CN-XiaoxiaoNeural") : (male ? "en-US-GuyNeural" : "en-US-JennyNeural")
    }

    static func load() -> Config {
        guard let d = UserDefaults.standard.data(forKey: "config") else { return Config() }
        return (try? JSONDecoder().decode(Config.self, from: d)) ?? Config()
    }
    func save() { UserDefaults.standard.set(try? JSONEncoder().encode(self), forKey: "config") }
}

/// 给用户看的错误，内容是中文，英文从 Labels 里查。
struct Problem: Error { let text: String; init(_ t: String) { text = t } }

extension String {
    var simplified: String { applyingTransform(StringTransform("Hant-Hans"), reverse: false) ?? self }
}
