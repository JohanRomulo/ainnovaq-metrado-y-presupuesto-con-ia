import csv
import math
import os
import re
import unicodedata
import warnings
from collections import Counter, defaultdict

import ezdxf
import numpy as np
import pandas as pd
from ezdxf import bbox as ezbbox
from ezdxf import path as ezpath
from scipy.spatial import ConvexHull, cKDTree

from .taxonomy import CLASS_LIST, MODEL_CLASSES
from .timing import Laps

warnings.filterwarnings("ignore", category=pd.errors.PerformanceWarning)

HERE = os.path.dirname(os.path.abspath(__file__))
MAPPINGS_PATH = os.path.join(HERE, "data", "layer_block_mappings.csv")

UNIT_FACTORS = {1: 0.0254, 2: 0.3048, 4: 0.001, 5: 0.01, 6: 1.0, 14: 0.1}
CANDIDATE_TYPES = ["BLOCK", "CLOSED_POLYLINE", "HATCH", "LINE_PAIR", "LINE", "OPEN_POLYLINE", "ARC", "CIRCLE",
                   "ELLIPSE"]
HINT_CLASSES = list(MODEL_CLASSES) + [c for c in CLASS_LIST if c not in MODEL_CLASSES]
MODEL_INPUT = {"FLOOR_DRAIN": "DRAIN_OR_CLEANOUT", "CLEANOUT_BOX": "DRAIN_OR_CLEANOUT",
               "THREADED_CLEANOUT": "DRAIN_OR_CLEANOUT", "KITCHEN_SINK": "SINK"}
MAX_PAIR_LOOKUPS = 200
MAX_PAIR_NEIGHBOURS = 6

PARTIAL_FEATURES = ["pair_overlap", "pair_gap", "pair_linetype_class", "radius", "arc_span", "segment_count",
                    "blk_lines", "blk_arcs", "blk_circles", "blk_polylines", "blk_hatches", "blk_texts",
                    "blk_ellipses", "blk_inserts", "blk_quarter_arcs", "blk_non_uniform_scale", "blk_mirrored",
                    "hatch_pattern_grid", "hatch_pattern_lines", "hatch_pattern_material"]


def normalize(text):
    text = unicodedata.normalize("NFKD", str(text)).encode("ascii", "ignore").decode().upper()
    return re.sub(r"\s*\n\s*", " ", text.replace(".", ""))


def tokens(name):
    return [t for t in re.split(r"[^A-Z0-9]+", normalize(name)) if t]


def load_mappings(path=MAPPINGS_PATH):
    with open(path, encoding="utf-8") as fh:
        return [(normalize(row["name"]).strip(), row["elementType"].strip(), row["appliesTo"].strip().upper())
                for row in csv.DictReader(fh)]


def mappings_from_api(mappings):
    if mappings is None:
        return load_mappings()
    return [(normalize(m["name"]).strip(), m["elementType"], m["appliesTo"])
            for m in mappings if m["elementType"] in HINT_CLASSES]


def name_hints(name, mappings, scope):
    out = {}
    name_tokens = tokens(name)
    for pattern, element_class, applies_to in mappings:
        if applies_to not in ("BOTH", scope):
            continue
        for t in name_tokens:
            if t == pattern or (len(pattern) >= 4 and t.startswith(pattern)):
                out[element_class] = 1
                break
    return out


LAYER_DISCIPLINE = {
    "layer_disc_arch": re.compile(r"\b(ARQ|ARQUITECTURA)\b"),
    "layer_disc_struct": re.compile(r"\b(EST|ESTRUCTURA|ESTRUCTURAS)\b"),
    "layer_disc_elec": re.compile(r"\b(IIEE|IE|ELEC|ELECTRICAS?)\b"),
    "layer_disc_plumb": re.compile(r"\b(IISS|IS|SANIT|SANITARIAS?)\b"),
}
NEARBY_TEXT = {
    "txt_column": re.compile(r"^(C|COL)\s?-?\s?\d"),
    "txt_shear_wall": re.compile(r"^(P|PL)\s?-?\s?\d"),
    "txt_beam": re.compile(r"^V\s?-?\s?\d|VIGA|^VCH|^VS"),
    "txt_footing": re.compile(r"^Z\s?-?\s?\d|ZAPATA"),
    "txt_strip_foundation": re.compile(r"^CC\b|CIMIENTO"),
    "txt_retaining_wall": re.compile(r"^MC\b|CONTENCION"),
    "txt_diameter": re.compile(r"Ø|DIAM|\d\s*\"|\d/\d"),
    "txt_hot_water": re.compile(r"\bAC\b|CALIENTE"),
    "txt_cold_water": re.compile(r"\bAF\b|FRIA"),
    "txt_panel_board": re.compile(r"^T[DG]\b|TABLERO"),
    "txt_room_name": re.compile(r"SALA|COMEDOR|DORM|COCINA|BANO|SSHH|ESTUDIO|HALL|LAVANDERIA|PATIO"),
    "txt_slab": re.compile(r"ALIG|LOSA"),
    "txt_legend": re.compile(r"LEYENDA|SIMBOLOGIA|SALIDA|TOMACORRIENTE|INTERRUPTOR|TUBERIA|CIRCUITO|REGISTRO|SUMIDERO"),
    "txt_floor_level": re.compile(r"\bNPT\b|\bNFP\b|\bNTT\b|PISO|CERAMICO|PORCELANATO|CONTRAPISO|LOSETA"),
    "txt_foundation_beam": re.compile(r"^VC\s?-?\s?\d|VIGA DE CIMENTACION"),
    "txt_communications": re.compile(r"\bTV\b|\bDATA\b|TELEF|INTERCOM|CCTV"),
    "txt_gas": re.compile(r"\bGAS\b|\bGLP\b"),
}
SHEET_TITLE = {
    "sheet_arch": re.compile(r"ARQUITECTURA|DISTRIBUCION"),
    "sheet_formwork": re.compile(r"ENCOFRADO|ALIGERADO|TECHO"),
    "sheet_foundation": re.compile(r"CIMENTACION"),
    "sheet_elec": re.compile(r"ELECTRICA|ALUMBRADO|TOMACORRIENTES|IIEE"),
    "sheet_plumb": re.compile(r"SANITARIA|AGUA|DESAGUE|IISS"),
    "sheet_section": re.compile(r"\bCORTE\b|SECCION"),
    "sheet_elevation": re.compile(r"ELEVACION|FACHADA"),
    "sheet_detail": re.compile(r"DETALLE"),
    "sheet_schedule": re.compile(r"CUADRO|LEYENDA|SIMBOLOGIA"),
}

