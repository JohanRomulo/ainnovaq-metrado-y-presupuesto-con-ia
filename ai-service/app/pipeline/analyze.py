import hashlib
import re

import numpy as np

from core.features import FeatureExtractor, mappings_from_api, normalize, tokens
from core.inference import SHARED, base_quantity, decide, predict
from core.legends import (LINE_TYPES, SHAPE_TOLERANCE, SHAPE_TYPES, SWITCH_TEXT, effective_linetype,
                          legend_class_for_lines, read_legends, shape_key, text_height)
from core.heights import read_heights
from core.taxonomy import CLASSES
from core.sheets import (ROLES, SURE_VIEW_TYPE, block_attribute_texts, detect, insert_text_reader,
                         place_in_layout, points_in_polygon, polygon_area)
from core.timing import Laps

from app.pipeline.symbols import regroup

VIEW_NAMES = {"SECTION": "un corte", "ELEVATION": "una elevación", "DETAIL": "un detalle",
              "SCHEDULE_LEGEND": "un cuadro o leyenda"}

OWNER = {c: d for c, (d, _) in CLASSES.items() if d}
DISCIPLINE_NAMES = {"ARCHITECTURE": "arquitectura", "STRUCTURES": "estructuras",
                    "ELECTRICAL": "instalaciones eléctricas y de gas", "PLUMBING": "instalaciones sanitarias"}


def extractor_for(unit_factor=None, mappings=None) -> FeatureExtractor:
    return FeatureExtractor(mappings_from_api(mappings), unit_factor)


def flat_views(sheets, sheet_discipline):
    return [{"sheetCode": sheet["code"], "title": v["title"], "role": v["role"],
             "discipline": v.get("discipline") or sheet_discipline[k],
             "ownDiscipline": bool(v.get("discipline")) and v.get("discipline") != sheet_discipline[k],
             "sure": (v["confidence"] or 0) >= SURE_VIEW_TYPE, "outline": v.get("outline") or []}
            for k, sheet in enumerate(sheets) for v in sheet["views"]]


def line_types(doc, df):
    return [effective_linetype(doc, h.split(";")[0]) if t in LINE_TYPES else ""
            for h, t in zip(df["handles"], df["candidate_type"])]


class KeptViews:

    def __init__(self, doc, layout, mappings):
        self.doc, self.layout, self.mappings = doc, layout, mappings
        self.left_out = 0

    def narrow(self, df, meta):
        self.sheets, view_of = place_in_layout(df, self.layout)
        self.views = flat_views(self.sheets, [sheet["discipline"] for sheet in self.sheets])
        df["raw_linetype"] = line_types(self.doc, df)
        f = meta["unit_factor"]
        self.texts = [dict(t, height=text_height(self.doc, t.get("handle"), f)) for t in meta.get("texts", [])]
        entries, symbols = read_legends(df, self.texts)
        self.legend = Legend(entries, df, view_of, self.views, self.mappings)
        kept = view_of >= 0
        self.left_out = int((~kept).sum())
        position = np.cumsum(kept) - 1
        self.symbols = {int(position[s]) for s in symbols if kept[s]}
        self.view_of = view_of[kept]
        return df[kept].reset_index(drop=True)


