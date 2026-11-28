import csv
import json
import os
import threading
from datetime import datetime, timezone

from core.inference import predict
from core.taxonomy import CLASS_LIST

from .analyze import extractor_for

_lock = threading.Lock()


SHAPES_FILE = "shape_corrections.csv"
FEEDBACK_VERSION = 2


def record_corrections(doc, model, unit_factor, mappings, corrections, path, source) -> dict:
    df, _ = predict(doc, model, extractor_for(unit_factor, mappings))
    by_handles = {} if df.empty else {frozenset(h.split(";")): i for i, h in enumerate(df["handles"])}
    columns = list(model["columns"])
    now = datetime.now(timezone.utc).isoformat(timespec="seconds")
    rows, shapes, skipped = [], [], []
    for c in corrections:
        index = by_handles.get(frozenset(c.get("handles") or ()))
        if index is None or c["elementClass"] not in CLASS_LIST:
            skipped.append(c.get("handles") or [])
            continue
        candidate = df.iloc[index]
        if c.get("outline") and c.get("proposedOutline"):
            shapes.append({"handles": ";".join(c["handles"]), "candidate_type": candidate["candidate_type"],
                           "label": c["elementClass"], "proposed_class": c.get("proposedClass") or "",
                           "proposed_outline": json.dumps(c["proposedOutline"]), "outline": json.dumps(c["outline"]),
                           "source": source, "date": now, "model_version": model.get("version", "")})
        row = {col: candidate.get(col) for col in columns}
        row.update({"candidate_type": candidate["candidate_type"], "label": c["elementClass"],
                    "proposed_class": c.get("proposedClass") or "", "handles": ";".join(c["handles"]),
                    "origin": "correction", "source": source, "date": now,
                    "model_version": model.get("version", ""),
                    "feedback_version": FEEDBACK_VERSION, "specialty": candidate.get("specialty") or ""})
        rows.append(row)
    if rows:
        _append(path, rows)
    if shapes:
        _append(os.path.join(os.path.dirname(path), SHAPES_FILE), shapes)
    return {"recorded": len(rows), "skipped": skipped, "shapesRecorded": len(shapes)}


def _append(path, rows):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    fields = list(rows[0].keys())
    with _lock:
        if os.path.exists(path) and os.path.getsize(path) > 0:
            with open(path, newline="", encoding="utf-8") as fh:
                header = next(csv.reader(fh), [])
            if header != fields:
                stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%S")
                os.replace(path, f"{os.path.splitext(path)[0]}.until-{stamp}.csv")
        new = not os.path.exists(path)
        with open(path, "a", newline="", encoding="utf-8") as fh:
            writer = csv.DictWriter(fh, fieldnames=fields)
            if new:
                writer.writeheader()
            writer.writerows(rows)
