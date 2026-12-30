import AVFoundation
import Speech

/// 苹果语音识别：识别一段录好的话。优先离线，不行再联网。
enum Hear {
    static func allowed() async -> Bool {
        let s = await withCheckedContinuation { c in SFSpeechRecognizer.requestAuthorization { c.resume(returning: $0) } }
        let m = await withCheckedContinuation { c in AVAudioSession.sharedInstance().requestRecordPermission { c.resume(returning: $0) } }
        return s == .authorized && m
    }

    static func text(_ pcm: Data, _ tag: String) async throws -> (String, Float) {
        guard let r = SFSpeechRecognizer(locale: Locale(identifier: tag)) else { throw Problem("iPhone 不支持识别这种语言，可在设置里改用云端") }
        if r.supportsOnDeviceRecognition, let a = try? await run(r, pcm, true) { return a }
        try Task.checkCancellation()
        do { return try await run(r, pcm, false) }
        catch let p as Problem { throw p }
        catch { return try await run(r, pcm, false) } // 偶发错误用同一段录音再试一次
    }

    private static func run(_ r: SFSpeechRecognizer, _ pcm: Data, _ offline: Bool) async throws -> (String, Float) {
        let q = SFSpeechAudioBufferRecognitionRequest()
        q.requiresOnDeviceRecognition = offline
        q.shouldReportPartialResults = true
        q.addsPunctuation = true
        q.taskHint = .dictation
        let f = AVAudioFormat(commonFormat: .pcmFormatInt16, sampleRate: Double(Mic.rate), channels: 1, interleaved: true)!
        let n = pcm.count / 2, b = AVAudioPCMBuffer(pcmFormat: f, frameCapacity: AVAudioFrameCount(n + Mic.rate / 2))!
        // 末尾补半秒静音，免得最后一个字被截掉
        b.frameLength = b.frameCapacity
        memset(b.int16ChannelData![0], 0, Int(b.frameLength) * 2)
        pcm.withUnsafeBytes { _ = memcpy(b.int16ChannelData![0], $0.baseAddress!, n * 2) }
        q.append(b); q.endAudio()

        var task: SFSpeechRecognitionTask?
        return try await withTaskCancellationHandler { try await withCheckedThrowingContinuation { c in
            var last = "", over = false
            func end(_ x: Result<(String, Float), Error>) { DispatchQueue.main.async { if !over { over = true; task?.cancel(); c.resume(with: x) } } }
            task = r.recognitionTask(with: q) { res, err in
                if let t = res?.bestTranscription {
                    if !t.formattedString.isEmpty { last = t.formattedString }
                    if res!.isFinal {
                        let total = t.segments.reduce(0) { $0 + $1.substring.count }
                        let sum = t.segments.reduce(Float(0)) { $0 + $1.confidence * Float($1.substring.count) }
                        end(.success((last, total == 0 ? 0 : sum / Float(total))))
                    }
                } else if let e = err as NSError? {
                    if !last.isEmpty { end(.success((last, 0))) }
                    else if e.domain == "kAFAssistantErrorDomain" && [203, 1110].contains(e.code) { end(.success(("", 0))) } // 没听到话
                    else if e.localizedDescription.contains("Siri") || e.localizedDescription.contains("听写") || e.localizedDescription.contains("Dictation") {
                        end(.failure(Problem("请在系统设置里打开 Siri 或键盘听写")))
                    } else { NSLog("fanyi hear %@", e); end(.failure(e)) }
                }
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 8) { // 断网时可能迟迟不返回
                end(last.isEmpty ? .failure(Problem("语音识别连接失败，请检查网络")) : .success((last, 0)))
            }
        } } onCancel: { DispatchQueue.main.async { task?.cancel() } }
    }
}
