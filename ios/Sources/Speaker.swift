import AVFoundation

/// 朗读：iPhone 自带声音，或播放云端返回的 mp3。只在主线程调用。
final class Speaker: NSObject, AVSpeechSynthesizerDelegate, AVAudioPlayerDelegate {
    private let synth = AVSpeechSynthesizer()
    private var player: AVAudioPlayer?
    private var done: CheckedContinuation<Void, Never>?

    override init() { super.init(); synth.delegate = self }

    /// 按性别选声音。没有男声时返回女声，并要求降调。
    static func pick(_ tag: String, male: Bool) -> (AVSpeechSynthesisVoice?, Float) {
        let all = AVSpeechSynthesisVoice.speechVoices()
            .filter { $0.language == tag && !$0.identifier.contains("eloquence") && !$0.identifier.contains("speech.synthesis") }
            .sorted { ($0.quality.rawValue, $0.identifier.contains("siri") ? 1 : 0) > ($1.quality.rawValue, $1.identifier.contains("siri") ? 1 : 0) }
        if male { return all.first { $0.gender == .male }.map { ($0, 1) } ?? (all.first ?? AVSpeechSynthesisVoice(language: tag), 0.72) }
        return (all.first { $0.gender == .female } ?? all.first ?? AVSpeechSynthesisVoice(language: tag), 1)
    }

    func speak(_ text: String, _ tag: String, male: Bool) async throws {
        stop()
        let (v, pitch) = Self.pick(tag, male: male)
        #if TESTS
        print("VOICE \(v?.name ?? "无") gender=\(v?.gender.rawValue ?? 0) pitch=\(pitch)")
        #endif
        guard let v else { throw Problem("朗读失败") }
        let u = AVSpeechUtterance(string: text)
        u.voice = v; u.pitchMultiplier = pitch
        await withCheckedContinuation { done = $0; synth.speak(u) }
    }

    func play(_ mp3: Data) async throws {
        stop()
        guard let p = try? AVAudioPlayer(data: mp3) else { throw Problem("播放失败") }
        player = p; p.delegate = self
        await withCheckedContinuation { c in done = c; if !p.play() { end() } }
    }

    func stop() { synth.stopSpeaking(at: .immediate); player?.stop(); player = nil; end() }
    private func end() { let d = done; done = nil; d?.resume() }

    private var current: AVSpeechUtterance?
    func speechSynthesizer(_ s: AVSpeechSynthesizer, didStart u: AVSpeechUtterance) { DispatchQueue.main.async { self.current = u } }
    func speechSynthesizer(_ s: AVSpeechSynthesizer, didFinish u: AVSpeechUtterance) { DispatchQueue.main.async { if u === self.current { self.end() } } }
    func audioPlayerDidFinishPlaying(_ p: AVAudioPlayer, successfully ok: Bool) { DispatchQueue.main.async { if p === self.player { self.end() } } }
}
