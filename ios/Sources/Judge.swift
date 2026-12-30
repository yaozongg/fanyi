/// 同一句话用中文和外语各识别一遍后，判断说的是哪种。
enum Judge {
    /// 两三个字的常用语太短，按分数容易输给外语的音译，直接认作中文。
    static let common: Set<String> = ["你好", "您好", "你好吗", "谢谢", "谢谢你", "谢谢您", "再见", "早上好", "晚上好", "对不起", "不好意思", "没关系", "多少钱", "好的", "不用", "不要", "可以"]
    /// 外语的 Hello、Halo 常被中文识别器写成这些字。
    static let greeting: Set<String> = ["哈喽", "哈啰", "哈罗", "哈咯", "嗨"]

    static func isChinese(_ zh: String, _ zc: Float, _ fo: String, _ fc: Float) -> Bool {
        let z = zh.filter { $0.isLetter || $0.isNumber }
        if z.isEmpty || Float(z.unicodeScalars.filter(isHan).count) * 2 < size(zh) { return false } // 中文识别器听到英语会直接写英文
        if !fo.isEmpty && greeting.contains(z) { return false }
        if fo.isEmpty || common.contains(z) { return true }
        return size(zh) * weight(zc) >= size(fo) * weight(fc)
    }

    /// 中文识别很有把握，不必再用英文识别一遍。
    static func isSure(_ zh: String, _ c: Float) -> Bool {
        let z = zh.filter { $0.isLetter || $0.isNumber }, n = Float(z.unicodeScalars.filter(isHan).count)
        return c >= 0.9 && n >= 2 && n >= size(zh) * 0.7 && !greeting.contains(z)
    }

    private static func weight(_ c: Float) -> Float { c <= 0 ? 0.25 : max(0.05, c - base) }
    static let base: Float = 0.6

    private static func isHan(_ u: Unicode.Scalar) -> Bool { u.properties.isIdeographic }

    /// 大约相当于几个汉字：汉字、假名、谚文按字算，字母文字约 2.9 个字母算一个音节。
    static func size(_ s: String) -> Float {
        s.unicodeScalars.reduce(0) { n, u in
            guard u.properties.isAlphabetic || u.properties.numericType != nil else { return n }
            let v = u.value
            return n + (isHan(u) || (0x3040...0x30FF).contains(v) || (0xAC00...0xD7AF).contains(v) ? 1 : 1 / 2.9)
        }
    }
}
