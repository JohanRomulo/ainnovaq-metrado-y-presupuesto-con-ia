import re
from collections import Counter

import numpy as np

from .features import normalize
from .taxonomy import CLASSES

MEANINGS = [
    (r"INTERRUPTOR DIFERENCIAL|TERMOMAGNETIC|CONTADOR|MEDIDOR|CAJA DE PASO|CAJA OCTOGONAL|\bCODO|\bTEE\b|\bYEE\b|"
     r"REDUCCION|JUNTA|UNION|ABRAZADERA|SOPORTE|SOLADO|TAPA|CRUCE", "-"),
    (r"PUESTA A TIERRA|POZO A TIERRA", "GROUNDING"),
    (r"\bTV\b|TELEVISION|TELEFON|\bDATA\b|DATOS|INTERNET|INTERCOMUNICADOR|PORTERO|CABLE ?TV|ALARMA|CAMARA|CCTV",
     "COMMUNICATIONS"),
    (r"TIMBRE|PULSADOR", "DOORBELL"),
    (r"TOMACORRIENTE COCINA|COCINA ELECTRICA|THERMA|TERMA|DUCHA ELECTRICA|SALIDA (?:PARA|DE) FUERZA", "SPECIAL_OUTLET"),
    (r"CALENTADOR", "WATER_HEATER"),
    (r"COCINA A GAS|PUNTO DE GAS|SALIDA DE GAS", "GAS_POINT"),
    (r"TUBERIA.*GAS|GAS.*COBRE|TUBERIA DE COBRE", "GAS_PIPE"),
    (r"TOMACORRIENTE", "OUTLET"),
    (r"INTERRUPTOR", "SWITCH"),
    (r"TABLERO", "PANEL_BOARD"),
    (r"CENTRO DE LUZ|BRAQUE|SPOT|DICROICO|LAMPARA|ARTEFACTO|REFLECTOR|FLUORESCENTE|\bLED\b|LUMINARIA", "LIGHT_POINT"),
    (r"CIRCUITO|TUBERIA EMBUTIDA|ALIMENTADOR|CONDUCTO", "ELECTRICAL_CONDUIT"),
    (r"SUMIDERO", "FLOOR_DRAIN"),
    (r"REGISTRO ROSCADO", "THREADED_CLEANOUT"),
    (r"CAJA DE REGISTRO", "CLEANOUT_BOX"),
    (r"VALVULA|LLAVE", "VALVE"),
    (r"VENTILACION", "VENT_PIPE"),
    (r"AGUA CALIENTE", "HOT_WATER_PIPE"),
    (r"AGUA FRIA|TUBERIA (?:MATRIZ|PVC)", "COLD_WATER_PIPE"),
    (r"DESAGUE|\bTUBO\b", "DRAIN_PIPE"),
    (r"INODORO", "TOILET"), (r"BIDET", "BIDET"), (r"URINARIO", "URINAL"), (r"LAVATORIO|LAVAMANO", "SINK"),
    (r"LAVADERO", "KITCHEN_SINK"), (r"DUCHA", "SHOWER"),
]
LEGEND_TITLE = re.compile(r"LEYENDA|SIMBOLOG|CLAVE DE LINEAS")
NOTE = re.compile(r"^\s*\d+\s*[-.)]")
LEGEND_DEPTH, LEGEND_WIDTH, COLUMN_GAP = 20.0, 14.0, 1.2
SYMBOL_BAND, MAX_SYMBOL, ROW_MARGIN, ROW_JOIN = 2.4, 1.2, 0.25, 0.03
MAX_SYMBOL_CANDIDATES = 40
SYSTEM_BLOCK = re.compile(r"^(?:_|\*|A\$|ARROW)", re.I)
PLAIN_LINETYPES = {"", "CONTINUOUS", "BYBLOCK", "BYLAYER"}
LINE_TYPES = ("LINE", "OPEN_POLYLINE", "LINE_PAIR", "ARC")
SHAPE_TYPES = ("CIRCLE", "CLOSED_POLYLINE", "HATCH", "ELLIPSE")
SWITCH_TEXT = re.compile(r"^S(?:[23C]|'|P)?$")
SHAPE_TOLERANCE = 0.02


def meaning_class(text):
    norm = normalize(text)
    if NOTE.match(norm):
        return None
    return next((c for rx, c in MEANINGS if re.search(rx, norm)), None)


def effective_linetype(doc, handle):
    try:
        e = doc.entitydb[handle]
    except (KeyError, TypeError):
        return ""
    linetype = e.dxf.get("linetype", "BYLAYER")
    if linetype.upper() == "BYLAYER":
        layer = doc.layers.get(e.dxf.get("layer", "0")) if e.dxf.get("layer", "0") in doc.layers else None
        linetype = layer.dxf.get("linetype", "CONTINUOUS") if layer is not None else "CONTINUOUS"
    return linetype


def text_height(doc, handle, factor):
    try:
        e = doc.entitydb[handle]
    except (KeyError, TypeError):
        return None
    height = e.dxf.get("char_height" if e.dxftype() == "MTEXT" else "height", 0) or 0
    return height * factor or None


