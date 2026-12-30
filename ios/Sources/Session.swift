import AVFoundation
import Speech
import SwiftUI

struct Pair: Identifiable { let id = UUID(); let original, translated: String; let toChinese: Bool }

/// 流程：听一句 → 翻译 → 朗读 → 继续听，直到再按一次。
@MainActor final class Session: ObservableObject {
    enum Phase { case idle, listening, working, speaking }

    @Published private(set) var phase = Phase.idle {
        didSet {
            #if TESTS
            if phase != oldValue { print("PHASE \(phase) on=\(on) \(message) \(pairs.last?.translated ?? "")") }
            #endif
        }
    }
    @Published private(set) var on = false   // 用户按下了开始，还没按停止
    @Published private(set) var pairs: [Pair] = []
    @Published private(set) var level: Float = 0
    @Published var message = ""
    @Published var config = Config.load() { didSet { if config != oldValue { config.save() } } }

    private let speaker = Speaker(), offline = Offline()
    private var mic: Mic?
    private var guess: Task<(String, Bool), Error>?   // 刚停顿时提前开始的识别
    private var turn = 0   // 每次开始、中止加一，用来丢弃过期的结果

    var hint: String {
        switch phase {
        case .listening: return "正在听，再按一下停止"
        case .working: return "正在翻译"
        case .speaking: return on ? "正在朗读，读完继续听" : "正在朗读"
        case .idle: return "按一下开始说话"
        }
    }

    init() { warmUp() }

    /// 提前准备翻译包，第一句话就不用等。
    private func warmUp() {
        let c = config
        if !c.cloud { Task { try? await offline.prepare() } }
    }

    func press() { if on { stop() } else { start() } }

    func start() {
        abort()
        on = true; message = ""
        UIApplication.shared.isIdleTimerDisabled = true
        let t = turn
        Task { await run(t) }
    }

    /// 正在听就把最后一句译完，正在朗读就立刻安静。
    func stop() {
        on = false
        UIApplication.shared.isIdleTimerDisabled = false
        if phase == .listening { phase = .working; level = 0; mic?.finish() }
        else if phase == .speaking { abort() }
    }

