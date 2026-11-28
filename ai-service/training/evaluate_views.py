import json
import os
import sys
import tempfile
from collections import Counter
from multiprocessing import Pool

import ezdxf
import joblib

from core.features import FeatureExtractor
from core.sheets import block_attribute_texts, detect
from training import generator
from training.sheet_set import generate_sheet_set

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VIEW_MODEL = os.path.join(HERE, "models", "v2", "view_model.joblib")
MAKERS = {"single": generator.generate, "multi": generator.generate_multi, "sheet_set": generate_sheet_set}
FIRST_SEED = 50_000

_state = {}


def evaluate_one(args):
    kind, seed = args
    if not _state:
        _state["extractor"] = FeatureExtractor()
        _state["view_model"] = joblib.load(VIEW_MODEL)
    with tempfile.TemporaryDirectory() as folder:
        path = MAKERS[kind](seed, folder)
        with open(path.replace(".dxf", ".labels.json"), encoding="utf-8") as fh:
            truth = json.load(fh)
        doc = ezdxf.readfile(path)
        df, meta = _state["extractor"].extract(doc)
        sheets, view_of = detect(df, meta["texts"], _state["view_model"],
                                 block_attribute_texts(doc, meta["unit_factor"]))
    entity_views = truth.get("entity_views", {})
    true_views = truth.get("views", [])

    def true_view(handles):
        found = [entity_views[h] for h in handles.split(";") if h in entity_views]
        return max(set(found), key=found.count) if found else -1

    true = [true_view(h) for h in df["handles"]]
    detected = list(view_of)
    flat = [v for s in sheets for v in s["views"]]
    owner = {}
    for d in set(detected):
        members = [t for t, x in zip(true, detected) if x == d]
        owner[d] = Counter(members).most_common(1)[0][0]
    with_view = [(t, d) for t, d in zip(true, detected) if t >= 0]
    right = sum(1 for t, d in with_view if owner.get(d) == t)
    found, types_right, types_total = 0, 0, 0
    sizes = Counter(t for t in true if t >= 0)
    confusion = Counter()
    for v, size in sizes.items():
        if size < 3:
            continue
        in_detected = Counter(d for t, d in zip(true, detected) if t == v)
        d, k = in_detected.most_common(1)[0]
        share_of_true = k / size
        share_of_detected = k / max(1, sum(1 for x in detected if x == d))
        if d >= 0 and share_of_true >= 0.8 and share_of_detected >= 0.8:
            found += 1
            types_total += 1
            predicted = flat[d]["viewType"]
            actual = true_views[v]["view_type"]
            types_right += int(predicted == actual)
            confusion[(actual, predicted)] += 1
    result = {"kind": kind, "seed": seed, "candidates": len(with_view), "right": right,
              "true_views": sum(1 for s in sizes.values() if s >= 3), "found": found, "detected_views": len(flat),
              "types_right": types_right, "types_total": types_total,
              "confusion": {f"{a}->{b}": c for (a, b), c in confusion.items() if a != b}}
    if kind == "sheet_set":
        codes = sorted(s["code"] for s in truth["sheets"])
        result.update({"true_sheets": len(codes), "detected_sheets": len(sheets),
                       "codes_right": len(set(codes) & {s["code"] for s in sheets})})
    return result


def summarize(rows):
    out = {}
    for kind in MAKERS:
        part = [r for r in rows if r["kind"] == kind]
        if not part:
            continue
        s = {"drawings": len(part),
             "candidates_in_right_view": sum(r["right"] for r in part) / max(1, sum(r["candidates"] for r in part)),
             "views_found": sum(r["found"] for r in part) / max(1, sum(r["true_views"] for r in part)),
             "true_views": sum(r["true_views"] for r in part), "detected_views": sum(r["detected_views"] for r in part),
             "view_type_accuracy": sum(r["types_right"] for r in part) / max(1, sum(r["types_total"] for r in part))}
        if kind == "sheet_set":
            s["sheets_found"] = sum(r["detected_sheets"] == r["true_sheets"] for r in part) / len(part)
            s["codes_read"] = sum(r["codes_right"] for r in part) / max(1, sum(r["true_sheets"] for r in part))
        errors = Counter()
        for r in part:
            errors.update(r["confusion"])
        s["type_errors"] = dict(errors.most_common(8))
        out[kind] = s
    return out


def main():
    per_kind = int(sys.argv[1]) if len(sys.argv) > 1 else 20
    processes = int(sys.argv[2]) if len(sys.argv) > 2 else 2
    jobs = [(kind, FIRST_SEED + k) for kind in MAKERS for k in range(per_kind)]
    with Pool(processes) as pool:
        rows = pool.map(evaluate_one, jobs)
    summary = summarize(rows)
    worst = sorted(rows, key=lambda r: r["right"] / max(1, r["candidates"]))[:8]
    summary["worst"] = [{k: r[k] for k in ("kind", "seed", "candidates", "right", "true_views", "found",
                                           "detected_views")} for r in worst]
    os.makedirs(os.path.join(HERE, "results"), exist_ok=True)
    with open(os.path.join(HERE, "results", "views_detection.json"), "w", encoding="utf-8") as fh:
        json.dump(summary, fh, indent=2)
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
