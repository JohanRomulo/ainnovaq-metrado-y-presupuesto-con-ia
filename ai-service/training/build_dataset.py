import argparse
import json
import os
import shutil
import tempfile
import time
from multiprocessing import Pool

import ezdxf
import pandas as pd

from core.features import FeatureExtractor
from core.taxonomy import CLASSES
from core.view_features import view_features
from training import generator
from training.sheet_set import generate_sheet_set

DROPPED = ["handles", "outline"]

_extractor = None


def file_kind(seed, multi_share, sheet_set_share):
    h = (seed * 7919) % 100
    if h < sheet_set_share * 100:
        return "sheet_set"
    if h < (sheet_set_share + multi_share) * 100:
        return "multi"
    return "single"


def label_drawing(args):
    global _extractor
    if _extractor is None:
        _extractor = FeatureExtractor()
    seed, folder, options = args
    options = dict(options)
    multi_share = options.pop("multi_share", 0)
    sheet_set_share = options.pop("sheet_set_share", 0)
    scale = options.pop("scale", 1.0)
    mode = options.pop("mode", None) or file_kind(seed, multi_share, sheet_set_share)
    make = {"single": generator.generate, "multi": generator.generate_multi, "sheet_set": generate_sheet_set}[mode]
    path = make(seed, folder, **options)
    labels_path = path.replace(".dxf", ".labels.json")
    with open(labels_path, encoding="utf-8") as fh:
        meta = json.load(fh)
    doc = ezdxf.readfile(path)
    if scale != 1.0:
        for e in doc.modelspace():
            try:
                e.scale_uniform(scale)
            except Exception:
                pass
    df, extraction = _extractor.extract(doc)
    os.remove(path)
    os.remove(labels_path)
    if df.empty:
        return df, pd.DataFrame()
    labels = meta["labels"]
    entity_views = meta.get("entity_views", {})
    views = meta.get("views", [])

    def view_of(handles):
        found = [entity_views[h] for h in handles.split(";") if h in entity_views]
        return max(set(found), key=found.count) if found else None

    def label_of(handles):
        classes = [labels[h] for h in handles.split(";") if h in labels]
        if not classes:
            return None, 0
        top = max(set(classes), key=classes.count)
        return top, int(len(set(classes)) == 1)

    result = df["handles"].map(label_of)
    df["label"] = [a for a, _ in result]
    df["label_is_pure"] = [b for _, b in result]
    df["view_index"] = df["handles"].map(view_of)
    df["view_type"] = df["view_index"].map(lambda v: None if v is None or v != v else views[int(v)]["view_type"])
    df["specialty"] = df["view_index"].map(lambda v: None if v is None or v != v else views[int(v)].get("specialty"))
    drawing_info = {"file_kind": mode, "drawing": os.path.basename(path), "seed": seed,
                    "sheet_kind": meta["sheet_kind"], "layer_style": meta["layer_style"], "scale": scale}
    for k, v in drawing_info.items():
        df[k] = v
    df = df.dropna(subset=["label"])

    view_rows = []
    texts_by_view = {}
    for t in extraction.get("texts", []):
        if t["handle"] in entity_views:
            texts_by_view.setdefault(entity_views[t["handle"]], []).append(t)
    for index, view in enumerate(views):
        members = df[df["view_index"] == index]
        texts = texts_by_view.get(index, [])
        if members.empty and not texts:
            continue
        row = {"view_index": index, "view_type": view["view_type"], "title": view.get("title"),
               "candidate_count": len(members), **drawing_info}
        row.update(view_features(members, texts))
        view_rows.append(row)
    return df.drop(columns=DROPPED), pd.DataFrame(view_rows)


def build(seeds, processes=2, **options):
    folder = tempfile.mkdtemp(prefix="ainnovaq_drawings_")
    try:
        with Pool(processes) as pool:
            parts = pool.map(label_drawing, [(s, folder, options) for s in seeds], chunksize=4)
    finally:
        shutil.rmtree(folder, ignore_errors=True)
    elements = [e for e, _ in parts if not e.empty]
    views = [v for _, v in parts if not v.empty]
    return (pd.concat(elements, ignore_index=True) if elements else pd.DataFrame(),
            pd.concat(views, ignore_index=True) if views else pd.DataFrame())


SPECIALTIES = ["STRUCTURES", "ARCHITECTURE", "PLUMBING", "ELECTRICAL"]
MINIMUM = {1: 2000, 2: 800}
ONE_PER_SHEET = {"PANEL_BOARD", "WATER_HEATER", "DOORBELL", "GROUNDING", "GAS_POINT", "WATER_TANK", "URINAL"}
ONE_PER_SHEET_MINIMUM = 300
BALANCE_SEED = 200000
BALANCE_BATCH = 40
KIND_OF = {**dict.fromkeys(["FOOTING", "STRIP_FOUNDATION", "FOUNDATION_BEAM", "PLINTH", "RETAINING_WALL"],
                           "STRUCT_FOUNDATION"),
           **dict.fromkeys(["COLUMN", "SHEAR_WALL", "BEAM", "SLAB", "STAIRS", "WATER_TANK"], "STRUCT_FORMWORK"),
           **{c: {"ARCHITECTURE": "ARCH", "PLUMBING": "PLUMB", "ELECTRICAL": "ELEC"}[s]
              for c, (s, _) in CLASSES.items() if s in ("ARCHITECTURE", "PLUMBING", "ELECTRICAL")}}


def priorities():
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "docs", "clases.json")
    with open(path, encoding="utf-8") as fh:
        return {c["code"]: c["priority"] for c in json.load(fh)["classes"] if c.get("priority")}


