#!/usr/bin/env python3
"""OpenFreeMap Positron stilinden uygulamanın iki harita stilini üretir: gündüz (açık) ve gece (lacivert).

Kullanım: python3 tools/harita_stili.py [positron.json]
Çıktı: app/src/main/assets/harita/gunduz.json, gece.json
Karolar, yazı tipleri ve sprite OpenFreeMap'te kalır; yalnız stil (renkler) uygulamayla gelir.
"""
import copy, json, sys, urllib.request
from pathlib import Path

KAYNAK = "https://tiles.openfreemap.org/styles/positron"
CIKTI = Path(__file__).resolve().parent.parent / "app/src/main/assets/harita"

# Katman kimliği → (gündüz, gece) renkleri. Anahtarlar paint özellikleridir.
PALET = {
    "gunduz": {
        "zemin": "#F1F3F4", "konut": "#ECEEF0", "park": "#D7ECD1", "orman": "#CFE6C7", "su": "#B7D6EA", "dere": "#A7CBE2",
        "bina": "#E3E6EA", "bina_kenar": "#D5D9DF", "patika": "#E4E7EB", "ara_yol": "#FFFFFF", "ana_kenar": "#D3D9E1",
        "ana_ic": "#FFFFFF", "ana_silik": "#E2E6EB", "otoyol_kenar": "#C6CFDB", "otoyol_ic": "#FFFFFF", "ray": "#D2D7DE",
        "ray_kesik": "#F7F8F9", "sinir": "#B7BFCA", "yazi": "#4A5567", "yazi_koyu": "#1F2937", "hale": "#FFFFFF",
        "su_yazi": "#3D6A8C", "pist": "#E6E9ED", "buz": "#F7F8F9",
    },
    "gece": {
        "zemin": "#0F1724", "konut": "#121C2B", "park": "#13271F", "orman": "#12251B", "su": "#0B2236", "dere": "#0E2B44",
        "bina": "#172235", "bina_kenar": "#1D2A40", "patika": "#1A2537", "ara_yol": "#223048", "ana_kenar": "#0F1724",
        "ana_ic": "#2C3D58", "ana_silik": "#1E2B40", "otoyol_kenar": "#0F1724", "otoyol_ic": "#37496A", "ray": "#28354A",
        "ray_kesik": "#0F1724", "sinir": "#3A4A63", "yazi": "#A8B5C8", "yazi_koyu": "#D5DEEA", "hale": "#0F1724",
        "su_yazi": "#6A97BC", "pist": "#1C283B", "buz": "#121C2B",
    },
}

KATMAN = {
    "background": {"background-color": "zemin"},
    "park": {"fill-color": "park"},
    "water": {"fill-color": "su"},
    "landcover_ice_shelf": {"fill-color": "buz"}, "landcover_glacier": {"fill-color": "buz"},
    "landuse_residential": {"fill-color": "konut"},
    "landcover_wood": {"fill-color": "orman"},
    "waterway": {"line-color": "dere"},
    "building": {"fill-color": "bina", "fill-outline-color": "bina_kenar"},
    "tunnel_motorway_casing": {"line-color": "otoyol_kenar"}, "tunnel_motorway_inner": {"line-color": "ana_silik"},
    "aeroway-taxiway": {"line-color": "pist"}, "aeroway-runway-casing": {"line-color": "pist"},
    "aeroway-area": {"fill-color": "pist"}, "aeroway-runway": {"line-color": "konut"},
    "road_area_pier": {"fill-color": "zemin"}, "road_pier": {"line-color": "zemin"},
    "highway_path": {"line-color": "patika"},
    "highway_minor": {"line-color": "ara_yol"},
    "highway_major_casing": {"line-color": "ana_kenar"}, "highway_major_inner": {"line-color": "ana_ic"},
    "highway_major_subtle": {"line-color": "ana_silik"},
    "highway_motorway_casing": {"line-color": "otoyol_kenar"}, "highway_motorway_inner": {"line-color": "otoyol_ic"},
    "highway_motorway_subtle": {"line-color": "ana_silik"},
    "railway_transit": {"line-color": "ray"}, "railway_transit_dashline": {"line-color": "ray_kesik"},
    "railway_service": {"line-color": "ray"}, "railway_service_dashline": {"line-color": "ray_kesik"},
    "railway": {"line-color": "ray"}, "railway_dashline": {"line-color": "ray_kesik"},
    "highway_motorway_bridge_casing": {"line-color": "otoyol_kenar"}, "highway_motorway_bridge_inner": {"line-color": "otoyol_ic"},
    "boundary_3": {"line-color": "sinir"}, "boundary_2": {"line-color": "sinir"}, "boundary_disputed": {"line-color": "sinir"},
    "waterway_line_label": {"text-color": "su_yazi", "text-halo-color": "hale"},
    "water_name_point_label": {"text-color": "su_yazi", "text-halo-color": "hale"},
    "water_name_line_label": {"text-color": "su_yazi", "text-halo-color": "hale"},
    "highway-name-path": {"text-color": "yazi", "text-halo-color": "hale"},
    "highway-name-minor": {"text-color": "yazi", "text-halo-color": "hale"},
    "highway-name-major": {"text-color": "yazi", "text-halo-color": "hale"},
    "airport": {"text-color": "yazi", "text-halo-color": "hale"},
}
YER_YAZISI = ("label_", "place_")


def uret(kaynak: dict, ad: str) -> dict:
    renk = PALET[ad]
    stil = copy.deepcopy(kaynak)
    stil["name"] = f"Maraş Ulaşım {ad}"
    # Gölgeli kabartma katmanı şehir ölçeğinde gereksiz ve gece stilinde lekeli görünüyor
    stil["layers"] = [l for l in stil["layers"] if l.get("source") != "ne2_shaded"]
    stil["sources"].pop("ne2_shaded", None)
    for katman in stil["layers"]:
        boya = katman.setdefault("paint", {})
        eslesme = KATMAN.get(katman["id"])
        if eslesme:
            for ozellik, anahtar in eslesme.items():
                boya[ozellik] = renk[anahtar]
        elif katman["id"].startswith(YER_YAZISI) and katman["type"] == "symbol":
            boya["text-color"] = renk["yazi_koyu"]
            boya["text-halo-color"] = renk["hale"]
        elif katman["type"] == "symbol" and "text-color" in boya:
            boya["text-color"] = renk["yazi"]
            boya["text-halo-color"] = renk["hale"]
        # Yol adlarının halesi yoksa koyu zeminde okunmuyor
        if katman["type"] == "symbol" and "text-halo-color" in boya:
            boya.setdefault("text-halo-width", 1.2)
    return stil


def main():
    if len(sys.argv) > 1:
        kaynak = json.loads(Path(sys.argv[1]).read_text())
    else:
        with urllib.request.urlopen(KAYNAK, timeout=30) as yanit:
            kaynak = json.load(yanit)
    CIKTI.mkdir(parents=True, exist_ok=True)
    for ad in PALET:
        (CIKTI / f"{ad}.json").write_text(json.dumps(uret(kaynak, ad), ensure_ascii=False, separators=(",", ":")))
        print(CIKTI / f"{ad}.json")


if __name__ == "__main__":
    main()
