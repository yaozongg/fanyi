import Foundation
import MLKitCommon
import MLKitTranslate

/// 谷歌 ML Kit 离线翻译。第一次用时下载约 30 MB，之后不用联网。
final class Offline {
    private let toChinese = Translator.translator(options: TranslatorOptions(sourceLanguage: .english, targetLanguage: .chinese))
    private let toEnglish = Translator.translator(options: TranslatorOptions(sourceLanguage: .chinese, targetLanguage: .english))
    private(set) var ready = false

    func prepare() async throws {
        if ready { return }
        let e: Error? = await withCheckedContinuation { c in
            toChinese.downloadModelIfNeeded(with: ModelDownloadConditions(allowsCellularAccess: true, allowsBackgroundDownloading: false)) { c.resume(returning: $0) }
        }
        if let e { NSLog("fanyi model %@", e as NSError); throw Problem("翻译包下载失败，首次使用请先联网") }
        ready = true
    }

    func translate(_ text: String, toChinese zh: Bool) async throws -> String {
        let from = zh ? "en" : "zh"
        if let hit = Phrases.shared.find(text, from, zh ? "zh" : "en") { return hit }
        let text = Phrases.shared.prepare(text, from)
        try await prepare()
        let t = zh ? toChinese : toEnglish
        for i in 0..<4 { // 刚下载完词典可能还没就绪
            if i > 0 { try? await Task.sleep(nanoseconds: 500_000_000) }
            let s: String? = await withCheckedContinuation { c in t.translate(text) { r, _ in c.resume(returning: r) } }
            if let s, !s.isEmpty { return s }
        }
        throw Problem("翻译失败，请再说一遍")
    }
}
