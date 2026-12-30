"""测每个 wav 的基频中位数：男声一般约 85-160 Hz，女声约 175-270 Hz。用法: python3 -I pitch.py 目录"""
import array, glob, os, statistics, sys, wave
for f in sorted(glob.glob(os.path.join(sys.argv[1], '*.wav'))):
    try:
        w = wave.open(f); r = w.getframerate(); x = array.array('h', w.readframes(w.getnframes()))
    except Exception as e:
        print(os.path.basename(f), 'unreadable', e); continue
    k = max(1, r // 8000); x = x[::k]; r //= k; n = r // 25; out = []
    for s in range(0, len(x) - 2 * n, r // 20):
        a = x[s:s + n]; e = sum(v * v for v in a)
        if e / n < 400 ** 2: continue
        best, lag = 0, 0
        for L in range(r // 350, r // 70):
            b = x[s + L:s + L + n]; c = sum(p * q for p, q in zip(a, b)); eb = sum(q * q for q in b)
            v = c / ((e * eb) ** .5 + 1)
            if v > best * 1.03: best, lag = v, L
        if best > .75: out.append(r / lag)
    m = statistics.median(out) if out else 0
    print(f'{os.path.basename(f):42} {len(x)/r:4.1f}s  {m:5.0f} Hz  {"男" if 0 < m < 165 else "女" if m else "?"}')
