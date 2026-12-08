#!/usr/bin/env python3
"""Kayıttan varış olayları çıkarır, tahmin yöntemlerini aynı örneklerde karşılaştırır."""
import json, statistics, sys
from collections import defaultdict

rows = [json.loads(l) for l in open("kayit.jsonl")]
polls = defaultdict(list)  # stop -> [(t, ok)]
obs = defaultdict(list)    # (stop, plate, line) -> [(t, src, dist_m)]
for r in rows:
    polls[r["stop"]].append((r["t"], "error" not in r))
    for b in r.get("buses", []):
        tts = b.get("timeToStop"); d = b.get("distanceToStop")
        if tts is None or d is None: continue
        obs[(r["stop"], b.get("plate"), b.get("lineId"))].append((r["t"], float(tts), d / 1000.0))

events = []  # (key, arrival_t, track)
for key, track in obs.items():
    track.sort()
    times = [t for t, ok in polls[key[0]] if ok]
    # izi kesintilere böl (45 sn'den uzun boşluk = ayrı geçiş)
    parts, cur = [], [track[0]]
    for o in track[1:]:
        if o[0] - cur[-1][0] > 45: parts.append(cur); cur = [o]
        else: cur.append(o)
    parts.append(cur)
    for p in parts:
        last = p[-1]
        near = [o for o in p if o[2] <= 50]
        after = [t for t in times if t > last[0]]
        if not after: continue  # kayıt bitti, olay belirsiz
        nxt = after[0]
        if nxt - last[0] > 40: continue  # yoklama boşluğu
        if last[2] > 400 or last[1] > 150: continue  # uzaktayken kayboldu: güvenilmez
        arr = near[0][0] if near else (last[0] + nxt) / 2
        events.append((key, arr, p))

samples = []  # dict
for key, arr, p in events:
    for i, (t, src, dist) in enumerate(p):
        actual = arr - t
        if not (60 <= src <= 1200) or actual < 0: continue
        # aynı otobüsün 90+ sn önceki gözlemi: kaynağın ne hızla azaldığı
        prev = [o for o in p[:i] if t - o[0] >= 90]
        rate = None
        if prev:
            t0, s0, _ = prev[-1]
            if s0 - src > 5: rate = (t - t0) / (s0 - src)
        samples.append(dict(stop=key[0], line=key[2], t=t, src=src, dist=dist, actual=actual, rate=rate))

print(f"kayıt {len(rows)}, olay {len(events)}, örnek {len(samples)}")
if len(samples) < 30: sys.exit()
samples.sort(key=lambda s: s["t"])
half = len(samples) // 2
train, test = samples[:half], samples[half:]

def fit_lin(xs, ys):
    mx, my = statistics.fmean(xs), statistics.fmean(ys)
    vx = sum((x - mx) ** 2 for x in xs)
    a = sum((x - mx) * (y - my) for x, y in zip(xs, ys)) / vx
    return a, my - a * mx

a, b = fit_lin([s["src"] for s in train], [s["actual"] for s in train])
speed = statistics.median([s["dist"] / s["actual"] for s in train if s["actual"] > 30])
rates = [min(max(s["rate"], 0.6), 2.5) for s in train if s["rate"]]
mrate = statistics.median(rates) if rates else 1.0
bias = statistics.median([s["actual"] - s["src"] for s in train])
ratio = statistics.median([s["actual"] / s["src"] for s in train])

def online(s, base):
    if not s["rate"]: return base
    r = min(max(s["rate"], 0.6), 2.5)
    return s["src"] * r

methods = {
    "kaynak": lambda s: s["src"],
    "kaynak+sabit": lambda s: s["src"] + bias,
    "kaynak*oran": lambda s: s["src"] * ratio,
    "doğrusal": lambda s: a * s["src"] + b,
    "mesafe/hız": lambda s: s["dist"] / speed,
    "otobüse özel hız": lambda s: online(s, s["src"] * ratio),
    "karma": lambda s: 0.5 * (a * s["src"] + b) + 0.5 * online(s, a * s["src"] + b),
}
print(f"eğitim {len(train)} / deneme {len(test)}; sabit {bias:.0f} sn, oran {ratio:.2f}, doğrusal a={a:.2f} b={b:.0f}, hız {speed:.1f} m/s, otobüs oranı medyan {mrate:.2f}")
def report(name, f, data):
    err = [f(s) - s["actual"] for s in data]
    ae = sorted(abs(e) for e in err)
    early = sum(1 for e in err if e > 60) / len(err)  # tahmin gerçek varıştan 1 dk+ geç: kullanıcı otobüsü kaçırabilir
    return f"{name:18s} MAE {statistics.fmean(ae):6.0f}  medyan {statistics.median(ae):5.0f}  P90 {ae[int(len(ae)*0.9)]:5.0f}  ort.hata {statistics.fmean(err):+6.0f}  kaçırma riski %{early*100:4.1f}"
for band, lo, hi in [("tümü", 0, 99999), ("1-5 dk", 60, 300), ("5-10 dk", 300, 600), ("10-20 dk", 600, 1200)]:
    d = [s for s in test if lo <= s["src"] < hi]
    if len(d) < 10: continue
    print(f"\n[{band}] n={len(d)}")
    for n, f in methods.items(): print(report(n, f, d))
