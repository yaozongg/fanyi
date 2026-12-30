import Foundation

/// 常用句表（shared/phrases.txt）。说中了直接给准确译文，没说中就替换引擎容易译错的词。与安卓版 Phrases.java 相同，这里只用中英两栏。
struct Phrases {
    private var book: [String: [String: [String]]] = ["zh": [:], "en": [:]]
    private var swaps: [String: [(String, String)]] = [:]

    static let shared = Phrases(Bundle.main.url(forResource: "phrases", withExtension: "txt").flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? "")

    init(_ text: String) {
        for l in text.components(separatedBy: "\n") where !l.isEmpty && !l.hasPrefix("#") {
            if l.dropFirst(2).hasPrefix("> ") {
                let p = l.dropFirst(4).components(separatedBy: " = ")
                swaps[String(l.prefix(2)), default: []].append((p[0], p[1])); continue
            }
            let cols = l.components(separatedBy: "|").prefix(2).map { $0.components(separatedBy: "/").map { $0.trimmingCharacters(in: .whitespaces) } }
            for (i, lang) in ["zh", "en"].enumerated() { for s in cols[i] {
                let k = Self.key(s, lang)
                if book[lang]![k] == nil { book[lang]![k] = cols.map { $0[0] } }
            } }
        }
    }

    private static func sub(_ s: String, _ pattern: String, _ to: String) -> String { s.replacingOccurrences(of: pattern, with: to, options: .regularExpression) }

    /// 去掉标点、空格和客套开头结尾，便于匹配。
    static func key(_ s: String, _ lang: String) -> String {
        var k = sub(s.lowercased(), "[\\p{P}\\p{S}\\s]+", lang == "zh" ? "" : " ").trimmingCharacters(in: .whitespaces)
        let cut: String
        if lang == "zh" { k = k.replacingOccurrences(of: "您", with: "你"); cut = sub(sub(k, "^请问(一下)?", ""), "[啊呀呢哦]+$", "") }
        else { k = sub(k, "(?<=\\w) (s|m|re|ll|d|t|ve)\\b", "$1"); cut = sub(k, " please$", "") }
        return cut.isEmpty ? k : cut
    }

    /// 表里有这句，而且不是一两个字的短词（短词容易听混）。
    func knows(_ text: String, _ lang: String) -> Bool { Judge.size(text) >= 2.9 && book[lang]?[Self.key(text, lang)] != nil }

    /// 整句或每个分句都在表里才算说中，否则返回 nil。
    func find(_ text: String, _ from: String, _ to: String) -> String? {
        let col = to == "zh" ? 0 : 1
        guard let m = book[from] else { return nil }
        if let h = m[Self.key(text, from)] { return h[col] }
        var parts = text.components(separatedBy: CharacterSet(charactersIn: "，。？！,.?!;；")).map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        if parts.count == 1, let hi = ["你好", "您好", "hello ", "hi ", "excuse me "].first(where: { parts[0].lowercased().hasPrefix($0) && parts[0].count > $0.count }) {
            parts = [hi, String(parts[0].dropFirst(hi.count))] // 有的识别结果没有标点：你好请问洗手间在哪里
        }
        guard parts.count > 1 else { return nil }
        var o: [String] = []
        for p in parts {
            guard let t = m[Self.key(p, from)]?[col] else { return nil }
            o.append("？！?!".contains(t.last!) ? t : t + (to == "zh" ? "。" : "."))
        }
        return o.joined(separator: to == "zh" ? "" : " ")
    }

    func prepare(_ text: String, _ from: String) -> String {
        (swaps[from] ?? []).reduce(text) { Self.sub($0, (from == "zh" ? "" : "(?i)") + $1.0, $1.1) }
    }
}