def by_specialty(df):
    df = df[df["specialty"].notna()].copy()
    df["drawn_class"] = df["label"]
    own = [CLASSES.get(label, (None,))[0] == specialty for label, specialty in zip(df["label"], df["specialty"])]
    df["label"] = df["label"].where(own, "OTHER")
    return df


def shortfall(df, minimum):
    counts = df[df["label"] != "OTHER"]["label"].value_counts()
    return {c: n - int(counts.get(c, 0)) for c, n in minimum.items() if counts.get(c, 0) < n}


def build_v4(output_dir, drawings, processes, max_rounds=80):
    os.makedirs(output_dir, exist_ok=True)
    t0 = time.time()
    elements, _ = build(range(drawings), processes, multi_share=0.15, sheet_set_share=0.35)
    parts = [by_specialty(elements)]
    print(f"base: {len(parts[0]):,} candidates of {drawings} files ({time.time() - t0:.0f} s)", flush=True)
    minimum = {c: ONE_PER_SHEET_MINIMUM if c in ONE_PER_SHEET else MINIMUM[p]
               for c, p in priorities().items() if c in KIND_OF}
    seed, rounds, balancing = BALANCE_SEED, 0, {}
    while rounds < max_rounds:
        missing = shortfall(pd.concat(parts, ignore_index=True), minimum)
        if not missing:
            break
        need = {}
        for c, n in missing.items():
            need[KIND_OF[c]] = need.get(KIND_OF[c], 0) + n / minimum[c]
        kind = max(need, key=need.get)
        part, _ = build(range(seed, seed + BALANCE_BATCH), processes, mode="single", kind=kind, boost=True)
        part = by_specialty(part)
        part["file_kind"] = "balance"
        parts.append(part)
        balancing[kind] = balancing.get(kind, 0) + BALANCE_BATCH
        seed += BALANCE_BATCH
        rounds += 1
        print(f"  balance {rounds}: {BALANCE_BATCH} x {kind} for {sorted(c for c in missing if KIND_OF[c] == kind)}",
              flush=True)
    data = pd.concat(parts, ignore_index=True)
    summary = {"drawings": drawings, "balancing_sheets": balancing, "seconds": round(time.time() - t0),
               "still_short": shortfall(data, minimum), "candidates": {}}
    for specialty in SPECIALTIES:
        part = data[data["specialty"] == specialty]
        part.to_parquet(os.path.join(output_dir, f"elements_v4_{specialty}.parquet"), index=False)
        summary["candidates"][specialty] = {k: int(v) for k, v in part["label"].value_counts().items()}
        print(f"{specialty}: {len(part):,} candidates", flush=True)
    with open(os.path.join(output_dir, "summary_v4.json"), "w", encoding="utf-8") as fh:
        json.dump(summary, fh, indent=1)
    print(f"done in {time.time() - t0:.0f} s -> {output_dir}", flush=True)
    return summary


EXTRA_TESTS = {
    "B_unseen_layer_names": (range(100000, 100150), {"test": True, "multi_share": 0.15, "sheet_set_share": 0.35}),
    "C_geometry_only": (range(110000, 110150), {"layer_style": "all_zero", "block_style": "anonymous",
                                                 "with_texts": False, "multi_share": 0.15}),
    "D_projects_with_sheets": (range(120000, 120060), {"mode": "sheet_set"}),
    "R_scale_0.8": (range(130000, 130060), {"mode": "single", "scale": 0.8}),
    "R_scale_1.25": (range(130000, 130060), {"mode": "single", "scale": 1.25}),
    "R_scale_1.5": (range(130000, 130060), {"mode": "single", "scale": 1.5}),
}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("output_dir")
    ap.add_argument("--drawings", type=int, default=1500)
    ap.add_argument("--processes", type=int, default=2)
    ap.add_argument("--multi-share", type=float, default=0.15, help="share of files with several plans")
    ap.add_argument("--sheet-set-share", type=float, default=0.35, help="share of projects with framed sheets")
    ap.add_argument("--extra-scale", type=float, default=1.0, help="share of the extra test seeds to build")
    ap.add_argument("--v4", action="store_true", help="the four datasets by specialty of stage E")
    a = ap.parse_args()
    if a.v4:
        build_v4(a.output_dir, a.drawings, a.processes)
        return
    os.makedirs(a.output_dir, exist_ok=True)
    t0 = time.time()
    elements, views = build(range(a.drawings), a.processes, multi_share=a.multi_share,
                            sheet_set_share=a.sheet_set_share)
    elements.to_parquet(os.path.join(a.output_dir, "elements_v2.parquet"), index=False)
    views.to_parquet(os.path.join(a.output_dir, "views_v2.parquet"), index=False)
    print(f"elements: {len(elements):,} candidates of {elements['drawing'].nunique()} drawings; "
          f"views: {len(views):,} ({time.time() - t0:.0f} s)", flush=True)
    parts = []
    for name, (seeds, options) in EXTRA_TESTS.items():
        seeds = list(seeds)[: max(1, int(len(seeds) * a.extra_scale))]
        test, _ = build(seeds, a.processes, **options)
        test["test_set"] = name
        parts.append(test)
        print(f"  {name}: {len(test):,} candidates of {test['drawing'].nunique()} drawings", flush=True)
    pd.concat(parts, ignore_index=True).to_parquet(os.path.join(a.output_dir, "extra_tests_v2.parquet"), index=False)
    print(f"done in {time.time() - t0:.0f} s -> {a.output_dir}", flush=True)


if __name__ == "__main__":
    main()