def analyze_document(doc, model, unit_factor=None, mappings=None, view_model=None, view_roles=None,
                     disciplines=None, sheet_disciplines=None, layout=None, only_kept_views=False) -> dict:
    extractor = extractor_for(unit_factor, mappings)
    scope = KeptViews(doc, layout, mappings) if only_kept_views and layout is not None else None
    laps = Laps("analyze")
    df, meta = predict(doc, model, extractor, narrow=scope.narrow if scope else None)
    laps.mark("predict")
    elements, views, heights = [], [], []
    if not df.empty:
        if scope:
            sheets, view_of = scope.sheets, scope.view_of
        elif layout is not None:
            sheets, view_of = place_in_layout(df, layout)
        else:
            sheets, view_of = detect(df, meta.get("texts", []), view_model,
                                     block_attribute_texts(doc, meta["unit_factor"]),
                                     insert_texts=insert_text_reader(doc, meta["unit_factor"]))
        laps.mark("place_in_views")
        sheet_discipline = [sheet["discipline"] for sheet in sheets]
        if sheet_disciplines and len(sheet_disciplines) == len(sheets):
            sheet_discipline = [confirmed or found for confirmed, found in zip(sheet_disciplines, sheet_discipline)]
        views = flat_views(sheets, sheet_discipline)
        if view_roles and len(view_roles) == len(views):
            for view, confirmed in zip(views, view_roles):
                if confirmed in ROLES:
                    view.update(role=confirmed, sure=True)
        present = (set(disciplines or ()) | {d for d in sheet_discipline if d}
                   | {v["discipline"] for v in views if v["discipline"]})
        if "by_specialty" in model:
            decide(df, meta, model, [views[v]["discipline"] if v >= 0 else None for v in view_of], present)
            laps.mark("decide_by_view")
        classes, probabilities = meta.get("classes"), meta.get("probabilities")
        if scope:
            texts, symbols, legend = scope.texts, scope.symbols, scope.legend
        else:
            f = meta["unit_factor"]
            df["raw_linetype"] = line_types(doc, df)
            texts = [dict(t, height=text_height(doc, t.get("handle"), f)) for t in meta.get("texts", [])]
            entries, symbols = read_legends(df, texts)
            legend = Legend(entries, df, view_of, views, mappings)
        processed = {v["discipline"] for v in views} if scope else None
        laps.mark("legends")
        for k, (row, view) in enumerate(zip(df.to_dict("records"), view_of)):
            e = element(row, extractor.mappings)
            if view >= 0:
                e.update({"sheetCode": views[view]["sheetCode"], "viewTitle": views[view]["title"],
                          "viewIndex": int(view)})
                if probabilities is not None:
                    own_alternatives(e, classes, probabilities[k], views[view]["discipline"])
                if k in symbols:
                    legend_symbol(e)
                else:
                    legend.apply(e, row, views[view])
                not_measured(e, views[view])
                other_specialty(e, views[view], present, processed)
            elif views:
                outside_sheets(e)
            elements.append(e)
        elements += switches_from_texts(legend, texts, views)
        if layout is not None:
            heights = layout_heights(doc, texts, views)
            laps.mark("read_heights")
        elements = regroup(elements)
        laps.mark("build_elements")
    return {
        "unitFactor": meta["unit_factor"],
        "unitSource": meta["unit_source"],
        "entityCount": meta.get("entity_count", 0),
        "candidateCount": len(elements),
        "leftOutCount": scope.left_out if scope else 0,
        "seconds": meta.get("total_seconds", 0),
        "modelVersion": model.get("version", ""),
        "views": [{k: v[k] for k in ("sheetCode", "title", "role")} for v in views],
        "elements": elements,
        "heightSuggestions": heights,
    }


READ_ROLES = ("SECTION", "SCHEDULE_LEGEND", "DETAIL")


def layout_heights(doc, texts, views):
    read = [v for v in views if v["role"] in READ_ROLES and len(v.get("outline") or []) >= 3]
    if not read or not texts:
        return []
    xy = np.array([[t["x"], t["y"]] for t in texts], dtype=float)
    sheets = [{"code": v["sheetCode"], "views": [{"title": v["title"], "role": v["role"]}]} for v in read]
    per_view = []
    for v in read:
        inside = points_in_polygon(xy, np.asarray(v["outline"], dtype=float).reshape(-1, 2))
        per_view.append([texts[k] for k in np.flatnonzero(inside)])
    return [{k: value for k, value in s.items() if k not in ("agreeing", "views")}
            for s in read_heights(doc, sheets, per_view)]


LEGEND_CONFIDENCE = 0.99
APPLY_SHAPES = False
FROM_LEGEND = "Según la leyenda del plano"