GRID_PATTERNS = ("NET", "SQUARE", "ANSI37", "AR-PARQ", "AR-HBONE", "DOTS", "GRID", "ANGLE")
LINE_PATTERNS = ("ANSI31", "ANSI32", "ANSI33", "ANSI34", "LINE")
MATERIAL_PATTERNS = ("AR-CONC", "AR-SAND", "EARTH", "GRAVEL", "AR-BRSTD", "AR-B816", "BRICK")


def hatch_pattern_kind(name):
    n = normalize(name)
    return (int(n.startswith(GRID_PATTERNS)), int(n.startswith(LINE_PATTERNS)),
            int(n.startswith(MATERIAL_PATTERNS)))


def oriented_box(points):
    P = np.asarray(points, dtype=float)
    if len(P) == 0:
        return 0, 0, 0, 0, 0, []
    if len(P) < 3:
        d = P[-1] - P[0]
        length = float(np.hypot(*d))
        c = P.mean(0)
        return float(c[0]), float(c[1]), length, 0.0, math.degrees(math.atan2(d[1], d[0])), [tuple(P[0]),
                                                                                           tuple(P[-1])]
    try:
        H = P[ConvexHull(P).vertices]
    except Exception:
        H = P
    E = np.diff(np.vstack([H, H[:1]]), axis=0)
    angles = np.unique(np.round(np.mod(np.arctan2(E[:, 1], E[:, 0]), np.pi / 2), 6))
    best = None
    for a in angles:
        c, s = math.cos(a), math.sin(a)
        R = np.array([[c, s], [-s, c]])
        Q = H @ R.T
        mn, mx = Q.min(0), Q.max(0)
        area = (mx - mn).prod()
        if best is None or area < best[0]:
            best = (area, a, mn, mx, R)
    _, a, mn, mx, R = best
    w, h = mx - mn
    centre = R.T @ ((mn + mx) / 2)
    corners = [tuple(R.T @ np.array(p)) for p in ((mn[0], mn[1]), (mx[0], mn[1]), (mx[0], mx[1]), (mn[0], mx[1]))]
    angle = math.degrees(a) if w >= h else math.degrees(a) + 90
    return float(centre[0]), float(centre[1]), float(max(w, h)), float(min(w, h)), angle % 180, corners


MAX_CURVE_SEGMENTS = 200


def flat_path(path, tolerance):
    try:
        vertices = list(path.control_vertices())
        if vertices:
            xs = [v.x for v in vertices]
            ys = [v.y for v in vertices]
            size = max(max(xs) - min(xs), max(ys) - min(ys))
            tolerance = max(tolerance, size / MAX_CURVE_SEGMENTS ** 2)
        return [(q.x, q.y) for q in path.flattening(tolerance, segments=4)]
    except Exception:
        return []


def arc_points(arc, sagitta=0.01):
    span = math.radians((arc.dxf.end_angle - arc.dxf.start_angle) % 360 or 360)
    radius = arc.dxf.radius
    if radius > 2 * sagitta:
        count = math.ceil(span / (2 * math.acos(1 - sagitta / radius)))
        if count <= 72:
            return [(v.x, v.y) for v in arc.flattening(sagitta)]
    else:
        count = 4
    return [(v.x, v.y) for v in arc.vertices(arc.angles(min(count, 72) + 1))]


def loop_length(points):
    if len(points) < 2:
        return 0.0
    return float(sum(math.dist(points[k], points[(k + 1) % len(points)]) for k in range(len(points))))


def polygon_area(points):
    P = np.asarray(points, dtype=float)
    if len(P) < 3:
        return 0.0
    x, y = P[:, 0], P[:, 1]
    return float(abs(np.dot(x, np.roll(y, -1)) - np.dot(y, np.roll(x, -1))) / 2)


def linetype_class(name):
    n = normalize(name)
    if n in ("", "CONTINUOUS", "BYLAYER", "BYBLOCK") or "CONT" in n:
        return 0
    if any(k in n for k in ("HIDDEN", "DASHED", "OCULT", "TRAZ", "DASH")) and "DOT" not in n:
        return 1
    if any(k in n for k in ("CENTER", "DASHDOT", "PHANTOM", "DIVIDE", "EJE", "DOT")):
        return 2
    return 3


