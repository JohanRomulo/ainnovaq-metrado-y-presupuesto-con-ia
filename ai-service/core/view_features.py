import math
import re

import numpy as np

from .features import CANDIDATE_TYPES, LAYER_DISCIPLINE

TEXT_KEYWORDS = {
    "kw_plan": re.compile(r"\bPLANTA\b|DISTRIBUCION"),
    "kw_section": re.compile(r"\bCORTE\b|SECCION"),
    "kw_elevation": re.compile(r"ELEVACION|FACHADA"),
    "kw_detail": re.compile(r"DETALLE"),
    "kw_schedule": re.compile(r"CUADRO|LEYENDA|SIMBOLOGIA"),
    "kw_scale": re.compile(r"\bESC\b|ESCALA"),
    "kw_level": re.compile(r"\bNPT\b|\bNTT\b|\bNFP\b|\bNFZ\b"),
    "kw_room": re.compile(r"SALA|COMEDOR|DORM|COCINA|BANO|SSHH|ESTUDIO|HALL|LAVANDERIA|PATIO"),
    "kw_dimension": re.compile(r"^[+-]?\d+[,]?\d*$"),
    "kw_rebar": re.compile(r"\d/\d|@|\bDIAM\b"),
    "kw_arch": re.compile(r"ARQUITECTURA"),
    "kw_struct": re.compile(r"ESTRUCTURA|ENCOFRADO|ALIGERADO|VIGA|COLUMNA"),
    "kw_foundation": re.compile(r"CIMENTACION|ZAPATA|CIMIENTO"),
    "kw_elec": re.compile(r"ELECTRICA|ALUMBRADO|TOMACORRIENTE|IIEE|TABLERO"),
    "kw_plumb": re.compile(r"SANITARIA|AGUA|DESAGUE|IISS"),
    "kw_title_block": re.compile(r"LAMINA|PROYECTO|FECHA"),
}
HINT_GROUPS = {
    "hint_structure": ["COLUMN", "SHEAR_WALL", "BEAM", "FOOTING", "STRIP_FOUNDATION", "RETAINING_WALL"],
    "hint_architecture": ["WALL", "DOOR", "WINDOW", "FLOOR"],
    "hint_electrical": ["OUTLET", "SWITCH", "LIGHT_POINT", "PANEL_BOARD", "ELECTRICAL_CONDUIT"],
    "hint_plumbing": ["TOILET", "SINK", "SHOWER", "DRAIN_OR_CLEANOUT", "COLD_WATER_PIPE", "HOT_WATER_PIPE",
                      "DRAIN_PIPE"],
}


def view_features(candidates, texts):
    f = {}
    xs = list(candidates["cx"]) + [t["x"] for t in texts]
    ys = list(candidates["cy"]) + [t["y"] for t in texts]
    width = (max(xs) - min(xs)) if xs else 0.0
    height = (max(ys) - min(ys)) if ys else 0.0
    f["width"] = width
    f["height"] = height
    f["log_area"] = math.log10(max(width * height, 1e-4))
    f["aspect_ratio"] = max(width, height) / max(min(width, height), 1e-3)
    f["height_over_width"] = height / max(width, 1e-3)
    n = len(candidates)
    f["log_candidates"] = math.log10(n + 1)
    f["log_texts"] = math.log10(len(texts) + 1)
    f["texts_per_candidate"] = len(texts) / max(n, 1)
    if n:
        types = candidates["candidate_type"]
        for t in CANDIDATE_TYPES:
            f["frac_" + t.lower()] = float((types == t).mean())
        f["frac_dashed"] = float((candidates["linetype_class"] == 1).mean())
        f["frac_center_lines"] = float((candidates["linetype_class"] == 2).mean())
        f["frac_filled"] = float(((candidates["solid_fill"] + candidates["pattern_fill"]) > 0).mean())
        f["frac_gray"] = float(candidates["is_gray"].mean())
        f["mean_log_length"] = float(candidates["log_length"].mean())
        f["max_log_length"] = float(candidates["log_length"].max())
        angle = candidates["angle"] % 180
        f["frac_horizontal"] = float(((angle < 5) | (angle > 175)).mean())
        f["frac_vertical"] = float(((angle - 90).abs() < 5).mean())
        hatches = candidates["hatch_pattern_grid"].notna()
        for k in ("grid", "lines", "material"):
            column = candidates.loc[hatches, "hatch_pattern_" + k]
            f["frac_hatch_" + k] = float(column.mean()) if len(column) else 0.0
        circles = candidates["candidate_type"] == "CIRCLE"
        f["grid_bubbles"] = math.log1p(int((circles & candidates["radius"].between(0.2, 0.45)).sum()))
        for group, classes in HINT_GROUPS.items():
            columns = [c for c in ("layer_hint_" + k for k in classes) if c in candidates]
            f[group] = float(candidates[columns].max(axis=1).mean()) if columns else 0.0
        for k in LAYER_DISCIPLINE:
            f[k] = float(candidates[k].mean())
        f["frac_layer_zero"] = float(candidates["layer_is_zero"].mean())
    else:
        for t in CANDIDATE_TYPES:
            f["frac_" + t.lower()] = 0.0
        for k in ("frac_dashed", "frac_center_lines", "frac_filled", "frac_gray", "mean_log_length",
                  "max_log_length", "frac_horizontal", "frac_vertical", "frac_hatch_grid", "frac_hatch_lines",
                  "frac_hatch_material", "grid_bubbles", *HINT_GROUPS, *LAYER_DISCIPLINE, "frac_layer_zero"):
            f[k] = 0.0
    for k, rx in TEXT_KEYWORDS.items():
        f[k] = math.log1p(sum(1 for t in texts if rx.search(t["text"])))
    return f


def view_feature_names():
    import pandas as pd
    empty = pd.DataFrame(columns=["cx", "cy", "candidate_type"])
    return list(view_features(empty, []).keys())


def to_view_matrix(rows, columns):
    return np.array([[float(r.get(c, 0.0) or 0.0) for c in columns] for r in rows])
