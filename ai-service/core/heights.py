import re
import statistics
from collections import Counter

LEVEL = re.compile(r"\b(N\.?\s?P\.?\s?T|N\.?\s?T\.?\s?T|N\.?\s?F\.?\s?P|N\.?\s?P\.?\s?P)\b\.?\s*:?\s*"
                   r"([+-]?\s*\d+(?:[.,]\d+)?)")
BARE_LEVEL = re.compile(r"^\s*([+\-±])\s*(\d+[.,]\d{2,3})\s*$")
SAME_FLOOR = 0.45
BARE_NUMBER = re.compile(r"^\s*[+-]?\d+[.,]\d+\s*$")
FOOTING_DEPTH = re.compile(r"\bh\s*=\s*(\d+[.,]\d+)", re.IGNORECASE)
OPENING_TYPE = re.compile(r"^\s*([PV])\s*-?\s*\d+\s*$")
BEAM_TITLE = re.compile(r"SECCION|\bVIGA\b|\bV\s*-?\s*\d")
FOOTING_TITLE = re.compile(r"ZAPATA|\bZ\s*-?\s*\d")
OPENINGS_TITLE = re.compile(r"VANOS|PUERTAS|VENTANAS")

RANGES = {"floor_to_floor": (2.2, 5.0), "clear": (1.9, 4.8), "slab": (0.08, 0.45), "door": (1.8, 3.0),
          "window": (0.3, 3.0), "beam_depth": (0.15, 1.5), "beam_width": (0.1, 0.8), "footing": (0.3, 1.5)}

FLOOR_TO_FLOOR_CLASSES = ("COLUMN", "SHEAR_WALL")


def number(text):
    return float(text.replace(" ", "").replace(",", "."))


def within(kind, value):
    lo, hi = RANGES[kind]
    return lo <= value <= hi


def raw_text(doc, handle):
    e = doc.entitydb.get(handle) if handle else None
    if e is None:
        return ""
    try:
        return e.plain_text() if e.dxftype() == "MTEXT" else e.dxf.text
    except Exception:
        return ""


def read_heights(doc, sheets, texts_per_view):
    found = []
    flat = [(sheet, view) for sheet in sheets for view in sheet["views"]]
    for (sheet, view), texts in zip(flat, texts_per_view):
        raw = [dict(t, raw=raw_text(doc, t.get("handle"))) for t in texts]
        title = view["title"] or ""
        source = {"sheetCode": sheet["code"], "viewTitle": view["title"]}
        if view["role"] == "SECTION":
            found += [dict(s, **source) for s in section_heights(raw)]
        elif view["role"] == "SCHEDULE_LEGEND" and OPENINGS_TITLE.search(title):
            found += [dict(s, **source) for s in opening_heights(raw)]
        elif view["role"] == "DETAIL" and FOOTING_TITLE.search(title):
            found += [dict(s, **source) for s in footing_heights(raw)]
        elif view["role"] == "DETAIL" and BEAM_TITLE.search(title):
            found += [dict(s, **source) for s in beam_heights(raw)]
    return combine(found)


def section_heights(texts):
    levels, signed, roof = set(), set(), None
    for t in texts:
        raw = re.sub(r"%%[pP]", "±", t["raw"])
        m = LEVEL.search(raw.upper())
        if m:
            value = round(number(m.group(2)), 3)
            if re.sub(r"[.\s]", "", m.group(1)) == "NTT":
                roof = value
            else:
                levels.add(value)
            continue
        bare = BARE_LEVEL.match(raw)
        if bare:
            value = number(bare.group(2))
            signed.add(round(-value if bare.group(1) == "-" else value, 3))
    levels |= {s for s in floor_levels(signed) if all(abs(s - v) >= SAME_FLOOR for v in levels)}
    levels = sorted(levels)
    if roof is not None and (not levels or roof > levels[-1]):
        levels.append(roof)
    out = []
    floor_to_floor = []
    ground = ground_index(levels)
    for k in range(len(levels) - 1):
        height = round(levels[k + 1] - levels[k], 3)
        if within("floor_to_floor", height):
            floor_to_floor.append(height)
            evidence = f"Niveles {levels[k]:+.2f} y {levels[k + 1]:+.2f}"
            for element_class in FLOOR_TO_FLOOR_CLASSES:
                out.append(suggestion(element_class, "HEIGHT", height, floor_code(k - ground), evidence))
    if not floor_to_floor:
        return out
    typical = statistics.median(floor_to_floor)
    clear = [number(t["raw"]) for t in texts if BARE_NUMBER.match(t["raw"])]
    clear = [c for c in clear if within("clear", c) and within("slab", round(typical - c, 3))]
    if clear:
        value = Counter(round(c, 3) for c in clear).most_common(1)[0][0]
        slab = round(typical - value, 3)
        out.append(suggestion("WALL", "HEIGHT", value, None,
                              f"Altura libre {value:.2f} (entrepiso {typical:.2f} − losa {slab:.2f})"))
    return out


