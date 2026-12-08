#!/usr/bin/env python3
"""Duraklara mahalle adı ekler (aramada mahalle adıyla durak bulmak için).

Kaynak OpenStreetMap (ODbL): admin_level=8 mahalle sınırları ve place=neighbourhood/suburb/quarter/village
noktaları. Durak bir sınırın içindeyse o mahalle; değilse durak adındaki "X MAHALLESİ"; o da yoksa 1500 m içindeki en yakın mahalle noktası.
Kullanım: python3 tools/mahalleler.py app/src/main/assets/all-stops.json
"""
import json, math, re, sys, time, unicodedata, urllib.parse, urllib.request

OVERPASS = ("https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter", "https://maps.mail.ru/osm/tools/overpass/api/interpreter")


def overpass(q):
    error = None
    for url in OVERPASS * 2:  # sunucular sık meşgul olur; sırayla, aralıkla dene
        try:
            req = urllib.request.Request(url, data=urllib.parse.urlencode({"data": q}).encode(), headers={"User-Agent": "maras-ulasim-arac"})
            with urllib.request.urlopen(req, timeout=180) as r:
                return json.load(r)["elements"]
        except Exception as e:
            error = e; time.sleep(10)
    raise error


def clean(name):
    name = name.replace("Mah.", "Mahallesi").replace(". ", " ").strip()
    for suffix in (" Mahallesi", " Mahalle"):
        if name.endswith(suffix): name = name[: -len(suffix)]
    return name.strip()


def title(upper):
    """'FERHUŞ' -> 'Ferhuş' (Türkçe büyük/küçük harf)."""
    low = upper.replace("I", "ı").replace("İ", "i").lower()
    return " ".join(w[:1].replace("i", "İ").upper() + w[1:] for w in low.split())


def rings(rel):
    """Dış halkaları birleştirir (sınır yolları uç uca eklenir)."""
    parts = [[(p["lon"], p["lat"]) for p in m["geometry"]] for m in rel.get("members", []) if m.get("role") == "outer" and m.get("geometry")]
    out = []
    while parts:
        ring = parts.pop(0)
        changed = True
        while changed and ring[0] != ring[-1]:
            changed = False
            for i, p in enumerate(parts):
                if p[0] == ring[-1]: ring += p[1:]
                elif p[-1] == ring[-1]: ring += p[::-1][1:]
                elif p[-1] == ring[0]: ring = p[:-1] + ring
                elif p[0] == ring[0]: ring = p[::-1][:-1] + ring
                else: continue
                parts.pop(i); changed = True; break
        if len(ring) > 3: out.append(ring)
    return out


def inside(x, y, ring):
    c = False
    for (x1, y1), (x2, y2) in zip(ring, ring[1:] + ring[:1]):
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1: c = not c
    return c


def metres(a, b):
    dx = (a[0] - b[0]) * 111_320 * math.cos(math.radians(a[1])); dy = (a[1] - b[1]) * 110_540
    return math.hypot(dx, dy)


def main(path):
    data = json.load(open(path, encoding="utf-8"))
    lats = [s["lat"] for s in data["stops"]]; lngs = [s["lng"] for s in data["stops"]]
    BBOX = f"{min(lats) - .02},{min(lngs) - .02},{max(lats) + .02},{max(lngs) + .02}"  # bütün duraklar (Afşin, Elbistan dahil)
    rels = overpass(f'[out:json][timeout:170];relation["boundary"="administrative"]["admin_level"="8"]({BBOX});out geom;')
    polys = [(clean(r["tags"]["name"]), rings(r)) for r in rels if r.get("tags", {}).get("name")]
    nodes = overpass(f'[out:json][timeout:170];node["place"~"^(neighbourhood|suburb|quarter|village)$"]({BBOX});out;')
    points = [(clean(n["tags"]["name"]), (n["lon"], n["lat"])) for n in nodes if n.get("tags", {}).get("name")]
    found = 0
    for s in data["stops"]:
        pt = (s["lng"], s["lat"])
        name = next((n for n, rs in polys if any(inside(*pt, r) for r in rs)), None)
        if name is None:  # durak adında "X MAHALLESİ" geçiyorsa
            m = re.search(r"([A-ZÇĞİÖŞÜ0-9 .]+?) MAH(?:ALLESİ|\.)", s["name"])
            if m: name = title(m.group(1).strip())
        if name is None and points:
            n, p = min(points, key=lambda np_: metres(pt, np_[1]))
            if metres(pt, p) <= 1500: name = n
        if name: s["mahalle"] = name; found += 1
        else: s.pop("mahalle", None)
    data["mahalle_kaynak"] = "OpenStreetMap katkıcıları (ODbL)"
    json.dump(data, open(path, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    print(f"{found}/{len(data['stops'])} durağa mahalle; {len(polys)} sınır, {len(points)} nokta")


if __name__ == "__main__":
    main(sys.argv[1])
