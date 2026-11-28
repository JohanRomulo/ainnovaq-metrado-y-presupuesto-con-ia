import json
import os
import sys
import tempfile
from collections import Counter
from multiprocessing import Pool

import ezdxf
import joblib

from core.features import FeatureExtractor
from core.heights import read_heights
from core.sheets import block_attribute_texts, detect
from training.evaluate_views import FIRST_SEED, HERE, VIEW_MODEL
from training.sheet_set import generate_sheet_set

_state = {}


def truth_of(meta):
    h, views = meta["heights"], meta["views"]
    types = Counter(v["view_type"] for v in views)
    titles = [v.get("title") or "" for v in views]
    truth = {}
    if types["SECTION"]:
        for k in ("COLUMN", "SHEAR_WALL"):
            truth[(k, "HEIGHT")] = {round(h["floor_to_floor"], 2)}
        truth[("WALL", "HEIGHT")] = {round(h["floor_to_floor"] - h["slab_thickness"], 2)}
    if any("VANOS" in t for t in titles):
        truth[("DOOR", "HEIGHT")] = {round(h["door_height"], 2)}
        truth[("WINDOW", "HEIGHT")] = {round(h["window_height"], 2)}
    beams = [v for v in views if v["view_type"] == "DETAIL" and (v.get("title") or "").startswith("SECCION")]
    if beams:
        truth[("BEAM", "HEIGHT")] = {round(v["height"], 2) for v in beams}
        truth[("BEAM", "THICKNESS")] = {round(v["width"], 2) for v in beams}
    footings = [v for v in views if v["view_type"] == "DETAIL" and "ZAPATA" in (v.get("title") or "")]
    if footings:
        truth[("FOOTING", "HEIGHT")] = {round(v["height"], 2) for v in footings}
    return truth


def evaluate_one(seed):
    if not _state:
        _state["extractor"] = FeatureExtractor()
        _state["view_model"] = joblib.load(VIEW_MODEL)
    with tempfile.TemporaryDirectory() as folder:
        path = generate_sheet_set(seed, folder, with_texts=True)
        with open(path.replace(".dxf", ".labels.json"), encoding="utf-8") as fh:
            meta = json.load(fh)
        doc = ezdxf.readfile(path)
        df, extraction = _state["extractor"].extract(doc)
        sheets, _, texts = detect(df, extraction["texts"], _state["view_model"],
                                  block_attribute_texts(doc, extraction["unit_factor"]), return_texts=True)
        suggestions = read_heights(doc, sheets, texts)
    truth = truth_of(meta)
    rows = []
    for key, right in truth.items():
        made = [s for s in suggestions if (s["elementClass"], s["parameter"]) == key]
        rows.append({"key": f"{key[0]} {key[1]}", "expected": True, "made": bool(made),
                     "right": bool(made) and all(any(abs(s["value"] - r) <= 0.01 for r in right) for s in made)})
    for s in suggestions:
        if (s["elementClass"], s["parameter"]) not in truth:
            rows.append({"key": f"{s['elementClass']} {s['parameter']}", "expected": False, "made": True,
                         "right": False})
    return rows


def main():
    projects = int(sys.argv[1]) if len(sys.argv) > 1 else 40
    processes = int(sys.argv[2]) if len(sys.argv) > 2 else 2
    with Pool(processes) as pool:
        results = pool.map(evaluate_one, [FIRST_SEED + k for k in range(projects)])
    summary = {}
    for rows in results:
        for r in rows:
            s = summary.setdefault(r["key"], {"expected": 0, "made": 0, "right": 0, "unexpected": 0})
            if r["expected"]:
                s["expected"] += 1
                s["made"] += r["made"]
                s["right"] += r["right"]
            else:
                s["unexpected"] += 1
    for s in summary.values():
        s["read"] = s["made"] / s["expected"] if s["expected"] else None
        s["right_when_read"] = s["right"] / s["made"] if s["made"] else None
    out = {"projects": projects, "by_parameter": dict(sorted(summary.items()))}
    os.makedirs(os.path.join(HERE, "results"), exist_ok=True)
    with open(os.path.join(HERE, "results", "heights_reading.json"), "w", encoding="utf-8") as fh:
        json.dump(out, fh, indent=2)
    print(json.dumps(out, indent=2))


if __name__ == "__main__":
    main()
