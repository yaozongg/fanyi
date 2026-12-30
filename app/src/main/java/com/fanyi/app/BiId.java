package com.fanyi.app;

import java.util.HashMap;
import java.util.Map;

/** 印尼版的第三行文字。键与 Bi 相同。 */
final class BiId {
    static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] t = {
            "英语", "Inggris", "日语", "Jepang", "韩语", "Korea", "法语", "Prancis", "德语", "Jerman", "西班牙语", "Spanyol",
            "葡萄牙语", "Portugis", "意大利语", "Italia", "俄语", "Rusia", "泰语", "Thai", "越南语", "Vietnam", "印尼语", "Indonesia",
            "台湾腔", "Taiwan", "普通话", "Mandarin", "粤语", "Kanton", "北京话", "Beijing", "男声", "Pria", "女声", "Wanita",
            "自动", "Otomatis", "设置", "Setelan", "外语", "Bahasa asing", "中文", "Bahasa Tionghoa", "保存", "Simpan", "取消", "Batal",
            "按一下开始说话", "Ketuk untuk bicara", "正在听，再按一下停止", "Mendengarkan, ketuk untuk berhenti", "正在翻译", "Menerjemahkan",
            "正在朗读，读完继续听", "Membacakan, lalu lanjut mendengarkan", "正在朗读", "Membacakan",
            "设置按键启动", "Atur tombol pembuka", "下载离线语音包", "Unduh paket suara offline",
            "使用云端（微软 Azure）", "Gunakan cloud (Microsoft Azure)", "Azure 密钥", "Kunci", "区域，例如 eastasia", "Wilayah",
            "三星：系统“设置 → 高级功能 → 侧键”，双击选打开“翻译”。其他手机：设为默认数字助理，长按电源键启动。再按一次停止。",
            "Samsung: Pengaturan → Fitur lanjutan → Tombol samping, atur tekan dua kali untuk membuka aplikasi ini. Ponsel lain: jadikan asisten digital default, lalu tekan lama tombol daya. Tekan lagi untuk berhenti.",
            "开启后，录音和文字会发送到你的 Azure 账号处理，可能产生费用。", "Audio dan teks dikirim ke akun Azure Anda dan mungkin dikenai biaya.",
            "需要麦克风权限才能收音，请在系统设置里允许", "Izin mikrofon diperlukan. Izinkan di pengaturan sistem.",
            "密钥或区域没有填对，仍使用手机自带", "Kunci atau wilayah salah. Tetap memakai layanan ponsel.",
            "一段时间没有听到说话，已停止", "Tidak ada suara beberapa saat, dihentikan",
            "手机没有语音识别服务。请安装 Google 应用，或在设置里开启云端", "Tidak ada layanan pengenalan suara. Pasang aplikasi Google, atau aktifkan cloud di Setelan.",
            "这台手机不能自动判断语言，已切换为手动", "Deteksi otomatis tidak tersedia, beralih ke manual",
            "这种语言不能自动判断，已切换为手动，请再按一次", "Bahasa ini tidak bisa dideteksi otomatis, beralih ke manual. Ketuk lagi.",
            "手机的语音识别不支持这种语言，可在设置里改用云端", "Bahasa ini tidak didukung ponsel. Coba cloud di Setelan.",
            "没有麦克风权限", "Tidak ada izin mikrofon",
            "离线语音包已就绪，按一下开始", "Paket suara offline siap, ketuk untuk mulai",
            "请在弹窗里点下载（已经装好的会直接跳过）", "Ketuk Unduh di jendela pop-up (yang sudah terpasang dilewati)",
            "语音识别包没有下载成功，请检查网络后再按一次", "Unduhan gagal. Periksa jaringan lalu ketuk lagi.",
            "缺少语音识别包，请在系统设置的“语音”里下载这种语言", "Paket suara belum ada. Unduh di pengaturan suara sistem.",
            "第一次使用要下载翻译模型，约 1.3 GB，建议连 Wi-Fi。下载后不联网也能翻译。常用句现在就能用。已经有模型文件的，点“选择文件”导入。", "Model terjemahan (sekitar 1,3 GB) perlu diunduh sekali. Disarankan memakai Wi-Fi. Setelah itu bisa dipakai tanpa internet. Kalimat umum sudah bisa dipakai sekarang. Jika sudah punya file modelnya, ketuk Pilih file.",
            "选择文件", "Pilih file", "正在导入翻译模型", "Mengimpor model terjemahan", "读取文件失败，请重新选择", "File tidak bisa dibaca, silakan pilih lagi",
            "这不是需要的模型文件，请选 Hy-MT3-1.8B-Q4_K_M.gguf", "File salah. Pilih Hy-MT3-1.8B-Q4_K_M.gguf", "手机没有文件选择器", "Tidak ada pemilih file",
            "下载翻译模型", "Unduh model terjemahan", "以后再说", "Nanti saja", "开始下载", "Unduh",
            "正在下载翻译模型，只需一次", "Mengunduh model terjemahan, hanya sekali", "正在检查文件", "Memeriksa file",
            "翻译模型已就绪，可以说话了", "Model terjemahan siap, silakan bicara", "翻译模型还没下载完", "Model terjemahan masih diunduh",
            "还没有下载翻译模型，请到设置里下载", "Model terjemahan belum ada. Unduh di Setelan.",
            "手机空间不够，需要空出 1.6 GB", "Ruang penyimpanan kurang. Kosongkan 1,6 GB.", "下载的文件不完整，请重新下载", "File unduhan rusak, silakan unduh lagi",
            "翻译模型下载失败，请检查网络后再试", "Unduhan gagal. Periksa jaringan lalu coba lagi.",
            "更多语言", "Bahasa lainnya", "正在下载翻译包，只需一次", "Mengunduh paket terjemahan, hanya sekali",
            "翻译包已就绪，可以说话了", "Paket terjemahan siap, silakan bicara",
            "翻译包下载失败，首次使用请先联网", "Paket terjemahan gagal diunduh. Sambungkan internet untuk pemakaian pertama.",
            "翻译失败，请再说一遍", "Terjemahan gagal, silakan ulangi",
            "连接失败，请检查网络和设置", "Koneksi gagal. Periksa jaringan dan setelan.",
            "麦克风被占用", "Mikrofon sedang dipakai", "录音失败", "Perekaman gagal",
            "朗读失败，请检查手机的文字转语音设置", "Gagal membacakan. Periksa pengaturan text-to-speech.",
            "手机没有可用的文字转语音引擎", "Mesin text-to-speech tidak tersedia",
            "手机缺少这种语言的语音包，可在系统“文字转语音”里下载", "Suara belum ada. Unduh di pengaturan text-to-speech.",
            "朗读失败", "Gagal membacakan", "播放失败", "Pemutaran gagal",
            "语音识别连接失败，请检查网络", "Koneksi pengenalan suara gagal. Periksa jaringan.",
            "语音识别出错，请再试一次", "Pengenalan suara gagal, silakan coba lagi",
            "云端密钥或区域不正确", "Kunci atau wilayah cloud salah",
            "云端额度用完或请求太快", "Kuota cloud habis atau permintaan terlalu cepat", "云端服务出错", "Layanan cloud bermasalah",
        };
        for (int i = 0; i < t.length; i += 2) MAP.put(t[i], t[i + 1]);
    }

    private BiId() {}
}
