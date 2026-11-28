import math
import time
from pathlib import Path

import joblib
import numpy as np

from .features import FeatureExtractor, to_matrix
from .taxonomy import CLASSES, MODEL_OUTPUT
from .timing import Laps

DEFAULT_THRESHOLDS = {"ok": 0.80, "review": 0.50}


WALL_THICKNESS = (0.06, 0.45)
COLUMN_SIDE = (0.12, 1.20)


def _number(row, name):
    v = row.get(name, float("nan"))
    try:
        v = float(v)
    except (TypeError, ValueError):
        return float("nan")
    return v


def is_triangle(row):
    if not _number(row, "closed") or _number(row, "has_curves") == 1:
        return False
    box = row["length"] * row["width"]
    area = _number(row, "area")
    return box > 0 and area > 0 and _number(row, "vertex_count") <= 4 and 0.4 <= area / box <= 0.6


def impossible_shape(row):
    c = row["element_class"]
    shape_thickness = _number(row, "shape_thickness")
    if c in ("WALL", "RETAINING_WALL", "COLUMN", "SHEAR_WALL", "FOOTING", "BEAM") and is_triangle(row):
        return "Forma imposible para " + ARTICLE[c] + ": es un triángulo"
    if c in ("WALL", "RETAINING_WALL"):
        if shape_thickness == shape_thickness and shape_thickness > WALL_THICKNESS[1]:
            return "Forma imposible para un muro: no es una franja de espesor parejo"
        thickness = shape_thickness if shape_thickness == shape_thickness else row["wall_thickness"]
        if c == "WALL" and thickness < WALL_THICKNESS[0]:
            return "Muy delgado para muro"
    if c == "COLUMN" and 0 < row["width"] < COLUMN_SIDE[0]:
        return "Muy delgada para columna"
    return ""


ARTICLE = {"WALL": "un muro", "RETAINING_WALL": "un muro de contención", "COLUMN": "una columna",
           "SHEAR_WALL": "una placa", "FOOTING": "una zapata", "BEAM": "una viga"}


def geometric_warning(row):
    c, length = row["element_class"], row["length"]
    impossible = impossible_shape(row)
    if impossible:
        return impossible
    if c == "COLUMN" and length > 1.2:
        return "Muy larga para columna: ¿es placa?"
    if c == "SHEAR_WALL" and length < 0.6:
        return "Muy corta para placa: ¿es columna?"
    closed_shape = _number(row, "shape_thickness") == _number(row, "shape_thickness")
    if c in ("WALL", "RETAINING_WALL") and not closed_shape and row["wall_thickness"] > WALL_THICKNESS[1]:
        return "Espesor de muro fuera de lo habitual"
    if c == "DOOR" and not (0.5 <= length <= 2.6):
        return "Ancho de puerta fuera de rango"
    if c == "WINDOW" and not (0.3 <= length <= 6.0):
        return "Ancho de ventana fuera de rango"
    if c == "FOOTING" and not (0.6 <= length <= 5.0):
        return "Zapata con medidas fuera de rango"
    if c in ("OUTLET", "SWITCH", "LIGHT_POINT") and length > 1.0:
        return "Símbolo demasiado grande"
    if c != "OTHER" and row.get("dist_outside_building", 0) > 1.5:
        return "Está fuera del edificio: ¿es leyenda o detalle?"
    return ""


PLAN_AREA = {"COLUMN", "SHEAR_WALL", "FOOTING", "FLOOR", "SLAB", "ROOF_COVER"}
LINEAR = {"WALL", "BEAM", "STRIP_FOUNDATION", "RETAINING_WALL", "FOUNDATION_BEAM", "PLINTH", "RAILING"}
PIPES = {"COLD_WATER_PIPE", "HOT_WATER_PIPE", "DRAIN_PIPE", "ELECTRICAL_CONDUIT", "GAS_PIPE"}
OPENINGS = {"DOOR", "WINDOW"}