class Legend:

    def __init__(self, entries, df, view_of, views, mappings):
        self.blocks, self.linetypes, self.shapes, self.switches = {}, {}, [], None
        for entry in entries:
            symbol = entry["symbol"]
            v = int(view_of[symbol]) if symbol is not None and view_of[symbol] >= 0 else -1
            entry["discipline"] = views[v]["discipline"] if v >= 0 else None
            entry["sheetKind"] = sheet_kind(views[v]["sheetCode"]) if v >= 0 else None
            if entry["kind"] == "BLOCK":
                self.blocks[entry["key"]] = entry
            elif entry["kind"] == "LINETYPE" and legend_class_for_lines(entry["elementClass"]):
                self.linetypes[entry["key"].upper()] = dict(entry, elementClass=legend_class_for_lines(entry["elementClass"]))
            elif entry["kind"] == "SHAPE":
                self.shapes.append(entry)
            elif entry["kind"] == "TEXT":
                self.switches = entry
        self.equivalences = {normalize(m["name"]).strip(): m["elementType"] for m in mappings or ()
                             if m.get("appliesTo") in ("BLOCK", "BOTH") and m.get("elementType") in CLASSES}

    def apply(self, e, row, view):
        entry = None
        kind = row["candidate_type"]
        if kind == "BLOCK" and row["block"] in self.blocks:
            entry = self.blocks[row["block"]]
        elif kind in LINE_TYPES and row["raw_linetype"].upper() in self.linetypes:
            candidate = self.linetypes[row["raw_linetype"].upper()]
            if same_place(candidate, view):
                entry = candidate
        elif kind in SHAPE_TYPES and self.shapes and APPLY_SHAPES:
            key = shape_key(row)
            entry = next((s for s in self.shapes if same_place(s, view)
                          and s["key"][0] == key[0] and s["key"][3] == key[3]
                          and abs(s["key"][1] - key[1]) <= SHAPE_TOLERANCE
                          and abs(s["key"][2] - key[2]) <= SHAPE_TOLERANCE), None)
        if entry is not None:
            by_legend(e, row, entry["elementClass"], f"{FROM_LEGEND}: «{entry['description']}»")
            return
        if kind == "BLOCK" and row["block"] and normalize(row["block"]).strip() in self.equivalences:
            by_legend(e, row, self.equivalences[normalize(row["block"]).strip()],
                      f"Según la equivalencia del bloque «{row['block']}»")


def sheet_kind(code):
    m = re.match(r"[A-Z]+", (code or "").upper())
    return m.group(0) if m else None


def same_place(entry, view):
    if entry["discipline"] not in (None, view["discipline"]):
        return False
    kind = sheet_kind(view["sheetCode"])
    return entry["sheetKind"] is None or kind is None or kind == entry["sheetKind"]


def by_legend(e, row, element_class, reason):
    detected = e["elementClass"]
    target = element_class or "OTHER"
    if detected != target:
        e["alternatives"] = [{"elementClass": detected, "confidence": e["confidence"]}] + [
            a for a in e["alternatives"] if a["elementClass"] not in (detected, target)][:1]
    quantity, unit = base_quantity(dict(row, element_class=target))
    e.update({"elementClass": target, "confidence": LEGEND_CONFIDENCE, "reviewStatus": "OK",
              "baseQuantity": float(quantity), "baseUnit": unit, "mappingName": None,
              "warning": reason if element_class else f"{reason}: no tiene clase en el sistema, no se metra"})


def legend_symbol(e):
    if e["elementClass"] == "OTHER":
        return
    detected = e["elementClass"]
    e["alternatives"] = [{"elementClass": detected, "confidence": e["confidence"]}] + [
        a for a in e["alternatives"] if a["elementClass"] != "OTHER"][:1]
    e.update({"elementClass": "OTHER", "confidence": LEGEND_CONFIDENCE, "reviewStatus": "OK", "baseQuantity": 0.0,
              "baseUnit": None, "mappingName": None,
              "warning": f"Es un símbolo de la leyenda del plano: no se metra (la IA lo vio como {detected})"})


