import AVFoundation

/// 录一句话，停顿约 1.1 秒自动断句，得到 16 kHz 单声道 PCM。
final class Mic {
    static let rate = 16000
    private let engine = AVAudioEngine()
    private let lock = NSLock()
    private var ended: ((Bool) -> Void)?

    func finish() { end(true) }
    func cancel() { end(false) }
    private func end(_ keep: Bool) { lock.lock(); let e = ended; ended = nil; lock.unlock(); e?(keep) }

    /// 没有听到人声或被取消时返回 nil。level 是 0 到 1；pause 在刚停顿时给出目前的录音。都在音频线程回调。
    /// 返回的 Bool 表示停顿之后没有再说话，pause 给的那段就是完整的一句。
    func record(level: @escaping (Float) -> Void, pause: @escaping (Data) -> Void) async throws -> (Data, Bool)? {
        let input = engine.inputNode, from = input.outputFormat(forBus: 0)
        guard from.sampleRate > 0, from.channelCount > 0 else { throw Problem("麦克风被占用") }
        let to = AVAudioFormat(commonFormat: .pcmFormatInt16, sampleRate: Double(Self.rate), channels: 1, interleaved: true)!
        guard let conv = AVAudioConverter(from: from, to: to) else { throw Problem("录音失败") }
        let cut = Endpoint(); cut.pause = pause
        defer { input.removeTap(onBus: 0); engine.stop() }
        let keep: Bool = try await withCheckedThrowingContinuation { c in
            lock.lock(); ended = { c.resume(returning: $0) }; lock.unlock()
            input.installTap(onBus: 0, bufferSize: 4096, format: from) { [weak self] b, _ in
                guard let o = AVAudioPCMBuffer(pcmFormat: to, frameCapacity: AVAudioFrameCount(Double(b.frameLength) * to.sampleRate / from.sampleRate) + 32) else { return }
                var given = false
                conv.convert(to: o, error: nil) { _, s in
                    if given { s.pointee = .noDataNow; return nil }
                    given = true; s.pointee = .haveData; return b
                }
                let n = Int(o.frameLength)
                guard n > 0, let p = o.int16ChannelData?[0] else { return }
                if cut.add(UnsafeBufferPointer(start: p, count: n), level) { self?.end(true) }
            }
            do { engine.prepare(); try engine.start() }
            catch { lock.lock(); let e = ended; ended = nil; lock.unlock(); if e != nil { c.resume(throwing: Problem("麦克风被占用")) } }
        }
        return keep ? cut.result.map { ($0, cut.settled) } : nil
    }
}

/// 按音量断句。每 0.1 秒看一次，门槛跟着最近 3 秒里最安静的时候走，嘈杂环境也能断开。
final class Endpoint {
    private let chunk = Mic.rate / 10
    private var pcm: [Int16] = [], pending: [Int16] = []
    private var recent = [Float](repeating: 100, count: 10)
    private var loud = 0, quiet = 0, count = 0, speech = false, done = false
    private let lock = NSLock()
    var pause: ((Data) -> Void)?
    private(set) var settled = false

    var result: Data? { lock.lock(); defer { lock.unlock() }; return speech ? (pcm + pending).withUnsafeBufferPointer { Data(buffer: $0) } : nil }

    /// 返回 true 表示这句话结束了，或一直没人说话。
    func add(_ s: UnsafeBufferPointer<Int16>, _ level: (Float) -> Void) -> Bool {
        lock.lock(); defer { lock.unlock() }
        if done { return false }
        pending += s
        while pending.count >= chunk && !done {
            let c = pending.prefix(chunk); pending.removeFirst(chunk)
            let rms = (c.reduce(Float(0)) { $0 + Float($1) * Float($1) } / Float(chunk)).squareRoot()
            level(min(1, rms / 4000))
            recent.append(rms); if recent.count > 30 { recent.removeFirst() }
            let voiced = rms > max(300, recent.min()! * 3)
            loud = voiced ? loud + 1 : 0; quiet = voiced ? 0 : quiet + 1; count += 1
            if loud >= 2 { speech = true }
            pcm += c
            if voiced { settled = false }
            if speech && quiet == 5 { settled = true; pause?(pcm.withUnsafeBufferPointer { Data(buffer: $0) }) }
            if !speech && pcm.count > Mic.rate { pcm.removeFirst(pcm.count - Mic.rate / 2) } // 开口前只保留最近半秒
            done = speech ? quiet >= 11 || count >= 550 : count >= 100
        }
        return done
    }
}