def estimate_unit_factor(coords):
    if len(coords) == 0:
        return 1.0
    C = np.asarray(coords)
    diagonal = float(np.hypot(*(np.percentile(C, 98, 0) - np.percentile(C, 2, 0))))
    if diagonal > 20000:
        return 0.001
    if diagonal > 800:
        return 0.01
    return 1.0


CONTAINER_SIDE = 3.0
CONTAINER_ENTITIES = 200
COMPOSITE_TYPES = ("DIMENSION", "ARC_DIMENSION", "LARGE_RADIAL_DIMENSION", "LEADER", "MULTILEADER", "MLINE")
MAX_BLOCK_DEPTH = 4


def printed_layers(doc):
    return {layer.dxf.name.lower() for layer in doc.layers
            if not layer.is_off() and not layer.is_frozen() and layer.dxf.get("plot", 1)
            and normalize(layer.dxf.name) != "DEFPOINTS"}


def inherit(entity, parent):
    if entity.dxf.get("layer", "0") == "0":
        entity.dxf.layer = parent.dxf.get("layer", "0")
    if entity.dxf.get("color", 256) == 0:
        entity.dxf.color = parent.dxf.get("color", 256)
    if normalize(entity.dxf.get("linetype", "BYLAYER")) == "BYBLOCK":
        entity.dxf.linetype = parent.dxf.get("linetype", "BYLAYER")
    if entity.dxf.get("lineweight", -1) == -2:
        entity.dxf.lineweight = parent.dxf.get("lineweight", -1)


def drawn_entities(doc, factor):
    printed = printed_layers(doc)
    sizes = {}

    def is_container(insert):
        name = insert.dxf.name
        if name not in sizes:
            block = doc.blocks.get(name)
            side = 0.0
            if block is not None:
                try:
                    extents = ezbbox.extents(block, fast=True)
                    if extents.has_data:
                        side = max(extents.size.x, extents.size.y)
                except Exception:
                    pass
            sizes[name] = (side, len(block) if block is not None else 0)
        side, count = sizes[name]
        scale = max(abs(insert.dxf.get("xscale", 1)), abs(insert.dxf.get("yscale", 1)))
        return count >= CONTAINER_ENTITIES or side * scale * factor > CONTAINER_SIDE

    def pieces(e):
        try:
            return list(e.virtual_entities())
        except Exception:
            return []

    def walk(entities, prefix, parent, depth):
        for k, e in enumerate(entities):
            if parent is not None:
                source = getattr(e, "source_of_copy", None)
                own = source.dxf.handle if source is not None and source.dxf.handle else f"#{k}"
                inherit(e, parent)
                e.dxf.handle = prefix + own
            if e.dxf.get("layer", "0").lower() not in printed:
                continue
            t = e.dxftype()
            if t == "INSERT":
                for j, a in enumerate(getattr(e, "attribs", ())):
                    if not a.is_invisible and a.dxf.get("layer", "0").lower() in printed:
                        if not a.dxf.handle:
                            a.dxf.handle = f"{e.dxf.handle}@{j}"
                        yield a
                if depth < MAX_BLOCK_DEPTH and is_container(e):
                    yield from walk(pieces(e), e.dxf.handle + ">", e, depth + 1)
                    continue
            elif t in COMPOSITE_TYPES:
                if depth < MAX_BLOCK_DEPTH:
                    yield from walk(pieces(e), e.dxf.handle + (">" if t == "MLINE" else "~"), e, depth + 1)
                continue
            yield e

    yield from walk(doc.modelspace(), "", None, 0)


class EntityRef:
    __slots__ = ("handle", "layer", "linetype", "color", "lineweight")

    def __init__(self, e):
        self.handle = e.dxf.handle
        self.layer = e.dxf.get("layer", "0")
        self.linetype = e.dxf.get("linetype", "BYLAYER")
        self.color = e.dxf.get("color", 256)
        self.lineweight = e.dxf.get("lineweight", -1)

    @property
    def dxf(self):
        return self

    def get(self, name, default=None):
        value = getattr(self, name, None)
        return default if value is None else value