SWITCH_SIZE = 0.2


def switches_from_texts(legend, texts, views):
    if legend.switches is None:
        return []
    plans = [(k, np.asarray(v["outline"], dtype=float).reshape(-1, 2)) for k, v in enumerate(views)
             if v["role"] == "PLAN" and v["discipline"] == "ELECTRICAL" and len(v["outline"]) >= 3]
    found = []
    for n, t in enumerate(texts):
        if not SWITCH_TEXT.match(normalize(t["text"]).strip()) or not plans:
            continue
        point = np.array([[t["x"], t["y"]]])
        holders = [(polygon_area(p), k) for k, p in plans if points_in_polygon(point, p)[0]]
        if not holders:
            continue
        view = min(holders)[1]
        half = SWITCH_SIZE / 2
        x, y = round(float(t["x"]), 4), round(float(t["y"]), 4)
        outline = [[x - half, y - half], [x + half, y - half], [x + half, y + half], [x - half, y + half]]
        found.append({
            "id": f"T{n:05d}", "elementClass": "SWITCH", "confidence": LEGEND_CONFIDENCE,
            "alternatives": [{"elementClass": "OTHER", "confidence": round(1 - LEGEND_CONFIDENCE, 3)}],
            "reviewStatus": "OK", "warning": f"{FROM_LEGEND}: «{legend.switches['description']}» (texto «{t['text'].strip()}»)",
            "handles": [t["handle"]] if t.get("handle") else [], "outline": outline, "baseQuantity": 1.0,
            "baseUnit": "und",
            "measurements": {"length": SWITCH_SIZE, "width": SWITCH_SIZE, "area": SWITCH_SIZE ** 2,
                             "perimeter": 4 * SWITCH_SIZE, "wallThickness": 0.0},
            "sourceLayer": None, "blockName": None, "sheetCode": views[view]["sheetCode"],
            "viewTitle": views[view]["title"], "viewIndex": view, "geometryHash": geometry_hash("TEXT", outline),
            "mappingName": None})
    return found


def not_measured(e, view):
    if not view["sure"] or view["role"] not in VIEW_NAMES or e["elementClass"] == "OTHER":
        return
    detected = e["elementClass"]
    other = next((a["confidence"] for a in e["alternatives"] if a["elementClass"] == "OTHER"), None)
    e["alternatives"] = [{"elementClass": detected, "confidence": e["confidence"]}] + [
        a for a in e["alternatives"] if a["elementClass"] != "OTHER"][:1]
    title = f" «{view['title']}»" if view["title"] else ""
    e.update({"elementClass": "OTHER", "confidence": other if other is not None else round(1 - e["confidence"], 3),
              "reviewStatus": "OK", "baseQuantity": 0.0, "baseUnit": None, "mappingName": None,
              "warning": f"Está en {VIEW_NAMES[view['role']]}{title}: no se metra (la IA lo vio como {detected})"})


def outside_sheets(e):
    if e["elementClass"] == "OTHER":
        return
    detected = e["elementClass"]
    other = next((a["confidence"] for a in e["alternatives"] if a["elementClass"] == "OTHER"), None)
    e["alternatives"] = [{"elementClass": detected, "confidence": e["confidence"]}] + [
        a for a in e["alternatives"] if a["elementClass"] != "OTHER"][:1]
    e.update({"elementClass": "OTHER", "confidence": other if other is not None else round(1 - e["confidence"], 3),
              "reviewStatus": "OK", "baseQuantity": 0.0, "baseUnit": None, "mappingName": None,
              "warning": f"Está fuera de las láminas: no se metra (la IA lo vio como {detected})"})


def own_alternatives(e, classes, probabilities, discipline):
    if not discipline:
        return
    ranked = sorted(((float(p), c) for c, p in zip(classes, probabilities)
                     if c != e["elementClass"] and (c == "OTHER" or OWNER.get(c) == discipline)), reverse=True)
    e["alternatives"] = [{"elementClass": c, "confidence": round(p, 3)} for p, c in ranked[:2]]