def legend_columns(texts):
    anchors = [t for t in texts if LEGEND_TITLE.search(normalize(t["text"]))
               or normalize(t["text"]).strip() == "SIMBOLO"]
    columns, seen = [], set()
    for a in anchors:
        below = [t for t in texts if 0 < a["y"] - t["y"] <= LEGEND_DEPTH and a["x"] - 2 <= t["x"] <= a["x"] + LEGEND_WIDTH
                 and len(re.findall(r"[A-Z]", normalize(t["text"]))) >= 4]
        described = [t for t in below if meaning_class(t["text"])]
        if not described:
            continue
        x = Counter(round(t["x"], 1) for t in described).most_common(1)[0][0]
        column = sorted((t for t in below if abs(t["x"] - x) <= 0.3), key=lambda t: -t["y"])
        for k in range(1, len(column)):
            if column[k - 1]["y"] - column[k]["y"] > COLUMN_GAP:
                column = column[:k]
                break
        key = (x, round(column[0]["y"], 1))
        if key in seen:
            continue
        seen.add(key)
        title = a if normalize(a["text"]).strip() != "SIMBOLO" else min(
            (t for t in anchors if LEGEND_TITLE.search(normalize(t["text"])) and 0 <= t["y"] - a["y"] <= 3),
            key=lambda t: abs(t["x"] - a["x"]), default=a)
        columns.append((normalize(title["text"]).strip()[:40], x, column))
    return columns


def symbol_rows(candidates, x, column):
    top, bottom = column[0]["y"] + ROW_MARGIN, column[-1]["y"] - ROW_MARGIN
    size = candidates[["length", "width"]].max(axis=1)
    c = candidates[(candidates["cx"] >= x - SYMBOL_BAND) & (candidates["cx"] < x - 0.02)
                   & (candidates["cy"] <= top) & (candidates["cy"] >= bottom) & (size <= MAX_SYMBOL)]
    half = c[["length", "width"]].max(axis=1).clip(upper=0.35) / 2
    spans = sorted(zip(c["cy"] + half, c["cy"] - half, c.index), key=lambda s: -s[0])
    rows = []
    for hi, lo, i in spans:
        if rows and hi >= rows[-1][1] - ROW_JOIN:
            rows[-1][1] = min(rows[-1][1], lo)
            rows[-1][2].append(i)
        else:
            rows.append([hi, lo, [i]])
    return rows


def symbol_of(part):
    named = part[(part["candidate_type"] == "BLOCK") & ~part["block"].fillna("").str.match(SYSTEM_BLOCK)]
    if len(named):
        return "BLOCK", named["block"].mode().iloc[0]
    styled = part[~part["raw_linetype"].fillna("").str.upper().isin(PLAIN_LINETYPES)]
    if len(styled) and part["candidate_type"].isin(LINE_TYPES).all():
        return "LINETYPE", styled["raw_linetype"].mode().iloc[0]
    shapes = part[part["candidate_type"].isin(SHAPE_TYPES)]
    if len(shapes):
        main = shapes.loc[shapes[["length", "width"]].max(axis=1).idxmax()]
        return "SHAPE", shape_key(main)
    return None, None


def shape_key(row):
    return (row["candidate_type"], round(float(max(row["length"], row["width"])), 2),
            round(float(min(row["length"], row["width"])), 2), row["layer"])


def read_legends(df, texts):
    entries, symbols = [], set()
    for title, x, column in legend_columns(texts):
        h = float(np.median([t.get("height") or 0.1 for t in column]))
        used = set()
        for hi, lo, idx in symbol_rows(df, x, column):
            mine = [t for t in column if lo - 1.5 * h <= t["y"] <= hi + 0.5 * h and id(t) not in used]
            if not mine or len(idx) > MAX_SYMBOL_CANDIDATES:
                continue
            used.update(id(t) for t in mine)
            symbols.update(idx)
            classes = [m for m in (meaning_class(t["text"]) for t in mine) if m]
            if not classes or len({c for c in classes if c != "-"}) > 1 or (len(classes) > 2 and len(set(classes)) > 1):
                continue
            element_class = classes[0]
            kind, key = symbol_of(df.loc[idx])
            if kind:
                text = " ".join(re.sub(r"\s+", " ", t["text"]).strip() for t in mine)
                entries.append({"kind": kind, "key": key, "elementClass": None if element_class == "-" else element_class,
                                "description": text[:90], "legend": title, "symbol": idx[0], "row": list(idx)})
        if any(meaning_class(t["text"]) == "SWITCH" and id(t) not in used for t in column):
            entries.append({"kind": "TEXT", "key": "S", "elementClass": "SWITCH", "description": "INTERRUPTOR",
                            "legend": title, "symbol": None})
    return dictionary(entries), symbols


def dictionary(entries):
    by_key = {}
    for e in entries:
        by_key.setdefault((e["kind"], e["key"]), []).append(e)
    out = []
    for rows in by_key.values():
        votes = Counter(r["elementClass"] for r in rows)
        (best, n), *rest = votes.most_common()
        if rest and rest[0][1] == n:
            continue
        out.append(next(r for r in rows if r["elementClass"] == best))
    return out


def legend_class_for_lines(element_class):
    if element_class in ("COLD_WATER_PIPE", "HOT_WATER_PIPE", "DRAIN_PIPE", "ELECTRICAL_CONDUIT", "GAS_PIPE"):
        return element_class
    if element_class and CLASSES[element_class][0] == "ELECTRICAL":
        return "ELECTRICAL_CONDUIT"
    return None