    /// 立即丢弃一切并放开麦克风。
    func abort() {
        turn += 1; on = false; level = 0
        UIApplication.shared.isIdleTimerDisabled = false
        mic?.cancel(); mic = nil
        guess?.cancel(); guess = nil
        speaker.stop()
        phase = .idle
        Task { [turn] in // 等录音引擎停下再交还声音，让别的 app 继续播放
            try? await Task.sleep(nanoseconds: 300_000_000)
            if turn == self.turn && phase == .idle { try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation) }
        }
    }

    func change(preview: Bool = false, _ edit: (inout Config) -> Void) {
        let was = on
        edit(&config); message = ""
        warmUp()
        if was { start() } else if preview { replay(Pair(original: "", translated: "你好，很高兴认识你。", toChinese: true)) }
    }

    /// 重读一句，或试听声音。收音时不打断。
    func replay(_ p: Pair) {
        guard !on, phase != .working else { return }
        abort()
        let t = turn
        Task {
            do { try audio(); try await read(p.translated, p.toChinese, t) } catch { if t == turn { fail(error) } }
            if t == turn { abort() }
        }
    }

    private func audio() throws {
        let s = AVAudioSession.sharedInstance()
        do {
            try s.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetooth, .allowBluetoothA2DP])
            try s.setActive(true)
        } catch { NSLog("fanyi audio %@", error as NSError); throw Problem("麦克风被占用") }
    }

    private func fail(_ e: Error) { abort(); message = (e as? Problem)?.text ?? "连接失败，请检查网络和设置" }

    private func run(_ t: Int) async {
        var silent = 0
        do {
            guard await Hear.allowed() else { throw Problem("需要麦克风和语音识别权限，请在系统设置里允许") }
            guard t == turn else { return }
            try audio()
            while t == turn && on {
                phase = .listening
                let m = Mic(); mic = m
                let sound = try await m.record(level: { v in
                    DispatchQueue.main.async { if t == self.turn && self.phase == .listening { self.level = v } }
                }, pause: { pcm in
                    DispatchQueue.main.async {
                        guard t == self.turn else { return }
                        self.guess?.cancel()
                        self.guess = self.config.cloud ? nil : Task { try await self.hear(pcm) } // 云端按次收费，不提前
                    }
                })
                guard t == turn else { return }
                mic = nil; level = 0
                if let (pcm, settled) = sound {
                    phase = .working
                    if try await process(pcm, t, settled: settled) { silent = 0 } else { silent += 1 }
                } else { silent += 1 }
                guard t == turn else { return }
                if on && silent >= 6 { abort(); message = "一段时间没有听到说话，已停止"; return }
            }
            if t == turn { abort() }
        } catch { if t == turn { fail(error) } }
    }

    /// 识别、翻译、朗读一句。没听到内容时返回 false。
    @discardableResult func process(_ pcm: Data, _ t: Int, settled: Bool = false) async throws -> Bool {
        let early = guess; guess = nil
        if !settled { early?.cancel() }
        var r: (String, Bool)?
        if settled, let early { r = try? await early.value; if r?.0.isEmpty == true { r = nil } }
        guard t == turn else { return false }
        if r == nil { r = try await hear(pcm) }
        guard t == turn, let (text, chinese) = r, !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return false }
        try await translate(text, toChinese: !chinese, t)
        return true
    }

    /// 返回文字，以及说的是不是中文。
    private func hear(_ pcm: Data) async throws -> (String, Bool) {
        #if TESTS
        let t0 = Date(); defer { print("识别用时 \(Int(Date().timeIntervalSince(t0) * 1000))ms") }
        #endif
        let c = config, chinese = c.direction == .toEnglish
        if c.cloud {
            let r = try await Azure.hear(c, pcm, c.direction == .auto ? [Config.english, Config.chinese] : [chinese ? Config.chinese : Config.english])
            return (r.0, c.direction == .auto ? r.1.hasPrefix("zh") : chinese)
        }
        guard c.direction == .auto else { return (try await Hear.text(pcm, chinese ? Config.chinese : Config.english).0, chinese) }
        let zh = try await Hear.text(pcm, Config.chinese)
        if Judge.isSure(zh.0, zh.1) || Phrases.shared.knows(zh.0, "zh") { return (zh.0, true) }
        try Task.checkCancellation()
        let en = try await Hear.text(pcm, Config.english)
        #if TESTS
        print("HEAR zh=\(zh) en=\(en)")
        #endif
        return !Phrases.shared.knows(en.0, "en") && Judge.isChinese(zh.0, zh.1, en.0, en.1) ? (zh.0, true) : (en.0, false)
    }

    func translate(_ text: String, toChinese: Bool, _ t: Int) async throws {
        let c = config
        phase = .working
        let result: String
        if c.cloud {
            result = try await Azure.translate(c, text, from: toChinese ? "en" : "zh-Hans", to: toChinese ? "zh-Hans" : "en")
        } else {
            if !offline.ready && Phrases.shared.find(text, toChinese ? "en" : "zh", toChinese ? "zh" : "en") == nil { message = "正在下载翻译包，只需一次" }
            result = try await offline.translate(text, toChinese: toChinese)
        }
        guard t == turn else { return }
        message = ""
        pairs.append(Pair(original: text, translated: result, toChinese: toChinese))
        if pairs.count > 50 { pairs.removeFirst() }
        do { try await read(result, toChinese, t) }
        catch { if t == turn { message = (error as? Problem)?.text ?? "朗读失败" } } // 读不出来也继续听
    }

    private func read(_ text: String, _ toChinese: Bool, _ t: Int) async throws {
        let c = config
        phase = .speaking
        if c.cloud {
            let d = try await Azure.speak(c, text, c.azureVoice(toChinese))
            if t == turn { try await speaker.play(d) }
        } else {
            try await speaker.speak(text, toChinese ? Config.chinese : Config.english, male: c.male)
        }
    }

    #if TESTS
    /// 测试版：用文件代替麦克风走完整流程。
    func test(_ args: [String]) async {
        if args.first == "shot" { await shots(args[1]); return }
        setvbuf(stdout, nil, _IONBF, 0)
        print("WAIT"); print("AUTH \(await Hear.allowed())")
        for a in args where a.hasSuffix("pcm") {
            abort(); let t = turn, n = pairs.count
            do { try await process(try Data(contentsOf: URL(fileURLWithPath: a)), t) } catch { print("ERR \(a) \(error)") }
            print("turn \(t)/\(turn) msg=\(message)"); print("PAIR \((a as NSString).lastPathComponent) " + (pairs.count > n ? "\(pairs.last!.toChinese ? "→中" : "中→") \(pairs.last!.original) => \(pairs.last!.translated)" : "(无)"))
        }
        abort()
        if args.contains("mic") { print("MICREADY"); start(); try? await Task.sleep(nanoseconds: 22_000_000_000); print("STOP"); stop(); try? await Task.sleep(nanoseconds: 3_000_000_000) }
        print("TESTDONE"); exit(0)
    }

    /// 摆出各个状态并把界面存成图片。
    private func shots(_ dir: String) async {
        func snap(_ n: String) async {
            try? await Task.sleep(nanoseconds: 900_000_000)
            let i = UIGraphicsImageRenderer(bounds: box.bounds).image { _ in box.drawHierarchy(in: box.bounds, afterScreenUpdates: true) }
            try? i.pngData()?.write(to: URL(fileURLWithPath: "\(dir)/\(n).png")); print("SHOT \(n)")
        }
        let root = (UIApplication.shared.connectedScenes.first as! UIWindowScene).windows[0].rootViewController!
        let box = UIView(frame: CGRect(x: 0, y: 0, width: 375, height: 812)) // iPhone 13 mini
        var shown: UIViewController?
        func show<V: View>(_ v: V, dark: Bool = false) {
            shown?.view.removeFromSuperview(); shown?.removeFromParent()
            let h = UIHostingController(rootView: v); shown = h
            h.overrideUserInterfaceStyle = dark ? .dark : .light
            h.additionalSafeAreaInsets = UIEdgeInsets(top: 50, left: 0, bottom: 34, right: 0)
            root.addChild(h); h.view.frame = box.bounds; box.addSubview(h.view)
        }
        root.view.addSubview(box); show(Main(s: self))
        config = Config(); await snap("idle")
        pairs = [Pair(original: "你好，请问火车站怎么走？", translated: "Hello, how do I get to the train station?", toChinese: false),
                 Pair(original: "Go straight and turn left at the second light.", translated: "直走，在第二个红绿灯左转。", toChinese: true)]
        on = true; phase = .listening
        for i in 0..<18 { level = 0.35 + 0.3 * sin(Float(i) * 0.9); try? await Task.sleep(nanoseconds: 50_000_000) }
        await snap("listening")
        phase = .speaking; level = 0; await snap("speaking")
        show(Main(s: self), dark: true); await snap("dark")
        show(Settings(c: config).environmentObject(self)); await snap("settings")
        on = false; phase = .idle; config = Config(); print("TESTDONE"); exit(0)
    }
    #endif
}