def other_specialty(e, view, present, processed=None):
    owner = OWNER.get(e["elementClass"])
    discipline = view["discipline"]
    if not owner or not discipline or owner == discipline:
        return
    if e["elementClass"] in SHARED.get(discipline, {}).get(owner, ()):
        if not e.get("warning"):
            e["warning"] = (f"En una planta de {DISCIPLINE_NAMES[discipline]} solo se metra su tarrajeo: el concreto "
                            f"y el encofrado salen de las láminas de {DISCIPLINE_NAMES[owner]}")
        return
    detected = e["elementClass"]
    other = next((a["confidence"] for a in e["alternatives"] if a["elementClass"] == "OTHER"), None)
    e["alternatives"] = [{"elementClass": detected, "confidence": e["confidence"]}] + [
        a for a in e["alternatives"] if a["elementClass"] != "OTHER"][:1]
    if view["ownDiscipline"]:
        where = f"la vista «{view['title']}»" if view["title"] else "una vista"
    else:
        where = f"la lámina {e['sheetCode']}" if e.get("sheetCode") else "la lámina"
    if owner not in present:
        fate = f"se metra en láminas de {DISCIPLINE_NAMES[owner]}, que este juego no trae"
    elif processed is not None and owner not in processed:
        fate = f"sus láminas de {DISCIPLINE_NAMES[owner]} no se procesaron"
    else:
        fate = f"se metra en las láminas de {DISCIPLINE_NAMES[owner]}"
    e.update({"elementClass": "OTHER", "confidence": other if other is not None else round(1 - e["confidence"], 3),
              "reviewStatus": "OK", "baseQuantity": 0.0, "baseUnit": None, "mappingName": None,
              "warning": f"Está en {where} de {DISCIPLINE_NAMES[discipline]}: {fate} (la IA lo vio como {detected})"})


def element(row, mappings=()) -> dict:
    outline = [[round(float(x), 4), round(float(y), 4)] for x, y in row["outline"]]
    return {
        "id": row["id"],
        "elementClass": row["element_class"],
        "confidence": float(row["confidence"]),
        "alternatives": [
            {"elementClass": row["alternative_1"], "confidence": float(row["alternative_1_confidence"])},
            {"elementClass": row["alternative_2"], "confidence": float(row["alternative_2_confidence"])},
        ],
        "reviewStatus": row["review_status"],
        "warning": row["warning"] or None,
        "handles": row["handles"].split(";"),
        "outline": outline,
        "baseQuantity": float(row["base_quantity"]),
        "baseUnit": row["base_unit"],
        "measurements": {
            "length": round(float(row["length"]), 4),
            "width": round(float(row["width"]), 4),
            "area": round(float(row["area"]), 4),
            "perimeter": round(float(row["perimeter"]), 4),
            "wallThickness": round(float(row["wall_thickness"]), 4),
        },
        "sourceLayer": row["layer"] or None,
        "blockName": row["block"] or None,
        "sheetCode": None,
        "viewTitle": None,
        "viewIndex": None,
        "geometryHash": geometry_hash(row["candidate_type"], outline),
        "mappingName": mapping_name(row, mappings),
        "unknownGroup": row.get("unknown_group") or None,
    }


def mapping_name(row, mappings):
    for name, scopes in ((row["layer"], ("LAYER", "BOTH")), (row["block"], ("BLOCK", "BOTH"))):
        if not name:
            continue
        for t in tokens(name):
            for pattern, element_class, scope in mappings:
                if element_class == row["element_class"] and scope in scopes and (
                        t == pattern or (len(pattern) >= 4 and t.startswith(pattern))):
                    return pattern
    return None


def geometry_hash(candidate_type, outline) -> str:
    points = sorted(f"{x:.2f},{y:.2f}" for x, y in outline)
    return hashlib.sha256((candidate_type + "|" + ";".join(points)).encode()).hexdigest()
