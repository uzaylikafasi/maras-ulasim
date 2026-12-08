#!/usr/bin/env python3
"""Durak varış kaydı: her 15 sn'de seçili duraklar, satır başına bir yanıt (jsonl)."""
import json, sys, time, urllib.request
STOPS = [9069, 6968, 6826, 9071, 7313, 7261, 4213, 4731]
END = time.time() + float(sys.argv[1]) * 60
out = open("kayit.jsonl", "a")
while time.time() < END:
    t0 = time.time()
    for sid in STOPS:
        try:
            with urllib.request.urlopen(urllib.request.Request(f"https://mithrixa.com/ulasim-api/v1/stops/{sid}", headers={"User-Agent": "maras-ulasim-olcum"}), timeout=10) as r:
                d = json.load(r)
            out.write(json.dumps({"t": time.time(), "stop": sid, "buses": d["data"].get("buses", [])}) + "\n")
        except Exception as e:
            out.write(json.dumps({"t": time.time(), "stop": sid, "error": str(e)[:200]}) + "\n")
        out.flush()
    time.sleep(max(0, 15 - (time.time() - t0)))
