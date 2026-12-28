#!/usr/bin/env python3
"""Arada durak yokken otobüs kaynağın sabit hızıyla mı gidiyor? Gömülü modelin öğrenilmiş sefer süreleriyle bakar.

Kaynağın hızı: kayıtlı yanıtta 682 m = 81 sn (TransportTest). Oran 1 olsaydı "sıradaki durak burası" iken bekleme payını
silmek doğru olurdu. Durak konumu hat çizgisine izdüşürülür; mesafe çizgi boyuncadır.
"""
import gzip, json, math, statistics as st
from pathlib import Path

HIZ = 682 / 81
model = json.load(gzip.open(Path(__file__).resolve().parents[2] / "app/src/main/assets/offline-model.json.gz"))
yer = {s["id"]: (s["lon"], s["lat"]) for s in model["stops"]}


def metre(p):
    return p[0] * 111320 * math.cos(math.radians(37.6)), p[1] * 110990


def cizgi_boyu(sekil, duraklar):
    """Her durağın çizgi üzerindeki yeri (m); sıra ileri gitmiyorsa ya da durak çizgiden 80 m uzaksa None."""
    p = [metre(x) for x in sekil]
    bas = [0.0]
    for a, b in zip(p, p[1:]):
        bas.append(bas[-1] + math.dist(a, b))
    yerler, i0 = [], 0
    for d in duraklar:
        d = metre(d)
        en = None
        for i in range(i0, len(p) - 1):
            a, b = p[i], p[i + 1]
            u = (b[0] - a[0], b[1] - a[1])
            n = u[0] ** 2 + u[1] ** 2
            t = 0 if n == 0 else max(0, min(1, ((d[0] - a[0]) * u[0] + (d[1] - a[1]) * u[1]) / n))
            uzak = math.dist(d, (a[0] + t * u[0], a[1] + t * u[1]))
            if en is None or uzak < en[0] - 1:
                en = (uzak, bas[i] + t * math.sqrt(n), i)
            if en[0] < 30 and uzak > 400:
                break
        if en is None or en[0] > 80:
            return None
        yerler.append(en[1])
        i0 = en[2]
    return yerler


satir = []
for hat in model["lines"]:
    est, sekil = hat.get("est") or {}, hat.get("shape")
    saatler = (est.get("trip") or {}).get("WORKDAY") or []
    sn = [c["sec"] for c in saatler if c]
    if est.get("profile_basis") != "learned" or not sn or not sekil:
        continue
    boy = cizgi_boyu(sekil, [yer[i] for i in hat["stops"]])
    if boy is None:
        continue
    sefer = st.median(sn)
    for (a, b), (c, d) in zip(zip(boy, boy[1:]), zip(est["cum"], est["cum"][1:])):
        if b - a >= 100 and d > c:
            satir.append((b - a, (d - c) * sefer / ((b - a) / HIZ)))
print(f"kaynak hızı {HIZ:.2f} m/sn; {len(satir)} durak arası")
for alt, ust in [(100, 300), (300, 500), (500, 750), (750, 1000), (1000, 2000), (2000, 99999)]:
    o = sorted(r for m, r in satir if alt <= m < ust)
    if len(o) >= 10:
        print(f"{alt:5d}-{ust:<5d} m (kaynak {alt / HIZ:3.0f}+ sn)  n={len(o):4d}  gerçek/kaynak: %25 {o[len(o) // 4]:.2f}  medyan {st.median(o):.2f}  %75 {o[3 * len(o) // 4]:.2f}")
