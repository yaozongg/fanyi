import Foundation

/// 可选的云端路线：一个 Azure AI 服务密钥同时用于识别、翻译、朗读。
enum Azure {
    static func wav(_ pcm: Data) -> Data {
        var d = Data()
        func s(_ x: String) { d += Data(x.utf8) }
        func n<T: FixedWidthInteger>(_ x: T) { withUnsafeBytes(of: x.littleEndian) { d.append(contentsOf: $0) } }
        s("RIFF"); n(UInt32(36 + pcm.count)); s("WAVEfmt "); n(UInt32(16)); n(UInt16(1)); n(UInt16(1))
        n(UInt32(Mic.rate)); n(UInt32(Mic.rate * 2)); n(UInt16(2)); n(UInt16(16)); s("data"); n(UInt32(pcm.count))
        return d + pcm
    }

    /// 返回文字和识别到的语种。传多个语种时由服务自动判断。
    static func hear(_ c: Config, _ pcm: Data, _ tags: [String]) async throws -> (String, String) {
        struct R: Decodable { struct A: Decodable { let text: String }; struct P: Decodable { let locale: String? }; let combinedPhrases: [A]?; let phrases: [P]? }
        let edge = "----fanyi\(UInt64.random(in: 0 ... .max))", def = String(data: try JSONEncoder().encode(["locales": tags]), encoding: .utf8)!
        var b = Data("--\(edge)\r\nContent-Disposition: form-data; name=\"definition\"\r\nContent-Type: application/json\r\n\r\n\(def)\r\n--\(edge)\r\nContent-Disposition: form-data; name=\"audio\"; filename=\"a.wav\"\r\nContent-Type: audio/wav\r\n\r\n".utf8)
        b += wav(pcm); b += Data("\r\n--\(edge)--\r\n".utf8)
        let r = try JSONDecoder().decode(R.self, from: await post(c, "https://\(c.region).api.cognitive.microsoft.com/speechtotext/transcriptions:transcribe?api-version=2025-10-15", "multipart/form-data; boundary=\(edge)", b))
        return (r.combinedPhrases?.first?.text ?? "", r.phrases?.first?.locale ?? "")
    }

    static func translate(_ c: Config, _ text: String, from: String, to: String) async throws -> String {
        struct R: Decodable { struct T: Decodable { let text: String }; let translations: [T] }
        let d = try await post(c, "https://api.cognitive.microsofttranslator.com/translate?api-version=3.0&from=\(from)&to=\(to)", "application/json; charset=UTF-8", JSONEncoder().encode([["Text": text]]))
        guard let s = try JSONDecoder().decode([R].self, from: d).first?.translations.first?.text else { throw Problem("云端服务出错") }
        return s
    }

    static func speak(_ c: Config, _ text: String, _ voice: String) async throws -> Data {
        let safe = text.replacingOccurrences(of: "&", with: "&amp;").replacingOccurrences(of: "<", with: "&lt;").replacingOccurrences(of: ">", with: "&gt;")
        return try await post(c, "https://\(c.region).tts.speech.microsoft.com/cognitiveservices/v1", "application/ssml+xml",
            Data("<speak version='1.0' xml:lang='\(voice.prefix(5))'><voice name='\(voice)'>\(safe)</voice></speak>".utf8), "audio-24khz-48kbitrate-mono-mp3")
    }

    private static func post(_ c: Config, _ url: String, _ type: String, _ body: Data, _ output: String? = nil) async throws -> Data {
        guard let u = URL(string: url) else { throw Problem("云端密钥或区域不正确") }
        var q = URLRequest(url: u, timeoutInterval: 30)
        q.httpMethod = "POST"; q.httpBody = body
        q.setValue(type, forHTTPHeaderField: "Content-Type")
        q.setValue(c.key, forHTTPHeaderField: "Ocp-Apim-Subscription-Key")
        q.setValue(c.region, forHTTPHeaderField: "Ocp-Apim-Subscription-Region")
        q.setValue("fanyi", forHTTPHeaderField: "User-Agent")
        if let output { q.setValue(output, forHTTPHeaderField: "X-Microsoft-OutputFormat") }
        let (d, r) = try await URLSession.shared.data(for: q)
        switch (r as? HTTPURLResponse)?.statusCode ?? 0 {
        case 200..<300: return d
        case 401, 403: throw Problem("云端密钥或区域不正确")
        case 429: throw Problem("云端额度用完或请求太快")
        case let n: throw Problem("云端服务出错（\(n)）")
        }
    }
}
