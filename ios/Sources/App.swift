import SwiftUI

@main struct FanyiApp: App {
    @StateObject private var session = Session()
    @Environment(\.scenePhase) private var scene
    @State private var arriving = true          // 刚打开或刚从后台回来，还没开始收音
    @State private var started = Date.distantPast

    var body: some Scene {
        WindowGroup {
            Main(s: session)
                #if TESTS
                .task {
                    let a = Array(ProcessInfo.processInfo.arguments.dropFirst())
                    await session.test(a)
                }
                #endif
                .onOpenURL { _ in // fanyi://toggle：轻点背面时由快捷指令打开
                    if arriving || Date().timeIntervalSince(started) < 1.5 { return } // 打开本身就会开始收音，别再切换一次
                    session.press()
                }
        }
        .onChange(of: scene) { p in
            #if TESTS
            return // 测试不依赖窗口在不在前台
            #endif
            if p == .background { arriving = true; session.abort() }
            if p == .active && arriving {
                arriving = false; started = Date()
                if !session.on { session.start() }
            }
        }
    }
}

extension Color {
    init(_ light: UInt32, _ dark: UInt32) {
        self.init(UIColor { t in
            let v = t.userInterfaceStyle == .dark ? dark : light
            return UIColor(red: CGFloat(v >> 16 & 255) / 255, green: CGFloat(v >> 8 & 255) / 255, blue: CGFloat(v & 255) / 255, alpha: 1)
        })
    }
    static let bg = Color(0xF6F5F1, 0x141514), ink = Color(0x1B1C1A, 0xF0EFEA), dim = Color(0x6C6E69, 0x9A9C96)
    static let chip = Color(0xE7E5DE, 0x272926), accent = Color(0x0B6B57, 0x4FBFA3), onAccent = Color(0xFFFFFF, 0x0C1512)
    static let live = Color(0xC8371F, 0xF0705A)
}

/// 中文，下面小一号的英文。
struct Bi: View {
    let zh: String; var size: CGFloat = 16; var align = TextAlignment.center
    var custom: String?
    var body: some View {
        let sub = custom ?? Labels.map[zh.replacingOccurrences(of: "（\\d+）", with: "", options: .regularExpression)]
        VStack(alignment: align == .center ? .center : .leading, spacing: 1) {
            Text(zh).font(.system(size: size))
            if let sub {
                Text(sub).font(.system(size: max(10.5, size * 0.7))).opacity(0.75)
            }
        }
        .multilineTextAlignment(align)
    }
}

struct Chip: ButtonStyle {
    var on = false
    func makeBody(configuration c: Configuration) -> some View {
        c.label.lineLimit(1).minimumScaleFactor(0.6).padding(.horizontal, 6)
            .frame(maxWidth: .infinity, minHeight: 58)
            .foregroundColor(on ? .onAccent : .ink)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(on ? Color.accent : .chip))
            .opacity(c.isPressed ? 0.6 : 1)
    }
}

struct Main: View {
    @ObservedObject var s: Session
    @State private var settings = false

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Button { s.change(preview: true) { $0.male.toggle() } } label: { Bi(zh: s.config.male ? "男声" : "女声") }
                Button { s.abort(); settings = true } label: { Bi(zh: "设置") }
            }.buttonStyle(Chip())
            log
            HStack(spacing: 8) {
                direction(.auto, "自动", nil)
                direction(.toChinese, "英→中", "English→Chinese")
                direction(.toEnglish, "中→英", "Chinese→English")
            }
            Wave(phase: s.phase, level: s.level).frame(width: 260, height: 56).padding(.top, 18)
            Button { s.press() } label: {
                Image(systemName: s.on ? "stop.fill" : "mic.fill").font(.system(size: 34, weight: .semibold))
                    .foregroundColor(.onAccent).frame(width: 92, height: 92)
                    .background(Circle().fill(s.on ? Color.live : .accent))
            }
            .scaleEffect(1 + 0.14 * CGFloat(s.level)).animation(.easeOut(duration: 0.09), value: s.level)
            .padding(.top, 14).accessibilityLabel(s.on ? "停止收音" : "开始收音")
            Bi(zh: s.message.isEmpty ? s.hint : s.message, size: 15)
                .foregroundColor(.dim).frame(maxWidth: .infinity, minHeight: 56, alignment: .top).padding(.top, 12)
        }
        .padding(.horizontal, 16).padding(.top, 8).padding(.bottom, 4)
        .background(Color.bg.ignoresSafeArea())
        .sheet(isPresented: $settings) { Settings(c: s.config).environmentObject(s) }
    }

    private func direction(_ d: Config.Direction, _ zh: String, _ sub: String?) -> some View {
        Button { s.change { $0.direction = d } } label: { Bi(zh: zh, size: 15, custom: sub) }
            .buttonStyle(Chip(on: s.config.direction == d)).accessibilityAddTraits(s.config.direction == d ? .isSelected : [])
    }

    private var log: some View {
        ScrollViewReader { r in
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    ForEach(s.pairs) { p in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(p.original).font(.system(size: 16)).foregroundColor(.dim)
                            Text(p.translated).font(.system(size: 28, weight: .bold)).foregroundColor(.ink)
                                .onTapGesture { s.replay(p) }.accessibilityHint("点一下重读")
                        }.id(p.id)
                    }
                }.frame(maxWidth: .infinity, alignment: .leading).padding(8)
            }
            .onChange(of: s.pairs.last?.id) { id in withAnimation { r.scrollTo(id, anchor: .bottom) } }
        }.padding(.vertical, 12)
    }
}