def floor_levels(levels):
    out = []
    for value in sorted(levels):
        if out and value - out[-1] < SAME_FLOOR:
            out[-1] = value
        else:
            out.append(value)
    return out


def opening_heights(texts):
    header = next((t for t in texts if t["raw"].strip().upper() == "ALTO"), None)
    if header is None:
        return []
    types = [t for t in texts if OPENING_TYPE.match(t["raw"].upper())]
    if not types:
        return []
    rows = sorted({round(t["y"], 6) for t in types} | {round(header["y"], 6)}, reverse=True)
    spacing = min((a - b for a, b in zip(rows, rows[1:]) if a - b > 1e-9), default=1.0)
    values = {"P": [], "V": []}
    for t in types:
        row = [o for o in texts if abs(o["y"] - t["y"]) < 0.4 * spacing and BARE_NUMBER.match(o["raw"])]
        if not row:
            continue
        cell = min(row, key=lambda o: abs(o["x"] - header["x"]))
        values[OPENING_TYPE.match(t["raw"].upper()).group(1)].append((number(cell["raw"]), t["raw"].strip()))
    out = []
    for letter, element_class, kind in (("P", "DOOR", "door"), ("V", "WINDOW", "window")):
        heights = [(v, name) for v, name in values[letter] if within(kind, v)]
        if heights:
            value = Counter(v for v, _ in heights).most_common(1)[0][0]
            names = ", ".join(name for v, name in heights if v == value)
            out.append(suggestion(element_class, "HEIGHT", value, None, f"ALTO {value:.2f} de {names}"))
    return out


def beam_heights(texts):
    numbers = sorted({round(number(t["raw"]), 3) for t in texts if BARE_NUMBER.match(t["raw"])})
    if not numbers:
        return []
    depth, width = numbers[-1], numbers[0]
    out = []
    if within("beam_depth", depth):
        out.append(suggestion("BEAM", "HEIGHT", depth, None, f"Sección {width:.2f} × {depth:.2f}"))
    if len(numbers) > 1 and within("beam_width", width):
        out.append(suggestion("BEAM", "THICKNESS", width, None, f"Sección {width:.2f} × {depth:.2f}"))
    return out


def footing_heights(texts):
    for t in texts:
        m = FOOTING_DEPTH.search(t["raw"])
        if m and within("footing", number(m.group(1))):
            value = number(m.group(1))
            return [suggestion("FOOTING", "HEIGHT", value, None, f"h = {value:.2f}")]
    return []


GROUND_TOLERANCE = 0.5


def ground_index(levels):
    return next((k for k, v in enumerate(levels) if v > -GROUND_TOLERANCE), 0)


def floor_code(n):
    return str(n + 1) if n >= 0 else f"S{-n}"


def suggestion(element_class, parameter, value, floor_level, evidence):
    return {"elementClass": element_class, "parameter": parameter, "value": round(float(value), 3),
            "floorLevel": floor_level, "evidence": evidence}


def combine(found):
    groups = {}
    for s in found:
        groups.setdefault((s["elementClass"], s["parameter"], s["floorLevel"]), []).append(s)
    out = []
    for (element_class, parameter, floor_level), items in groups.items():
        counts = Counter(s["value"] for s in items)
        value = counts.most_common(1)[0][0]
        chosen = next(s for s in items if s["value"] == value)
        others = sorted(v for v in counts if v != value)
        evidence = chosen["evidence"]
        if others:
            what = {"HEIGHT": "peralte" if element_class in ("BEAM", "FOOTING") else "altura",
                    "THICKNESS": "ancho"}[parameter]
            evidence += f"; otras vistas dicen {what} " + ", ".join(f"{v:.2f}" for v in others)
        out.append(dict(chosen, evidence=evidence, agreeing=counts[value], views=len(items)))
    order = {"COLUMN": 0, "SHEAR_WALL": 1, "WALL": 2, "BEAM": 3, "FOOTING": 4, "DOOR": 5, "WINDOW": 6}
    return sorted(out, key=lambda s: (order.get(s["elementClass"], 9), s["parameter"], s["floorLevel"] or ""))