class FeatureExtractor:

    def __init__(self, mappings=None, unit_factor=None):
        self.mappings = mappings if mappings is not None else load_mappings()
        self.confirmed_factor = unit_factor

    def unit_factor(self, doc, coords):
        if self.confirmed_factor:
            return self.confirmed_factor, "CONFIRMED"
        declared = doc.header.get("$INSUNITS", 0)
        if declared in UNIT_FACTORS:
            return UNIT_FACTORS[declared], "DECLARED"
        return estimate_unit_factor(coords), "ESTIMATED"

    def first_factor(self, doc):
        if self.confirmed_factor:
            return self.confirmed_factor
        declared = doc.header.get("$INSUNITS", 0)
        if declared in UNIT_FACTORS:
            return UNIT_FACTORS[declared]
        lo, hi = doc.header.get("$EXTMIN"), doc.header.get("$EXTMAX")
        try:
            return estimate_unit_factor([(lo[0], lo[1]), (hi[0], hi[1])])
        except (TypeError, IndexError):
            return 1.0

    def block_info(self, doc, name, cache, depth=0):
        if name in cache:
            return cache[name]
        block = doc.blocks.get(name)
        counts = Counter()
        quarter_arcs = 0
        if block is not None:
            for e in block:
                t = e.dxftype()
                counts[t] += 1
                if t == "ARC":
                    span = (e.dxf.end_angle - e.dxf.start_angle) % 360
                    if 75 <= span <= 105:
                        quarter_arcs += 1
                elif t == "INSERT" and depth < 3:
                    nested = self.block_info(doc, e.dxf.name, cache, depth + 1)
                    counts.update({k: v for k, v in nested["counts"].items() if k != "INSERT"})
                    quarter_arcs += nested["quarter_arcs"]
            try:
                bb = ezbbox.extents(block)
                extent = (bb.extmin.x, bb.extmin.y, bb.extmax.x, bb.extmax.y) if bb.has_data else (0, 0, 0, 0)
            except Exception:
                extent = (0, 0, 0, 0)
        else:
            extent = (0, 0, 0, 0)
        info = {"counts": counts, "quarter_arcs": quarter_arcs, "extent": extent}
        cache[name] = info
        return info

    def extract(self, path_or_doc):
        doc = ezdxf.readfile(path_or_doc) if isinstance(path_or_doc, str) else path_or_doc
        msp = doc.modelspace()
        layers = {layer.dxf.name: layer for layer in doc.layers}

        def style(e):
            layer = layers.get(e.dxf.get("layer", "0"))
            linetype = e.dxf.get("linetype", "BYLAYER")
            if normalize(linetype) in ("BYLAYER", "BYBLOCK") and layer is not None:
                linetype = layer.dxf.get("linetype", "Continuous")
            color = e.dxf.get("color", 256)
            if color in (0, 256) and layer is not None:
                color = abs(layer.dxf.get("color", 7))
            lineweight = e.dxf.get("lineweight", -1)
            if lineweight < 0 and layer is not None:
                lineweight = layer.dxf.get("lineweight", -3)
            return linetype_class(linetype), int(color), max(0, int(lineweight))

        laps = Laps("extract")
        segments, raw, texts, coords = [], [], [], []
        text_handles = []
        block_cache = {}
        tolerance = 0.01
        for e in drawn_entities(doc, self.first_factor(doc)):
            t = e.dxftype()
            try:
                if t == "LINE":
                    a, b = e.dxf.start, e.dxf.end
                    segments.append((EntityRef(e), (a.x, a.y), (b.x, b.y)))
                    coords += [(a.x, a.y), (b.x, b.y)]
                elif t in ("LWPOLYLINE", "POLYLINE"):
                    if t == "LWPOLYLINE":
                        pts = [(p[0], p[1]) for p in e.get_points("xy")]
                        bulge = any(abs(p[0]) > 1e-9 for p in e.get_points("b"))
                        closed = e.closed
                    else:
                        if e.is_3d_polyline or e.is_poly_face_mesh or e.is_polygon_mesh:
                            continue
                        pts = [(v.dxf.location.x, v.dxf.location.y) for v in e.vertices]
                        bulge = any(abs(v.dxf.get("bulge", 0)) > 1e-9 for v in e.vertices)
                        closed = e.is_closed
                    if len(pts) < 2:
                        continue
                    if len(pts) > 2 and math.dist(pts[0], pts[-1]) < 1e-6:
                        closed = True
                        pts = pts[:-1]
                    coords += pts
                    if not closed and len(pts) == 2 and not bulge:
                        segments.append((EntityRef(e), pts[0], pts[1]))
                    else:
                        if bulge:
                            pts = flat_path(ezpath.make_path(e), tolerance) or pts
                        raw.append(("CLOSED_POLYLINE" if closed else "OPEN_POLYLINE", [EntityRef(e)], pts,
                                    {"has_curves": int(bulge)}))
                elif t in ("HATCH", "SOLID", "TRACE"):
                    if t == "HATCH":
                        pts, area, perimeter = [], 0.0, 0.0
                        for p in ezpath.from_hatch(e):
                            v = flat_path(p, tolerance)
                            pts += v
                            area += polygon_area(v)
                            perimeter += loop_length(v)
                        solid = int(bool(e.dxf.solid_fill))
                        pattern = "" if solid else e.dxf.get("pattern_name", "")
                    else:
                        pts = [(v.x, v.y) for v in e.wcs_vertices()]
                        area = polygon_area(pts)
                        perimeter = loop_length(pts)
                        solid, pattern = 1, ""
                    if len(pts) < 3:
                        continue
                    coords += pts[:8]
                    grid, lines, material = hatch_pattern_kind(pattern)
                    raw.append(("HATCH", [EntityRef(e)], pts, {"hatch_area": area, "hatch_perimeter": perimeter, "solid_fill": solid,
                                                    "pattern_fill": int(not solid), "hatch_pattern_grid": grid,
                                                    "hatch_pattern_lines": lines,
                                                    "hatch_pattern_material": material}))
                elif t == "ARC":
                    c = e.dxf.center
                    pts = arc_points(e) if e.dxf.radius > 0 else [(c.x, c.y)]
                    span = (e.dxf.end_angle - e.dxf.start_angle) % 360
                    raw.append(("ARC", [EntityRef(e)], pts, {"radius": e.dxf.radius, "arc_span": span}))
                    coords += pts[::4]
                elif t == "CIRCLE":
                    c, rr = e.dxf.center, e.dxf.radius
                    pts = [(c.x + rr * math.cos(k * math.pi / 8), c.y + rr * math.sin(k * math.pi / 8))
                           for k in range(16)]
                    raw.append(("CIRCLE", [EntityRef(e)], pts, {"radius": rr}))
                    coords.append((c.x, c.y))
                elif t in ("ELLIPSE", "SPLINE"):
                    pts = flat_path(ezpath.make_path(e), tolerance)
                    if len(pts) >= 2:
                        raw.append(("ELLIPSE" if t == "ELLIPSE" else "OPEN_POLYLINE", [EntityRef(e)], pts, {"has_curves": 1}))
                        coords += pts[::4]
                elif t == "INSERT":
                    info = self.block_info(doc, e.dxf.name, block_cache)
                    x0, y0, x1, y1 = info["extent"]
                    sx, sy = e.dxf.get("xscale", 1), e.dxf.get("yscale", 1)
                    rot = math.radians(e.dxf.get("rotation", 0))
                    ip = e.dxf.insert
                    local = [(x0, y0), (x1, y0), (x1, y1), (x0, y1)]
                    pts = [(ip.x + (x * sx) * math.cos(rot) - (y * sy) * math.sin(rot),
                            ip.y + (x * sx) * math.sin(rot) + (y * sy) * math.cos(rot)) for x, y in local]
                    raw.append(("BLOCK", [EntityRef(e)], pts, {"info": info, "sx": sx, "sy": sy, "block": e.dxf.name}))
                    coords.append((ip.x, ip.y))
                elif t in ("TEXT", "MTEXT", "ATTRIB"):
                    text = e.plain_text() if t == "MTEXT" else e.dxf.text
                    p = e.dxf.insert
                    if t != "MTEXT" and e.dxf.get("halign", 0) + e.dxf.get("valign", 0) > 0:
                        p = e.dxf.get("align_point", p)
                    texts.append((p.x, p.y, normalize(text)))
                    text_handles.append(e.dxf.handle)
            except Exception:
                continue

        f, unit_source = self.unit_factor(doc, coords)

        laps.mark("walk_entities")
        pairs, singles = self._pair_lines(segments, f)
        laps.mark("pair_lines")

        rows = []

        def base(candidate_type, entities, pts_m, extra):
            cx, cy, length, width, angle, corners = oriented_box(pts_m)
            lt, color, lineweight = style(entities[0])
            d = {"candidate_type": candidate_type, "handles": ";".join(x.dxf.handle for x in entities),
                 "entity_count": len(entities), "layer": entities[0].dxf.get("layer", "0"), "block": "",
                 "cx": cx, "cy": cy, "length": length, "width": width, "angle": angle, "area": 0.0,
                 "perimeter": 0.0, "vertex_count": len(pts_m), "closed": 0, "has_curves": 0,
                 "linetype_class": lt, "color": color,
                 "is_gray": int(color in (8, 9, 250, 251, 252, 253, 254)), "lineweight": lineweight,
                 "solid_fill": 0, "pattern_fill": 0, "outline": corners}
            if candidate_type in ("OPEN_POLYLINE", "LINE", "ARC", "ELLIPSE"):
                step = max(1, len(pts_m) // 200)
                d["outline"] = [tuple(p) for p in pts_m[::step]] + (
                    [tuple(pts_m[-1])] if (len(pts_m) - 1) % step else [])
            d.update(extra)
            return d

        for e1, e2, gap, overlap, pts in pairs:
            pm = [(x * f, y * f) for x, y in pts]
            rows.append(base("LINE_PAIR", [e1, e2], pm, {"pair_overlap": overlap * f, "pair_gap": gap * f,
                                                         "pair_linetype_class": style(e2)[0]}))
        for e, a, b in singles:
            rows.append(base("LINE", [e], [(a[0] * f, a[1] * f), (b[0] * f, b[1] * f)], {}))

        closed_raw = [c for c in raw if c[0] == "CLOSED_POLYLINE"]
        other_raw = [c for c in raw if c[0] != "CLOSED_POLYLINE"]
        closed_rows = []
        for candidate_type, entities, pts, ex in closed_raw:
            pm = [(x * f, y * f) for x, y in pts]
            d = base(candidate_type, entities, pm, {"has_curves": ex.get("has_curves", 0)})
            d["closed"] = 1
            d["area"] = polygon_area(pm)
            d["perimeter"] = float(sum(math.dist(pm[k], pm[(k + 1) % len(pm)]) for k in range(len(pm))))
            d["shape_perimeter"] = d["perimeter"]
            closed_rows.append(d)
        tree = cKDTree(np.array([[d["cx"], d["cy"]] for d in closed_rows])) if closed_rows else None
        for candidate_type, entities, pts, ex in other_raw:
            pm = [(x * f, y * f) for x, y in pts]
            if candidate_type == "HATCH":
                cx, cy, length, width, _, _ = oriented_box(pm)
                merged = None
                if tree is not None:
                    for k in tree.query_ball_point([cx, cy], r=max(0.02, 0.05 * length)):
                        dk = closed_rows[k]
                        if (abs(dk["length"] - length) <= 0.05 * length + 0.01
                                and abs(dk["width"] - width) <= 0.05 * max(width, 0.05) + 0.01):
                            merged = dk
                            break
                if merged is not None:
                    merged["handles"] += ";" + entities[0].dxf.handle
                    merged["entity_count"] += 1
                    merged["solid_fill"] = max(merged["solid_fill"], ex["solid_fill"])
                    merged["pattern_fill"] = max(merged["pattern_fill"], ex["pattern_fill"])
                    for k in ("hatch_pattern_grid", "hatch_pattern_lines", "hatch_pattern_material"):
                        merged[k] = max(merged.get(k, 0), ex[k])
                    continue
                d = base(candidate_type, entities, pm, {k: ex[k] for k in (
                    "solid_fill", "pattern_fill", "hatch_pattern_grid", "hatch_pattern_lines",
                    "hatch_pattern_material")})
                d["closed"] = 1
                d["area"] = ex["hatch_area"] * f * f
                d["shape_perimeter"] = ex["hatch_perimeter"] * f
                rows.append(d)
            elif candidate_type == "BLOCK":
                info = ex["info"]
                counts = info["counts"]
                d = base(candidate_type, entities, pm, {"block": ex["block"]})
                d.update({"blk_lines": counts["LINE"], "blk_arcs": counts["ARC"], "blk_circles": counts["CIRCLE"],
                          "blk_polylines": counts["LWPOLYLINE"] + counts["POLYLINE"],
                          "blk_hatches": counts["HATCH"] + counts["SOLID"],
                          "blk_texts": counts["TEXT"] + counts["MTEXT"] + counts["ATTDEF"],
                          "blk_ellipses": counts["ELLIPSE"], "blk_inserts": counts["INSERT"],
                          "blk_quarter_arcs": info["quarter_arcs"],
                          "blk_non_uniform_scale": int(abs(abs(ex["sx"]) - abs(ex["sy"]))
                                                       > 1e-6 * max(abs(ex["sx"]), 1e-9)),
                          "blk_mirrored": int(ex["sx"] * ex["sy"] < 0)})
                d["area"] = d["length"] * d["width"]
                rows.append(d)
            elif candidate_type in ("ARC", "CIRCLE"):
                d = base(candidate_type, entities, pm, {"radius": ex["radius"] * f,
                                                        "arc_span": ex.get("arc_span", 360.0)})
                if candidate_type == "CIRCLE":
                    d["closed"] = 1
                    d["area"] = math.pi * (ex["radius"] * f) ** 2
                rows.append(d)
            else:
                d = base(candidate_type, entities, pm, {"has_curves": ex.get("has_curves", 0)})
                d["perimeter"] = float(sum(math.dist(pm[k], pm[k + 1]) for k in range(len(pm) - 1)))
                d["segment_count"] = len(pm) - 1
                rows.append(d)
        rows += closed_rows
        if not rows:
            return pd.DataFrame(), {"unit_factor": f, "unit_source": unit_source}

        df = pd.DataFrame(rows)
        for c in PARTIAL_FEATURES:
            if c not in df:
                df[c] = np.nan
        df["aspect_ratio"] = df["length"] / df["width"].clip(lower=1e-3)
        df["log_length"] = np.log10(df["length"].clip(lower=1e-4))
        df["log_width"] = np.log10(df["width"].clip(lower=1e-4))
        df["log_area"] = np.log10(df["area"].clip(lower=1e-6))
        df["wall_thickness"] = np.where(df["candidate_type"] == "LINE_PAIR", df["pair_gap"], df["width"])
        if "shape_perimeter" not in df:
            df["shape_perimeter"] = np.nan
        df["shape_thickness"] = np.where(df["shape_perimeter"] > 0,
                                         2 * df["area"] / df["shape_perimeter"].where(df["shape_perimeter"] > 0), np.nan)
        df["annotation"] = df["handles"].str.contains("~", regex=False).astype(int)

        laps.mark("build_candidates")
        cache = {}
        for column, scope, prefix in (("layer", "LAYER", "layer_hint_"), ("block", "BLOCK", "block_hint_")):
            values = df[column].fillna("").astype(str)
            hints = np.zeros((len(df), len(HINT_CLASSES)), dtype=np.int8)
            for i, v in enumerate(values):
                key = (scope, v)
                if key not in cache:
                    cache[key] = name_hints(v, self.mappings, scope) if v else {}
                for element_class in cache[key]:
                    hints[i, HINT_CLASSES.index(element_class)] = 1
                    if element_class in MODEL_INPUT:
                        hints[i, HINT_CLASSES.index(MODEL_INPUT[element_class])] = 1
            df = pd.concat([df, pd.DataFrame(hints, index=df.index, columns=[prefix + c for c in HINT_CLASSES])],
                           axis=1)
        layer_tokens = df["layer"].map(lambda s: " ".join(tokens(s)))
        for k, rx in LAYER_DISCIPLINE.items():
            df[k] = layer_tokens.map(lambda s: int(bool(rx.search(s))))
        df["layer_is_zero"] = (df["layer"].astype(str) == "0").astype(int)

        laps.mark("layer_hints")
        df = df.copy()
        self._context(df, texts, f)
        df = df.copy()
        laps.mark("context")
        meta = {"unit_factor": f, "unit_source": unit_source, "entity_count": len(msp), "candidate_count": len(df),
                "text_count": len(texts),
                "texts": [{"x": x * f, "y": y * f, "text": t, "handle": h}
                          for (x, y, t), h in zip(texts, text_handles)]}
        return df, meta

    def _pair_lines(self, segments, f):
        if not segments:
            return [], []
        A = np.array([s[1] for s in segments], float)
        B = np.array([s[2] for s in segments], float)
        D = B - A
        lengths = np.hypot(D[:, 0], D[:, 1])
        valid = lengths > 1e-9
        angle = np.degrees(np.arctan2(D[:, 1], D[:, 0])) % 180
        key = np.round(angle / 0.5).astype(int) % 360
        groups = defaultdict(list)
        for i in np.where(valid)[0]:
            groups[key[i]].append(i)
        keys = sorted(groups)
        bins, current = [], []
        for k in keys:
            if current and (k - current[-1]) > 1:
                bins.append(current)
                current = []
            current.append(k)
        if current:
            bins.append(current)
        if len(bins) > 1 and bins[0][0] == 0 and bins[-1][-1] == 359:
            bins[0] = bins[-1] + bins[0]
            bins.pop()
        gap_min, gap_max = 0.03 / f, 0.7 / f
        edges, directions = [], []
        for b in bins:
            idx = np.array([i for k in b for i in groups[k]])
            if len(idx) < 2:
                continue
            a = math.radians(float(np.median(angle[idx])))
            u = np.array([math.cos(a), math.sin(a)])
            n = np.array([-u[1], u[0]])
            directions.append((u, n))
            direction = len(directions) - 1
            offset = (A[idx] + B[idx]) / 2 @ n
            t1 = A[idx] @ u
            t2 = B[idx] @ u
            lo, hi = np.minimum(t1, t2), np.maximum(t1, t2)
            order = np.argsort(offset)
            sorted_offset = offset[order]
            for p in range(len(order)):
                q, found = p + 1, 0
                while (q < len(order) and q <= p + MAX_PAIR_LOOKUPS and found < MAX_PAIR_NEIGHBOURS
                       and sorted_offset[q] - sorted_offset[p] <= gap_max):
                    gap = sorted_offset[q] - sorted_offset[p]
                    if gap >= gap_min:
                        i, j = order[p], order[q]
                        overlap = min(hi[i], hi[j]) - max(lo[i], lo[j])
                        shorter = min(hi[i] - lo[i], hi[j] - lo[j])
                        if overlap > 0.05 / f and overlap >= 0.5 * shorter:
                            edges.append((float(gap), float(overlap), int(idx[i]), int(idx[j]), direction,
                                          float(max(lo[i], lo[j])), float(min(hi[i], hi[j])),
                                          float(sorted_offset[p]), float(sorted_offset[q])))
                            found += 1
                    q += 1
        signature = [(s[0].dxf.get("layer", "0"), normalize(s[0].dxf.get("linetype", "BYLAYER")),
                      s[0].dxf.get("color", 256)) for s in segments]
        edges.sort(key=lambda x: (signature[x[2]] != signature[x[3]], x[0]))
        used = np.zeros(len(segments), bool)
        pairs = []
        for gap, overlap, i, j, direction, t0, t1, o0, o1 in edges:
            if used[i] or used[j]:
                continue
            used[i] = used[j] = True
            u, n = directions[direction]
            pts = [tuple(u * t0 + n * o0), tuple(u * t1 + n * o0), tuple(u * t1 + n * o1), tuple(u * t0 + n * o1)]
            pairs.append((segments[i][0], segments[j][0], gap, overlap, pts))
        singles = [segments[i] for i in range(len(segments)) if not used[i]]
        return pairs, singles

    @staticmethod
    def _regions(XY, r=4.0, min_size=40):
        n = len(XY)
        if n < 2:
            return np.zeros(n, int)
        side = r / math.sqrt(2)
        cells = {}
        for i, key in enumerate(map(tuple, np.floor(XY / side).astype(np.int64))):
            cells.setdefault(key, []).append(i)
        parent = {key: key for key in cells}

        def find(k):
            while parent[k] != k:
                parent[k] = parent[parent[k]]
                k = parent[k]
            return k

        trees = {}
        for key, members in cells.items():
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    other = (key[0] + dx, key[1] + dy)
                    if other <= key or other not in cells or find(other) == find(key):
                        continue
                    if other not in trees:
                        trees[other] = cKDTree(XY[cells[other]])
                    d, _ = trees[other].query(XY[members], distance_upper_bound=r * (1 + 1e-9))
                    if np.isfinite(d).any() and (d <= r).any():
                        parent[find(other)] = find(key)
        root = np.empty(n, dtype=object)
        for key, members in cells.items():
            for i in members:
                root[i] = find(key)
        labels = np.empty(n, int)
        order = {}
        for i in range(n):
            labels[i] = order.setdefault(root[i], len(order))
        k = len(order)
        sizes = np.bincount(labels, minlength=k)
        large = np.where(sizes >= min(min_size, sizes.max()))[0]
        is_large = np.isin(labels, large)
        if (~is_large).any():
            tree = cKDTree(XY[is_large])
            _, idx = tree.query(XY[~is_large])
            labels[~is_large] = labels[is_large][idx]
        _, labels = np.unique(labels, return_inverse=True)
        return labels

    def _context(self, df, texts, f):
        XY = df[["cx", "cy"]].to_numpy()
        region = self._regions(XY)
        df["region"] = region
        is_wall = (((df["candidate_type"] == "LINE_PAIR") & df["pair_gap"].between(0.08, 0.36) & (df["length"] > 0.4))
                   | ((df["candidate_type"] == "CLOSED_POLYLINE") & df["width"].between(0.08, 0.36)
                      & (df["aspect_ratio"] > 3))).to_numpy()
        wall_points, wall_region = [], []
        for corners, rg in zip(df.loc[is_wall, "outline"], region[is_wall]):
            if len(corners) < 4:
                continue
            a = (np.array(corners[0]) + np.array(corners[3])) / 2
            b = (np.array(corners[1]) + np.array(corners[2])) / 2
            k = max(2, int(np.hypot(*(b - a)) / 0.25))
            wall_points += list(a + (b - a) * np.linspace(0, 1, k)[:, None])
            wall_region += [rg] * k
        Pw, Rw = ((np.array(wall_points), np.array(wall_region)) if wall_points
                  else (np.zeros((0, 2)), np.zeros(0, int)))
        df["dist_to_wall"] = np.minimum(cKDTree(Pw).query(XY)[0], 20.0) if len(Pw) else 20.0
        outside = np.zeros(len(df))
        rel_x = np.zeros(len(df))
        rel_y = np.zeros(len(df))
        if texts:
            T = np.array([(x * f, y * f) for x, y, _ in texts])
            text_region = region[cKDTree(XY).query(T)[1]]
        sheet_titles = {k: np.zeros(len(df), int) for k in SHEET_TITLE}
        stats = {k: np.zeros(len(df)) for k in ("sheet_frac_dashed", "sheet_frac_blocks", "sheet_frac_filled",
                                                 "sheet_frac_colored", "sheet_log_count")}
        lt = df["linetype_class"].to_numpy()
        ct = df["candidate_type"].to_numpy()
        filled = (df["solid_fill"] + df["pattern_fill"]).to_numpy() > 0
        colored = ~df["color"].isin([7, 8, 9, 250, 251, 252, 253, 254, 256]).to_numpy()
        for rg in np.unique(region):
            m = region == rg
            P = Pw[Rw == rg]
            if len(P) >= 8:
                lo, hi = np.percentile(P, 1, 0) - 1.0, np.percentile(P, 99, 0) + 1.0
            else:
                lo, hi = np.percentile(XY[m], 5, 0), np.percentile(XY[m], 95, 0)
            dx = np.maximum(0, np.maximum(lo[0] - XY[m, 0], XY[m, 0] - hi[0]))
            dy = np.maximum(0, np.maximum(lo[1] - XY[m, 1], XY[m, 1] - hi[1]))
            outside[m] = np.minimum(np.hypot(dx, dy), 50.0)
            rel_x[m] = (XY[m, 0] - lo[0]) / max(hi[0] - lo[0], 1e-6)
            rel_y[m] = (XY[m, 1] - lo[1]) / max(hi[1] - lo[1], 1e-6)
            all_text = " ".join(texts[i][2] for i in np.where(text_region == rg)[0]) if texts else ""
            for k, rx in SHEET_TITLE.items():
                sheet_titles[k][m] = int(bool(rx.search(all_text)))
            stats["sheet_frac_dashed"][m] = (lt[m] == 1).mean()
            stats["sheet_frac_blocks"][m] = (ct[m] == "BLOCK").mean()
            stats["sheet_frac_filled"][m] = filled[m].mean()
            stats["sheet_frac_colored"][m] = colored[m].mean()
            stats["sheet_log_count"][m] = math.log10(m.sum() + 1)
        df["dist_outside_building"] = outside
        df["rel_pos_x"] = rel_x
        df["rel_pos_y"] = rel_y
        tree = cKDTree(XY)
        df["neighbors_1m"] = tree.query_ball_point(XY, r=1.0, return_length=True) - 1
        df["neighbors_3m"] = tree.query_ball_point(XY, r=3.0, return_length=True) - 1
        signature = (df["region"].astype(str) + "|" + df["candidate_type"] + "|" + df["length"].round(2).astype(str)
                     + "|" + df["width"].round(2).astype(str) + "|" + df["block"].astype(str))
        df["log_repetitions"] = np.log1p(signature.map(signature.value_counts()) - 1)
        for k in NEARBY_TEXT:
            df[k] = 0
        if texts:
            categories = np.zeros((len(texts), len(NEARBY_TEXT)), np.int8)
            for i, (_, _, s) in enumerate(texts):
                for j, rx in enumerate(NEARBY_TEXT.values()):
                    if rx.search(s):
                        categories[i, j] = 1
            text_tree = cKDTree(T)
            radius = np.clip(0.5 * df["length"].to_numpy() + 0.5, 0.6, 2.5)
            M = np.zeros((len(XY), len(NEARBY_TEXT)), int)
            for k0 in range(0, len(XY), 2000):
                near = text_tree.query_ball_point(XY[k0:k0 + 2000], r=radius[k0:k0 + 2000])
                for i, v in enumerate(near):
                    if v:
                        M[k0 + i] = categories[v].sum(0)
            for j, k in enumerate(NEARBY_TEXT):
                df[k] = np.minimum(M[:, j], 5)
        for k in SHEET_TITLE:
            df[k] = sheet_titles[k]
        for k, v in stats.items():
            df[k] = v


NOT_FEATURES = {"candidate_type", "handles", "layer", "block", "cx", "cy", "outline", "angle", "rel_pos_x",
                "rel_pos_y", "region", "label", "label_is_pure", "drawing", "sheet_kind", "layer_style", "seed",
                "view_type", "view_index", "file_kind", "scale", "test_set", "annotation",
                "shape_perimeter"}


def model_columns(df):
    return [c for c in df.columns if c not in NOT_FEATURES and pd.api.types.is_numeric_dtype(df[c])]


def to_matrix(df, columns):
    X = df.reindex(columns=columns).astype(float).fillna(0.0).to_numpy()
    T = np.stack([(df["candidate_type"] == t).to_numpy() for t in CANDIDATE_TYPES], 1).astype(float)
    return np.hstack([X, T])


def matrix_names(columns):
    return list(columns) + ["type_" + t for t in CANDIDATE_TYPES]
