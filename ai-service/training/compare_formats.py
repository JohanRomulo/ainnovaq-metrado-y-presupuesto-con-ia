import json
import os
import platform
import time

import joblib
import numpy as np
import onnxruntime as ort

from app.pipeline.analyze import analyze_document
from app.pipeline.drawing_file import read_document
from core.features import to_matrix
from training import nb

SAMPLE = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "tests", "data",
                      "plano_prueba.dxf")


def main():
    package = joblib.load(os.path.join(nb.MODELS, "element_model.joblib"))
    model, features = package["model"], package["columns"]
    session = ort.InferenceSession(os.path.join(nb.MODELS, "element_model.onnx"),
                                   providers=["CPUExecutionProvider"])
    name = session.get_inputs()[0].name
    split = nb.load_split()
    test = nb.load_elements(drawings=split.loc[split["set"] == "test", "drawing"])
    rows = []
    for _, part in test.groupby("drawing"):
        X = to_matrix(part, features)
        t0 = time.perf_counter()
        p_joblib = model.predict_proba(X)
        t1 = time.perf_counter()
        p_onnx = session.run(None, {name: X.astype(np.float32)})[1]
        t2 = time.perf_counter()
        rows.append((len(X), t1 - t0, t2 - t1, int((p_joblib.argmax(1) != p_onnx.argmax(1)).sum()),
                     float(np.abs(p_joblib - p_onnx).max())))
    count, joblib_s, onnx_s, differing, max_diff = map(np.array, zip(*rows))

    doc = read_document(SAMPLE)
    analyze_document(doc, package)
    t0 = time.perf_counter()
    analysis = analyze_document(read_document(SAMPLE), package)
    sample_seconds = time.perf_counter() - t0

    out = {"model_version": package["version"], "drawings": len(rows), "candidates": int(count.sum()),
           "candidates_per_drawing": float(count.mean()),
           "joblib_ms_per_drawing": {"mean": 1000 * float(joblib_s.mean()), "p95": 1000 * float(np.percentile(joblib_s, 95))},
           "onnx_ms_per_drawing": {"mean": 1000 * float(onnx_s.mean()), "p95": 1000 * float(np.percentile(onnx_s, 95))},
           "same_class": 1 - float(differing.sum() / count.sum()), "differing_candidates": int(differing.sum()),
           "max_probability_difference": float(max_diff.max()),
           "sample_drawing": {"candidates": analysis["candidateCount"], "seconds": round(sample_seconds, 3)},
           "threads": nb.THREADS, "python": platform.python_version()}
    with open(os.path.join(nb.MODELS, "format_comparison.json"), "w", encoding="utf-8") as fh:
        json.dump(out, fh, indent=2)
    print(json.dumps(out, indent=2))


if __name__ == "__main__":
    main()