struct Settings: View {
    @EnvironmentObject var s: Session
    @Environment(\.dismiss) private var dismiss
    @State var c: Config
    var body: some View {
        NavigationStack {
            Form {
                Section(header: Bi(zh: "轻点背面启动", align: .leading).textCase(nil)) {
                    Bi(zh: "1. 点下面的按钮，新建快捷指令，添加“打开 URL”，粘贴已复制的地址，命名为“翻译”。\n2. 系统“设置 → 辅助功能 → 触控 → 轻点背面 → 轻点两下”，选“翻译”。\n之后敲两下手机背面就开始，再敲两下停止。", size: 15, align: .leading)
                    Button {
                        UIPasteboard.general.string = "fanyi://toggle"
                        UIApplication.shared.open(URL(string: "shortcuts://create-shortcut")!)
                    } label: { Bi(zh: "复制地址并打开快捷指令", align: .leading) }.foregroundColor(.accent)
                }
                Section(header: Bi(zh: "更自然的声音", align: .leading).textCase(nil)) {
                    Bi(zh: "系统“设置 → 辅助功能 → 朗读内容 → 声音”，在中文和英语里各下载一个标着“高音质”或“优化音质”的声音。下载后这里会自动使用。", size: 15, align: .leading)
                }
                Section {
                    Toggle(isOn: $c.cloud) { Bi(zh: "使用云端（微软 Azure）", align: .leading) }.tint(.accent)
                    if c.cloud {
                        SecureField("Azure 密钥 / Key", text: $c.key)
                        TextField("区域，例如 eastasia / Region", text: $c.region).textInputAutocapitalization(.never).autocorrectionDisabled()
                    }
                    Bi(zh: "开启后，录音和文字会发送到你的 Azure 账号处理，可能产生费用。", size: 13, align: .leading).foregroundColor(.dim)
                }
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) { Text("设置 Settings").bold() }
                ToolbarItem(placement: .confirmationAction) { Button("完成 Done", action: save) }
            }
        }
    }
    private func save() {
        c.key = c.key.trimmingCharacters(in: .whitespacesAndNewlines)
        c.region = c.region.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        func ok(_ x: String) -> Bool { x.range(of: "^[A-Za-z0-9]+$", options: .regularExpression) != nil }
        let bad = c.cloud && !(ok(c.key) && ok(c.region))
        if bad { c.cloud = false }
        s.change { $0 = c }
        if bad { s.message = "密钥或区域没有填对，仍使用手机自带" }
        dismiss()
    }
}

/// 声波。收音：红色竖条随声音向两边扩散；翻译：圆点依次跳动；朗读：缓和波浪；停止：一排静止的灰点。
struct Wave: View {
    let phase: Session.Phase, level: Float
    @State private var m = Model()
    @Environment(\.accessibilityReduceMotion) private var calm
    final class Model { var history = [Double](repeating: 0, count: 16), shown = [Double](repeating: 0, count: 31), last = 0.0, peak = 0.0 }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 60, paused: phase == .idle)) { tl in
            Canvas { g, size in draw(&g, size, tl.date.timeIntervalSinceReferenceDate) }
        }.accessibilityHidden(true)
    }

    private func draw(_ g: inout GraphicsContext, _ size: CGSize, _ now: Double) {
        m.peak = max(m.peak, Double(level).squareRoot())
        if now - m.last >= 0.045 { m.history.insert(m.peak, at: 0); m.history.removeLast(); m.peak *= 0.72; m.last = now }
        let t = calm ? 0 : now.truncatingRemainder(dividingBy: 10000), gap = size.width / 31, w = gap * 0.5
        for i in 0..<31 {
            let d = Double(abs(i - 15)), goal: Double
            switch phase {
            case .listening: goal = max(0.07 + 0.05 * sin(t / 0.26 - d * 0.55), m.history[Int(d)] * (1 - 0.55 * d / 15))
            case .working: goal = 0.32 * pow(max(0, sin(t / 0.19 - Double(i) * 0.32)), 4)
            case .speaking: goal = (0.22 + 0.2 * sin(t / 0.17 + Double(i) * 0.7)) * (1 - 0.6 * d / 15)
            case .idle: goal = 0
            }
            m.shown[i] = phase == .idle ? 0 : m.shown[i] + (goal - m.shown[i]) * (calm ? 1 : 0.35) // 待机时动画停住，不耗电
            let h = w + m.shown[i] * (size.height - w)
            let bar = Path(roundedRect: CGRect(x: gap * (CGFloat(i) + 0.5) - w / 2, y: (size.height - h) / 2, width: w, height: h), cornerRadius: w / 2)
            g.fill(bar, with: .color(phase == .listening ? .live : phase == .idle ? .dim.opacity(0.45) : .accent))
        }
    }
}