def base_quantity(row):
    c = row["element_class"]
    if c in PLAN_AREA:
        return round(row["area"] if row["area"] > 0 else row["length"] * row["width"], 4), "m2"
    if c in LINEAR:
        length = row["pair_overlap"] if row["candidate_type"] == "LINE_PAIR" else row["length"]
        return round(length, 3), "m"
    if c in PIPES:
        length = row["perimeter"] if row["perimeter"] > 0 else row["length"]
        if row["candidate_type"] == "ARC":
            length = row["radius"] * math.radians(row["arc_span"])
        return round(length, 3), "m"
    if c in OPENINGS:
        return round(row["length"], 3), "m"
    if c in ("OTHER", UNKNOWN):
        return 0.0, None
    return 1.0, "und"


UNKNOWN = "UNKNOWN"
SPECIALTIES = ("STRUCTURES", "ARCHITECTURE", "PLUMBING", "ELECTRICAL")


def load_model(path):
    path = Path(path)
    if not path.is_dir():
        return joblib.load(path)
    models = {}
    for file in sorted(path.glob("element_model_*.joblib")):
        package = joblib.load(file)
        models[package["specialty"]] = package
    if not models:
        raise FileNotFoundError(f"no element_model_<specialty>.joblib in {path}")
    first = next(iter(models.values()))
    return {"by_specialty": models, "columns": first["columns"], "thresholds": first["thresholds"],
            "version": f"v4 {first['version']}"}


def unknown_group(row):
    if row["candidate_type"] == "BLOCK" and row["block"]:
        return f"BLOCK:{row['block']}"
    size = sorted((round(float(row["length"]), 2), round(float(row["width"]), 2)), reverse=True)
    return f"{row['candidate_type']}:{size[0]:.2f}x{size[1]:.2f}:{row['layer']}"


SHARED = {"ARCHITECTURE": {"STRUCTURES": ("COLUMN", "SHEAR_WALL", "BEAM")}}


def decide(df, meta, package, specialties, present=()):
    laps = Laps("decide")
    by_specialty, X = package["by_specialty"], meta["matrix"]
    proba = meta.setdefault("specialty_probabilities", {})
    for s, p in by_specialty.items():
        if s not in proba:
            proba[s] = (np.array([str(c) for c in p["model"].classes_]), p["model"].predict_proba(X))
            laps.mark(f"predict_{s}")
    rows = np.arange(len(df))

    def best(s):
        classes, P = proba[s]
        order = np.argsort(-P, 1)
        return classes, P, order

    sure = np.stack([proba[s][1][:, proba[s][0] != "OTHER"].max(1) for s in by_specialty], 1)
    fallback = np.array(list(by_specialty))[sure.argmax(1)]
    chosen = np.array([s if s in by_specialty else f for s, f in zip(specialties, fallback)], dtype=object)
    cls, conf = np.empty(len(df), object), np.zeros(len(df))
    alt = [[np.empty(len(df), object), np.zeros(len(df))] for _ in range(2)]
    spec_of = chosen.copy()
    for s in by_specialty:
        idx = rows[chosen == s]
        if not len(idx):
            continue
        classes, P, order = best(s)
        cls[idx], conf[idx] = classes[order[idx, 0]], P[idx, order[idx, 0]]
        for k in range(2):
            alt[k][0][idx], alt[k][1][idx] = classes[order[idx, k + 1]], P[idx, order[idx, k + 1]]
        for m in by_specialty:
            if m == s:
                continue
            classes_m, P_m, order_m = best(m)
            top, p_top = classes_m[order_m[idx, 0]], P_m[idx, order_m[idx, 0]]
            sure = by_specialty[m]["thresholds"]["ok"]
            pick = (cls[idx] == "OTHER") & (top != "OTHER") & (p_top >= sure)
            take = idx[pick]
            alt[0][0][take], alt[0][1][take] = "OTHER", conf[take]
            cls[take], conf[take] = top[pick], p_top[pick]
            spec_of[take] = m
    df["element_class"], df["confidence"] = cls, conf.round(3)
    for k in range(2):
        df[f"alternative_{k + 1}"], df[f"alternative_{k + 1}_confidence"] = alt[k][0], alt[k][1].round(3)
    df["specialty"] = spec_of
    df["warning"] = df.apply(geometric_warning, axis=1)
    status = np.empty(len(df), object)
    new = np.zeros(len(df), bool)
    for s in by_specialty:
        idx = rows[spec_of == s]
        if not len(idx):
            continue
        t = by_specialty[s]["thresholds"]
        c = conf[idx]
        status[idx] = np.where((c >= t["ok"]) & (df["warning"].to_numpy()[idx] == ""), "OK",
                               np.where(c >= t["review"], "REVIEW", np.where(c >= t["unknown"], "DOUBTFUL", UNKNOWN)))
        novelty = by_specialty[s].get("novelty")
        if novelty is not None and np.isfinite(t.get("novelty", np.inf)):
            measured = idx[(cls[idx] != "OTHER") & (c < t["ok"])]
            if len(measured):
                new[measured] = novelty.ratio(df.iloc[measured], cls[measured]) > t["novelty"]
    status[new] = UNKNOWN
    unknown = status == UNKNOWN
    guessed = df.loc[unknown, "element_class"].to_numpy()
    guessed_confidence = df.loc[unknown, "confidence"].to_numpy(dtype=float)
    df.loc[unknown, "alternative_2"] = df.loc[unknown, "alternative_1"]
    df.loc[unknown, "alternative_2_confidence"] = df.loc[unknown, "alternative_1_confidence"]
    df.loc[unknown, "alternative_1"], df.loc[unknown, "alternative_1_confidence"] = guessed, guessed_confidence
    df.loc[unknown, "element_class"] = UNKNOWN
    df.loc[unknown, "warning"] = [
        f"La forma no se parece a ningún elemento «{CLASSES[g][1]}» conocido: clasifícalo" if n
        else f"La IA no reconoce este elemento (confianza {c:.0%}): clasifícalo"
        for g, c, n in zip(guessed, guessed_confidence, new[unknown])]
    df["review_status"] = status
    df["unknown_group"] = [unknown_group(r) if u else None for r, u in zip(df.to_dict("records"), unknown)]
    quantities = df.apply(base_quantity, axis=1)
    df["base_quantity"] = [q for q, _ in quantities]
    df["base_unit"] = [u for _, u in quantities]
    laps.mark("choose_class")
    return df


