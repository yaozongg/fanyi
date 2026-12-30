"""把安卓版图标（矢量）画成 iPhone 用的 1024 PNG。用法：python3 icon.py 输出.png"""
import math, re, sys
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw
A = "{http://schemas.android.com/apk/res/android}"; R = "../app/src/std/res/"
S = 2048; Z = 0.90          # Z：安卓图标四周留白多，取合适的大小
k = S / 72 * Z; off = lambda v: (v - 54) * k + S / 2
bg = "#0B6B57"
im = Image.new("RGB", (S, S), bg); d = ImageDraw.Draw(im)

def flat(path):
    t = re.findall(r"[A-Za-z]|-?\d*\.?\d+", path); i = 0; subs = []; x = y = 0
    def num():
        nonlocal i; i += 1; return float(t[i - 1])
    while i < len(t):
        if t[i].isalpha(): c = t[i]; i += 1
        if c == "M": x, y = num(), num(); subs.append([(x, y)]); c = "L"
        elif c == "L": x, y = num(), num(); subs[-1].append((x, y))
        elif c == "H": x = num(); subs[-1].append((x, y))
        elif c == "V": y = num(); subs[-1].append((x, y))
        elif c == "Z": subs[-1].append(subs[-1][0]); x, y = subs[-1][0]
        elif c == "C":
            p = [num() for _ in range(6)]
            for n in range(1, 25):
                u = n / 24; v = 1 - u
                subs[-1].append(tuple(v**3*a + 3*v*v*u*b + 3*v*u*u*q + u**3*e for a, b, q, e in zip((x, y), p[:2], p[2:4], p[4:])))
            x, y = p[4:]
        elif c == "A":      # 只有顺时针四分之一圆角
            r, _, _, _, _, ex, ey = [num() for _ in range(7)]
            cx, cy = (x, ey) if (ex - x) * (ey - y) > 0 else (ex, y)
            a0, a1 = math.atan2(y - cy, x - cx), math.atan2(ey - cy, ex - cx)
            if a1 < a0: a1 += 2 * math.pi
            subs[-1] += [(cx + r * math.cos(a0 + (a1 - a0) * n / 16), cy + r * math.sin(a0 + (a1 - a0) * n / 16)) for n in range(1, 17)]
            x, y = ex, ey
        else: raise ValueError(c)
    return [[(off(a), off(b)) for a, b in s] for s in subs]

for p in ET.parse(R + "drawable/ic_app_front.xml").getroot():
    subs = flat(p.get(A + "pathData"))
    if p.get(A + "fillColor"):
        for s in subs: d.polygon(s, fill=p.get(A + "fillColor"))
    if p.get(A + "strokeColor"):
        w = float(p.get(A + "strokeWidth")) * k; c = p.get(A + "strokeColor")
        for s in subs:
            d.line(s, fill=c, width=round(w))
            for x, y in s: d.ellipse((x - w/2, y - w/2, x + w/2, y + w/2), fill=c)
im.resize((1024, 1024), Image.LANCZOS).save(sys.argv[1])
