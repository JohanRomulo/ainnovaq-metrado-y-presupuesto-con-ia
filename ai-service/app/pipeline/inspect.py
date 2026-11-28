import math
from collections import Counter

from ezdxf import bbox

from core.features import FeatureExtractor, estimate_unit_factor
from core.heights import read_heights
from core.timing import Laps
from core.sheets import block_attribute_texts, detect, frames_unit, insert_text_reader, unit_from_sheets

from .drawing_file import INSUNITS, UNIT_FACTORS, unit_code

STANDARD_SCALES = [20, 25, 50, 75, 100, 125, 200, 250, 500, 1000]
A1_PRINTABLE = (0.80, 0.55)


def detect_units(doc):
    x0, y0, x1, y1 = drawing_extents(doc)
    factor, source = FeatureExtractor(mappings=[]).unit_factor(doc, [(x0, y0), (x1, y1)])
    return factor, source, (x0, y0, x1, y1)


def drawing_extents(doc):
    lo, hi = doc.header.get("$EXTMIN"), doc.header.get("$EXTMAX")
    if lo is not None and hi is not None:
        x0, y0, x1, y1 = float(lo[0]), float(lo[1]), float(hi[0]), float(hi[1])
        if all(math.isfinite(v) and abs(v) < 1e15 for v in (x0, y0, x1, y1)) and x1 > x0 and y1 > y0:
            return x0, y0, x1, y1
    extents = bbox.extents(doc.modelspace(), fast=True)
    if extents.has_data:
        return extents.extmin.x, extents.extmin.y, extents.extmax.x, extents.extmax.y
    return 0.0, 0.0, 0.0, 0.0


def estimate_unit(x0, y0, x1, y1) -> str:
    return unit_code(estimate_unit_factor([(x0, y0), (x1, y1)]))


def sheets_and_views(doc, factor, view_model=None, mappings=None):
    laps = Laps("inspect")
    df, meta = FeatureExtractor(mappings, unit_factor=factor).extract(doc)
    laps.mark("extract")
    sheets, _, texts = detect(df, meta.get("texts", []), view_model, block_attribute_texts(doc, factor),
                              return_texts=True, insert_texts=insert_text_reader(doc, factor))
    laps.mark("detect_views")
    return sheets, texts


def inspect_document(doc, view_model=None) -> dict:
    msp = doc.modelspace()
    factor, source, (x0, y0, x1, y1) = detect_units(doc)
    declared = doc.header.get("$INSUNITS", 0)
    framed_unit = frames_unit(doc, UNIT_FACTORS)
    if framed_unit and abs(UNIT_FACTORS[framed_unit] - factor) > 1e-12:
        factor, source = UNIT_FACTORS[framed_unit], "ESTIMATED"
    width_m, height_m = (x1 - x0) * factor, (y1 - y0) * factor
    outline = [[x0 * factor, y0 * factor], [x1 * factor, y0 * factor], [x1 * factor, y1 * factor],
               [x0 * factor, y1 * factor]]
    sheets, texts = sheets_and_views(doc, factor, view_model)
    framed = [s for s in sheets if s.get("framed")]
    if framed:
        xs = [p[0] / factor for s in framed for p in s["outline"]]
        ys = [p[1] / factor for s in framed for p in s["outline"]]
        x0, y0, x1, y1 = min(xs), min(ys), max(xs), max(ys)
        width_m, height_m = (x1 - x0) * factor, (y1 - y0) * factor
    estimated = unit_from_sheets(sheets, factor, UNIT_FACTORS) or estimate_unit(x0, y0, x1, y1)
    for s in sheets:
        s.pop("framed", None)
    laps = Laps("inspect")
    heights = [{k: v for k, v in s.items() if k not in ("agreeing", "views")}
               for s in read_heights(doc, sheets, texts)]
    laps.mark("read_heights")
    for s in sheets:
        for v in s["views"]:
            v.pop("viewType", None)
    if not sheets:
        sheets = [{"code": None, "name": None, "discipline": None, "outline": rounded(outline),
                   "views": [{"title": None, "role": "OTHER", "discipline": None, "floorLevel": None, "scale": None,
                              "outline": rounded(outline), "confidence": None}]}]
    written = Counter(v["scale"] for s in sheets for v in s["views"] if v["scale"])
    suggested = written.most_common(1)[0][0] if written else suggested_scale(width_m, height_m)

    return {
        "dxfVersion": doc.dxfversion,
        "entityCount": len(msp),
        "declaredUnit": INSUNITS[declared][0] if declared in INSUNITS else None,
        "detectedUnit": unit_code(factor),
        "estimatedUnit": estimated,
        "unitSource": source,
        "extent": {"min": [x0, y0], "max": [x1, y1], "widthM": round(width_m, 3), "heightM": round(height_m, 3)},
        "suggestedScale": suggested,
        "sheets": sheets,
        "heightSuggestions": heights,
    }


def suggested_scale(width_m: float, height_m: float) -> str | None:
    if width_m <= 0 or height_m <= 0:
        return None
    long_side, short_side = max(width_m, height_m), min(width_m, height_m)
    for scale in STANDARD_SCALES:
        if long_side / scale <= A1_PRINTABLE[0] and short_side / scale <= A1_PRINTABLE[1]:
            return f"1:{scale}"
    return f"1:{STANDARD_SCALES[-1]}"


def rounded(points):
    return [[round(x, 4), round(y, 4)] for x, y in points]
