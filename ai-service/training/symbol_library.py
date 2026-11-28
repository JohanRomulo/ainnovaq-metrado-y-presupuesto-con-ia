import json
import math
import os
import re
import sys

import ezdxf
from ezdxf import bbox as ezbbox
from ezdxf import path as ezpath

from core.features import FeatureExtractor
from core.legends import LINE_TYPES, effective_linetype, read_legends, text_height

PROJECTS = [("PROYECTO_A", "proyecto_a"), ("PROYECTO_B", "proyecto_b"), ("PROYECTO_C", "proyecto_c"),
            ("PROYECTO_D", "proyecto_d"), ("PROYECTO_E", "proyecto_e")]
FLATTENING = 0.005


def project_of(path):
    name = os.path.basename(path).upper()
    return next((p for key, p in PROJECTS if key in name), re.sub(r"\W+", "_", name.lower())[:30])


def primitives(entity, depth=0):
    if entity.dxftype() == "INSERT" and depth < 4:
        for piece in entity.virtual_entities():
            yield from primitives(piece, depth + 1)
    else:
        yield entity


def serialize(entity, centre, f):
    cx, cy = centre
    P = lambda p: [round((p[0] - cx) * f, 4), round((p[1] - cy) * f, 4)]
    t = entity.dxftype()
    try:
        if t == "LINE":
            return {"type": "LINE", "a": P(entity.dxf.start), "b": P(entity.dxf.end)}
        if t == "CIRCLE":
            return {"type": "CIRCLE", "c": P(entity.dxf.center), "r": round(entity.dxf.radius * f, 4)}
        if t == "ARC":
            return {"type": "ARC", "c": P(entity.dxf.center), "r": round(entity.dxf.radius * f, 4),
                    "a0": round(entity.dxf.start_angle, 2), "a1": round(entity.dxf.end_angle, 2)}
        if t in ("TEXT", "MTEXT"):
            text = entity.plain_text() if t == "MTEXT" else entity.dxf.text
            height = entity.dxf.get("char_height" if t == "MTEXT" else "height", 0.1)
            return {"type": "TEXT", "text": text[:12], "h": round(height * f, 4), "p": P(entity.dxf.insert)}
        if t == "HATCH":
            paths = list(ezpath.from_hatch(entity))
            if not paths:
                return None
            points = [P(v) for v in paths[0].flattening(FLATTENING / f)]
            return {"type": "HATCH", "points": points} if len(points) >= 3 else None
        p = ezpath.make_path(entity)
        points = [P(v) for v in p.flattening(FLATTENING / f)]
        if len(points) < 2:
            return None
        closed = p.is_closed or (len(points) > 2 and math.dist(points[0], points[-1]) < 1e-4)
        return {"type": "POLYLINE", "points": points, "closed": closed}
    except Exception:
        return None


def collect(path, out_dir, unit_factor=1.0):
    doc = ezdxf.readfile(path)
    df, meta = FeatureExtractor(unit_factor=unit_factor).extract(doc)
    f = meta["unit_factor"]
    df["raw_linetype"] = [effective_linetype(doc, h.split(";")[0]) if t in LINE_TYPES else ""
                          for h, t in zip(df["handles"], df["candidate_type"])]
    texts = [dict(t, height=text_height(doc, t.get("handle"), f)) for t in meta.get("texts", [])]
    entries, _ = read_legends(df, texts)
    project = project_of(path)
    symbols = []
    for entry in entries:
        if not entry["elementClass"] or entry["kind"] not in ("BLOCK", "SHAPE"):
            continue
        handles = [h for i in entry["row"] for h in df.at[i, "handles"].split(";")]
        if entry["kind"] == "BLOCK":
            handles = [h for h in df.at[entry["symbol"], "handles"].split(";")]
        found = [doc.entitydb.get(h) for h in handles]
        pieces = [p for e in found if e is not None for p in primitives(e)]
        if not pieces:
            continue
        box = ezbbox.extents(pieces, fast=True)
        if not box.has_data:
            continue
        centre = (box.center.x, box.center.y)
        drawn = [s for s in (serialize(p, centre, f) for p in pieces) if s]
        if drawn:
            symbols.append({"project": project, "drawing": os.path.basename(path), "elementClass": entry["elementClass"],
                            "kind": entry["kind"], "key": str(entry["key"]), "description": entry["description"],
                            "size": round(max(box.size.x, box.size.y) * f, 3), "entities": drawn})
    os.makedirs(out_dir, exist_ok=True)
    out = os.path.join(out_dir, os.path.splitext(os.path.basename(path))[0] + ".json")
    with open(out, "w", encoding="utf-8") as fh:
        json.dump({"symbols": symbols}, fh, ensure_ascii=False)
    by_class = {}
    for s in symbols:
        by_class[s["elementClass"]] = by_class.get(s["elementClass"], 0) + 1
    print(f"{os.path.basename(path)} ({project}): {len(symbols)} symbols {by_class}", flush=True)
    return out


def merge(out_dir, library):
    symbols, seen = [], set()
    for name in sorted(os.listdir(out_dir)):
        if not name.endswith(".json") or os.path.join(out_dir, name) == library:
            continue
        with open(os.path.join(out_dir, name), encoding="utf-8") as fh:
            for s in json.load(fh)["symbols"]:
                key = (s["project"], s["elementClass"], json.dumps(s["entities"], sort_keys=True))
                if key not in seen:
                    seen.add(key)
                    symbols.append(s)
    with open(library, "w", encoding="utf-8") as fh:
        json.dump({"symbols": symbols}, fh, ensure_ascii=False)
    print(f"{len(symbols)} symbols -> {library}")


if __name__ == "__main__":
    if sys.argv[1] == "collect":
        collect(sys.argv[2], sys.argv[3], float(sys.argv[4]) if len(sys.argv) > 4 else 1.0)
    elif sys.argv[1] == "merge":
        merge(sys.argv[2], sys.argv[3])
    else:
        sys.exit("usage: python -m training.symbol_library collect DRAWING.dxf OUT_DIR [UNIT_FACTOR]\n"
                 "       python -m training.symbol_library merge OUT_DIR LIBRARY.json")