def predict(path_or_doc, package, extractor=None, narrow=None):
    extractor = extractor or FeatureExtractor()
    t0 = time.time()
    df, meta = extractor.extract(path_or_doc)
    extraction_seconds = time.time() - t0
    if narrow is not None and not df.empty:
        laps = Laps("predict")
        df = narrow(df, meta)
        laps.mark("narrow")
    if df.empty:
        return df, meta
    if "by_specialty" in package:
        meta["matrix"] = to_matrix(df, package["columns"])
        decide(df, meta, package, [None] * len(df))
        df.insert(0, "id", [f"E{k:05d}" for k in range(len(df))])
        meta.update({"extraction_seconds": round(extraction_seconds, 2), "total_seconds": round(time.time() - t0, 2),
                     "model_version": package.get("version", ""), "classes": None, "probabilities": None})
        return df, meta
    model, columns = package["model"], package["columns"]
    thresholds = package.get("thresholds", DEFAULT_THRESHOLDS)
    P = model.predict_proba(to_matrix(df, columns))
    classes = np.array([MODEL_OUTPUT.get(str(c), str(c)) for c in model.classes_])
    order = np.argsort(-P, 1)
    rows = np.arange(len(df))
    df["element_class"] = classes[order[:, 0]]
    df["confidence"] = P[rows, order[:, 0]].round(3)
    df["alternative_1"] = classes[order[:, 1]]
    df["alternative_1_confidence"] = P[rows, order[:, 1]].round(3)
    df["alternative_2"] = classes[order[:, 2]]
    df["alternative_2_confidence"] = P[rows, order[:, 2]].round(3)
    df["warning"] = df.apply(geometric_warning, axis=1)
    df["review_status"] = np.where((df["confidence"] >= thresholds["ok"]) & (df["warning"] == ""), "OK",
                                   np.where(df["confidence"] >= thresholds["review"], "REVIEW", "DOUBTFUL"))
    quantities = df.apply(base_quantity, axis=1)
    df["base_quantity"] = [q for q, _ in quantities]
    df["base_unit"] = [u for _, u in quantities]
    df.insert(0, "id", [f"E{k:05d}" for k in range(len(df))])
    meta.update({"extraction_seconds": round(extraction_seconds, 2), "total_seconds": round(time.time() - t0, 2),
                 "model_version": package.get("version", ""),
                 "classes": [str(c) for c in classes], "probabilities": P})
    return df, meta
