import sys
import time
from collections import Counter

from app.main import MODEL_PATH, VIEW_MODEL_PATH
from app.pipeline import analyze as pipeline
from app.pipeline.drawing_file import UNIT_FACTORS, read_document
from core.inference import load_model
from core.sheets import frames_unit

import joblib


def summary(elements):
    unknown = [e for e in elements if e["elementClass"] == "UNKNOWN"]
    strokes = sum(1 for e in elements if (e.get("warning") or "").startswith("Trazo suelto"))
    layers = Counter(e.get("sourceLayer") for e in unknown).most_common(5)
    return {"elementos": len(elements), "no reconocidos": len(unknown),
            "grupos": len({e.get("unknownGroup") or e["id"] for e in unknown}), "trazos apartados": strokes,
            "capas con más": layers}


def main(path):
    model, view_model = load_model(MODEL_PATH), joblib.load(VIEW_MODEL_PATH)
    doc = read_document(path)
    unit = frames_unit(doc, UNIT_FACTORS)
    factor = UNIT_FACTORS[unit] if unit else None
    regroup = pipeline.regroup
    t0 = time.time()
    pipeline.regroup = lambda elements: elements
    before = pipeline.analyze_document(doc, model, factor, view_model=view_model)
    print("antes:", summary(before["elements"]), f"{time.time() - t0:.0f} s", flush=True)
    pipeline.regroup = regroup
    t0 = time.time()
    after = regroup(before["elements"])
    print("después:", summary(after), f"{time.time() - t0:.1f} s", flush=True)


if __name__ == "__main__":
    main(sys.argv[1])
