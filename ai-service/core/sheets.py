import math
import re
from collections import Counter

import numpy as np

from .features import normalize
from .view_features import to_view_matrix, view_features

GAP_SHARE = 0.012
MIN_FRAME_CANDIDATES = 25
MIN_VIEW_CANDIDATES = 4
ATTACHMENT_SIZE, ATTACHMENT_GAPS, ATTACHMENT_RATIO = 30, 4, 4
UNTITLED_MERGE_SHARE = 0.5
SURE_VIEW_TYPE = 0.9
MIN_LOOSE_SHEET_CANDIDATES = 150
FRAME_PROPORTION = (1.2, 1.7)
FRAME_MIN_SHARE = 0.2
CROWDED_CELL = 40
LOOSE_SHEET_GAP_SHARE = 0.03

FLOOR_NAME = (r"(?:PRIMER|SEGUNDO|TERCER|CUARTO|QUINTO|SEXTO|SEPTIMO|OCTAVO|\d+\s*(?:ER|DO|RO|TO|VO|NO|MO)?)\s*"
              r"(?:PISO|NIVEL|PLANTA)|SOTANO|SEMISOTANO|MEZZANINE")
TITLE = re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?(?:PLANTA|CORTE|SECCION|DETALLE|ELEVACION|FACHADA|CUADRO|LEYENDA|"
                   r"SIMBOLOGIA|ENCOFRADO|CIMENTACION|ALIGERADO|DISTRIBUCION|INSTALACIONES|ALUMBRADO|"
                   r"ESTRUCTURAS|ARQUITECTURA|AGUA|TECHO|AZOTEA|DIAGRAMA|ESQUEMA|ISOMETRI\w*|" + FLOOR_NAME + r")\b")
BOXED_TITLE = re.compile(r"CUADRO|LEYENDA|SIMBOLOGIA")
OWN_VIEW_TITLE = re.compile(r"CUADRO|LEYENDA|SIMBOLOGIA|DETALLE|\bCORTE\b|SECCION|ELEVACION|FACHADA")
SHEET_CODE = re.compile(r"\bLAM(?:INA)?\b\s*:?\s*N?\s*([A-Z]{0,3}\s*-?\s*\d{1,3}[A-Z]?)")
BARE_CODE = re.compile(r"^([A-Z]{1,3}-\d{1,3}[A-Z]?)$")
SCALE = re.compile(r"\bESC(?:ALA)?\b\s*:?\s*1\s*[/:]\s*(\d{1,4})")
BARE_SCALE = re.compile(r"^\s*1\s*[/:]\s*(\d{1,4})\s*$")
NAME_LABEL = re.compile(r"^\s*(?:PLANO|NOMBRE DEL PLANO|DESCRIPCION|CONTENIDO)\s*:?\s*$")
SHEET_LABEL = re.compile(r"^\s*LAM(?:INA)?\s*N?\s*:?\s*$")
MAX_TITLE_LENGTH = 60
NOT_A_NAME = re.compile(r"\bLAM(?:INA)?\b|\bESC(?:ALA)?\b|FECHA|PROYECTO|PROPIETARIO|DIBUJ|REVIS|^[\d\W]+$")
FLOORS = [(re.compile(r"SEMI ?SOTANO"), "SS"), (re.compile(r"(?:SEGUNDO|2DO|\b2) ?SOTANO|SOTANO ?(?:2|II)\b"), "S2"),
          (re.compile(r"SOTANO"), "S1"),
          (re.compile(r"PRIMER|1ER|\b1 ?(?:PISO|NIVEL)"), "1"), (re.compile(r"SEGUNDO|2DO|\b2 ?(?:PISO|NIVEL)"), "2"),
          (re.compile(r"TERCER|3ER|\b3 ?(?:PISO|NIVEL)"), "3"), (re.compile(r"CUARTO|4TO|\b4 ?(?:PISO|NIVEL)"), "4"),
          (re.compile(r"QUINTO|5TO|\b5 ?(?:PISO|NIVEL)"), "5"), (re.compile(r"SEXTO|6TO|\b6 ?(?:PISO|NIVEL)"), "6"),
          (re.compile(r"S[EÉ]P?TIMO|7MO|\b7 ?(?:PISO|NIVEL)"), "7"), (re.compile(r"OCTAVO|8VO|\b8 ?(?:PISO|NIVEL)"), "8"),
          (re.compile(r"NOVENO|9NO|\b9 ?(?:PISO|NIVEL)"), "9"), (re.compile(r"D[EÉ]CIMO|10MO|\b10 ?(?:PISO|NIVEL)"), "10"),
          (re.compile(r"AZOTEA"), "AZ")]
CODE_DISCIPLINE = [("IE", "ELECTRICAL"), ("IS", "PLUMBING"), ("IIEE", "ELECTRICAL"), ("IISS", "PLUMBING"),
                   ("IG", "ELECTRICAL"), ("IIGG", "ELECTRICAL"), ("GAS", "ELECTRICAL"),
                   ("EL", "ELECTRICAL"), ("SA", "PLUMBING"), ("ES", "STRUCTURES"), ("E", "STRUCTURES"),
                   ("AR", "ARCHITECTURE"), ("A", "ARCHITECTURE")]
VIEW_DISCIPLINE = {"ARCHITECTURE_PLAN": "ARCHITECTURE", "STRUCTURAL_PLAN": "STRUCTURES",
                   "FOUNDATION_PLAN": "STRUCTURES", "ELECTRICAL_PLAN": "ELECTRICAL", "PLUMBING_PLAN": "PLUMBING"}
PLAN_TYPES = set(VIEW_DISCIPLINE)
ROLES = ("PLAN", "SECTION", "ELEVATION", "DETAIL", "SCHEDULE_LEGEND", "OTHER")


def role_of(view_type):
    return "PLAN" if view_type in PLAN_TYPES else view_type if view_type in ROLES else "OTHER"


def drawing_rotation(df):
    linear = df["candidate_type"].isin(["LINE", "LINE_PAIR", "OPEN_POLYLINE", "CLOSED_POLYLINE"]).to_numpy()
    if not linear.any():
        return 0.0
    angles = df["angle"].to_numpy()[linear] % 90
    weights = df["length"].to_numpy()[linear]
    histogram, edges = np.histogram(angles, bins=180, range=(0, 90), weights=weights)
    histogram[0] += histogram[-1]
    histogram[-1] = 0
    peak = int(np.argmax(histogram))
    if peak == 0:
        return 0.0
    near = (angles >= edges[peak]) & (angles < edges[peak + 1])
    return float(np.average(angles[near], weights=np.maximum(weights[near], 1e-9)))


def rotate(points, degrees):
    a = math.radians(degrees)
    c, s = math.cos(a), math.sin(a)
    P = np.asarray(points, dtype=float).reshape(-1, 2)
    return np.column_stack([P[:, 0] * c - P[:, 1] * s, P[:, 0] * s + P[:, 1] * c])


def boxes_of(df, rotation=0.0):
    out = np.zeros((len(df), 4))
    for i, outline in enumerate(df["outline"]):
        P = rotate(outline, -rotation) if rotation else np.asarray(outline, dtype=float).reshape(-1, 2)
        out[i] = (P[:, 0].min(), P[:, 1].min(), P[:, 0].max(), P[:, 1].max())
    return out


def rectangles(df, rotation=0.0):
    angle = (df["angle"].to_numpy() - rotation) % 90
    straight = (angle < 0.5) | (angle > 89.5)
    box_area = df["length"].to_numpy() * df["width"].to_numpy()
    filled = df["area"].to_numpy() >= 0.98 * np.maximum(box_area, 1e-12)
    closed = df["candidate_type"].isin(["CLOSED_POLYLINE"]).to_numpy() & df["vertex_count"].isin([4, 5]).to_numpy()
    return np.flatnonzero(closed & straight & filled & (box_area > 0))


def inside(boxes_or_points, box, margin=0.0):
    P = boxes_or_points
    if P.shape[1] == 4:
        P = np.column_stack([(P[:, 0] + P[:, 2]) / 2, (P[:, 1] + P[:, 3]) / 2])
    return ((P[:, 0] >= box[0] - margin) & (P[:, 0] <= box[2] + margin) & (P[:, 1] >= box[1] - margin)
            & (P[:, 1] <= box[3] + margin))


def contains(outer, inner, margin=0.0):
    return (inner[0] >= outer[0] - margin and inner[1] >= outer[1] - margin and inner[2] <= outer[2] + margin
            and inner[3] <= outer[3] + margin)


def union_find_groups(boxes, gap):
    n = len(boxes)
    parent = list(range(n))

    def find(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    cell = max(gap, 1e-9)
    grid = {}
    grown = boxes + np.array([-gap / 2, -gap / 2, gap / 2, gap / 2])
    for i, (x0, y0, x1, y1) in enumerate(grown):
        cx0, cy0, cx1, cy1 = (int(math.floor(v / cell)) for v in (x0, y0, x1, y1))
        if (cx1 - cx0 + 1) * (cy1 - cy0 + 1) > 4000:
            cells = [(cx0, cy0), (cx1, cy1), (cx0, cy1), (cx1, cy0)]
        else:
            cells = [(a, b) for a in range(cx0, cx1 + 1) for b in range(cy0, cy1 + 1)]
        for key in cells:
            grid.setdefault(key, []).append(i)
    for members in grid.values():
        if len(members) > CROWDED_CELL:
            root = find(members[0])
            for i in members[1:]:
                r = find(i)
                if r != root:
                    parent[r] = root
            continue
        for k in range(1, len(members)):
            i = members[k]
            for j in members[:k]:
                if find(i) == find(j):
                    continue
                a, b = grown[i], grown[j]
                if a[0] <= b[2] and b[0] <= a[2] and a[1] <= b[3] and b[1] <= a[3]:
                    parent[find(i)] = find(j)
    groups = {}
    for i in range(n):
        groups.setdefault(find(i), []).append(i)
    return list(groups.values())


def detect(df, texts, view_model=None, extra_texts=(), return_texts=False, insert_texts=None):
    n = len(df)
    view_of = np.full(n, -1)
    texts_per_view = []
    if n == 0:
        return ([], view_of, []) if return_texts else ([], view_of)
    rotation = drawing_rotation(df)
    boxes = boxes_of(df, rotation)
    centres = np.column_stack([(boxes[:, 0] + boxes[:, 2]) / 2, (boxes[:, 1] + boxes[:, 3]) / 2])
    texts = [dict(t, x=float(p[0]), y=float(p[1]), ox=t["x"], oy=t["y"])
             for t, p in zip(texts, rotate([(t["x"], t["y"]) for t in texts], -rotation))] if texts else []
    extra_texts = [dict(t, x=float(p[0]), y=float(p[1])) for t, p in
                   zip(extra_texts, rotate([(t["x"], t["y"]) for t in extra_texts], -rotation))] if extra_texts else []
    text_xy = np.array([(t["x"], t["y"]) for t in texts]).reshape(-1, 2)
    rects = rectangles(df, rotation)
    frames = find_frames(boxes, centres, rects, text_xy, texts)
    for k in template_texts(texts, frames):
        texts[k]["template"] = True
    in_frames = np.zeros(n, bool)
    for frame in frames:
        in_frames |= inside(centres, frame, 1e-6)
    sheet_parts = [(f, True, np.flatnonzero(inside(centres, f, 1e-6))) for f in frames]
    loose = np.flatnonzero(~in_frames)
    if len(loose):
        extent = group_box(boxes, loose)
        reference = max(frames, key=lambda f: (f[2] - f[0]) * (f[3] - f[1])) if frames else extent
        gap = LOOSE_SHEET_GAP_SHARE * max(reference[2] - reference[0], reference[3] - reference[1], 1e-9)
        parts = [loose[part] for part in union_find_groups(boxes[loose], gap)]
        if frames:
            big = [list(p) for p in parts if loose_sheet(group_box(boxes, p), len(p), frames)]
        else:
            big = [list(p) for p in parts if len(p) >= MIN_FRAME_CANDIDATES] or [list(max(parts, key=len))]
            for p in parts:
                if len(p) < MIN_FRAME_CANDIDATES and not any(p[0] in b for b in big):
                    b = group_box(boxes, p)
                    nearest = min(big, key=lambda q: box_distance(b, group_box(boxes, q)))
                    nearest += list(p)
        for members in big:
            members = np.array(members, int)
            sheet_parts.append((group_box(boxes, members), False, members))
    all_texts = list(texts) + list(extra_texts)
    all_xy = np.array([(t["x"], t["y"]) for t in all_texts]).reshape(-1, 2)
    sheets, flat = [], 0
    taken = np.zeros(n, bool)
    taken_text = np.zeros(len(texts), bool)
    for frame, framed, candidates in sorted(sheet_parts, key=lambda s: (round(-s[0][3], 3), s[0][0])):
        size = max(frame[2] - frame[0], frame[3] - frame[1])
        gap = GAP_SHARE * size
        members = np.array([i for i in candidates if not taken[i]], int)
        member_texts = np.flatnonzero(inside(text_xy, frame, 1e-6) & ~taken_text) if len(texts) else np.array([], int)
        taken[members] = True
        taken_text[member_texts] = True
        member_set = set(members.tolist())
        borders = {int(i) for i in rects if int(i) in member_set and near_frame(boxes[i], frame)}
        block_box = title_zone(df, boxes, rects, members, frame) if framed else None
        in_block = set()
        if block_box is not None:
            in_block = set(members[inside(centres[members], block_box, 1e-6)].tolist()) if len(members) else set()
        block_texts = ([all_texts[k] for k in np.flatnonzero(inside(all_xy, block_box, 1e-6))]
                       if block_box is not None and len(all_texts) else [])
        if block_box is not None and insert_texts is not None:
            for i in sorted(in_block):
                if df.iloc[i]["candidate_type"] == "BLOCK":
                    inner = insert_texts(df.iloc[i]["handles"].split(";")[0])
                    if inner:
                        block_texts += [dict(t, x=float(q[0]), y=float(q[1])) for t, q in
                                        zip(inner, rotate([(t["x"], t["y"]) for t in inner], -rotation))]
        if block_box is None:
            in_frame = np.flatnonzero(inside(all_xy, frame)) if len(all_texts) else []
            block_texts = [all_texts[k] for k in in_frame
                           if SHEET_CODE.search(all_texts[k]["text"]) or SCALE.search(all_texts[k]["text"])]
        code, name, sheet_scale = read_title_block(block_texts)
        rest = [int(i) for i in members if int(i) not in borders and int(i) not in in_block]
        in_zone = inside(text_xy, block_box, 1e-6) if block_box is not None and len(texts) else None
        view_texts = [int(k) for k in member_texts if not texts[k].get("template")
                      and (in_zone is None or not in_zone[k])]
        groups, titles = group_views(df, boxes, rects, rest, texts, view_texts, gap, view_model)
        views = []
        for group, title_texts, own_texts in zip(groups, titles, view_texts_of(groups, titles, boxes, texts,
                                                                             view_texts, gap)):
            views.append(describe_view(df, boxes, group, [texts[k] for k in title_texts],
                                       [texts[k] for k in own_texts], sheet_scale, view_model))
            texts_per_view.append([texts[k] for k in own_texts])
            view_of[group] = flat + len(views) - 1
        typed_by_titles(views, code_discipline(code), name)
        for view, own in zip(views, texts_per_view[len(texts_per_view) - len(views):]):
            title = view["title"] or ""
            if view["viewType"] in PLAN_TYPES and not title.upper().startswith("PLANTA") and looks_like_section(own):
                view["viewType"], view["floorLevel"] = "SECTION", None
        discipline = sheet_discipline(code, views)
        plans = [v for v in views if v["viewType"] in PLAN_TYPES]
        if len(plans) == 1 and plans[0]["title"] is None and name:
            plans[0]["title"] = name
        for view in views:
            if view["floorLevel"] is None:
                view["floorLevel"] = floor_level(name or "") if view["viewType"] in PLAN_TYPES else None
        assign_roles(views, discipline)
        if rotation:
            for view in views:
                view["outline"] = unrotated(view["outline"], rotation)
        sheets.append({"code": code, "name": name, "discipline": discipline, "framed": framed,
                       "outline": unrotated(rectangle(frame), rotation) if rotation else rectangle(frame),
                       "views": views})
        flat += len(views)
    return (sheets, view_of, texts_per_view) if return_texts else (sheets, view_of)


def loose_sheet(box, count, frames):
    reference = max(frames, key=lambda f: (f[2] - f[0]) * (f[3] - f[1]))
    long_frame = max(reference[2] - reference[0], reference[3] - reference[1])
    short_frame = min(reference[2] - reference[0], reference[3] - reference[1])
    w, h = box[2] - box[0], box[3] - box[1]
    return (count >= MIN_LOOSE_SHEET_CANDIDATES and max(w, h) <= 1.2 * long_frame
            and min(w, h) <= 1.2 * short_frame and min(box_distance(box, f) for f in frames) <= long_frame)


def template_texts(texts, frames):
    if len(frames) < 2:
        return []
    keys = {}
    for k, t in enumerate(texts):
        for f in frames:
            if f[0] <= t["x"] <= f[2] and f[1] <= t["y"] <= f[3]:
                w, h = f[2] - f[0], f[3] - f[1]
                key = (t["text"].strip(), round((t["x"] - f[0]) / w / 0.02), round((t["y"] - f[1]) / h / 0.02))
                keys.setdefault(key, []).append(k)
                break
    least = max(2, math.ceil(0.5 * len(frames)))
    return [k for members in keys.values() if len(members) >= least for k in members]


def find_frames(boxes, centres, rects, text_xy=None, texts=()):
    candidates = []
    for i in rects:
        b = boxes[i]
        if inside(centres, b).sum() >= MIN_FRAME_CANDIDATES:
            candidates.append(tuple(float(v) for v in b))
    long_side = lambda b: max(b[2] - b[0], b[3] - b[1])
    is_paper = lambda b: FRAME_PROPORTION[0] <= long_side(b) / max(min(b[2] - b[0], b[3] - b[1]), 1e-12)         <= FRAME_PROPORTION[1]
    labelled = [k for k, t in enumerate(texts) if SHEET_CODE.search(t["text"]) or SHEET_LABEL.match(t["text"])]

    def has_label(b):
        return bool(labelled) and bool(inside(text_xy[labelled], b).any())
    paper = [b for b in candidates if is_paper(b)]
    if paper:
        sides = sorted((long_side(b) for b in paper), reverse=True)
        repeated = [s for s in sides if sum(abs(t - s) <= 0.02 * s for t in sides) >= 2]
        largest = repeated[0] if repeated else sides[0]
        candidates = [b for b in candidates if FRAME_MIN_SHARE * largest <= long_side(b) <= 3 * largest
                      and (is_paper(b) or has_label(b))]
    candidates.sort(key=lambda b: -(b[2] - b[0]) * (b[3] - b[1]))
    area = lambda b: (b[2] - b[0]) * (b[3] - b[1])
    frames = []
    for b in candidates:
        if any(contains(f, b, 1e-6) for f in frames):
            continue
        inner = [c for c in candidates if c is not b and contains(b, c, 1e-6) and area(c) >= 0.2 * area(b)
                 and not near_frame(c, b)]
        if any(not overlap(c, d) for k, c in enumerate(inner) for d in inner[k + 1:]):
            continue
        frames.append(b)
    return frames


def overlap(a, b):
    return a[0] < b[2] and b[0] < a[2] and a[1] < b[3] and b[1] < a[3]


def near_frame(box, frame):
    return ((box[2] - box[0]) >= 0.9 * (frame[2] - frame[0]) and (box[3] - box[1]) >= 0.9 * (frame[3] - frame[1]))


def title_zone(df, boxes, rects, members, frame):
    member_set = set(int(i) for i in members)
    borders = [boxes[int(i)] for i in rects if int(i) in member_set and near_frame(boxes[int(i)], frame)
               and contains(frame, boxes[int(i)], 1e-6)]
    outer = frame
    if borders:
        frame = tuple(min(borders, key=lambda b: (b[2] - b[0]) * (b[3] - b[1])))
    width, height = frame[2] - frame[0], frame[3] - frame[1]
    blocks = set(int(i) for i in np.flatnonzero((df["candidate_type"] == "BLOCK").to_numpy()))
    boxy = np.flatnonzero(((df["candidate_type"] == "CLOSED_POLYLINE")
                           & (df["area"] >= 0.9 * df["length"] * df["width"])).to_numpy())
    panels = (set(int(i) for i in rects) | blocks | set(int(i) for i in boxy)) & member_set
    best, best_key = None, None
    for side in ("right", "bottom"):
        if side == "right":
            stack = [boxes[i] for i in panels if frame[2] - boxes[i][2] <= 0.04 * width
                     and 0 < boxes[i][2] - boxes[i][0] <= 0.3 * width and boxes[i][3] - boxes[i][1] < 0.95 * height]
            covered = covered_length([(b[1], b[3]) for b in stack])
            if stack and covered >= 0.5 * height:
                zone = (min(b[0] for b in stack), outer[1], outer[2], outer[3])
                best, best_key = zone, (4, -covered)
                break
        else:
            stack = [boxes[i] for i in panels if boxes[i][1] - frame[1] <= 0.04 * height
                     and 0 < boxes[i][3] - boxes[i][1] <= 0.3 * height and boxes[i][2] - boxes[i][0] < 0.95 * width]
            covered = covered_length([(b[0], b[2]) for b in stack])
            if stack and covered >= 0.5 * width:
                best, best_key = (outer[0], outer[1], outer[2], max(b[3] for b in stack)), (5, -covered)
    if best is not None:
        return best
    for i in panels:
        b = boxes[i]
        w, h = b[2] - b[0], b[3] - b[1]
        if w <= 0 or h <= 0:
            continue
        right, left = frame[2] - b[2] <= 0.04 * width, b[0] - frame[0] <= 0.04 * width
        bottom, top = b[1] - frame[1] <= 0.04 * height, frame[3] - b[3] <= 0.04 * height
        small = w < 0.5 * width and h < 0.5 * height
        corner = next((k for k, ok in enumerate((right and bottom, left and bottom, right and top, left and top))
                       if ok), None) if small else None
        if corner is not None:
            kind, zone = corner, (b[0], b[1], b[2], b[3])
        elif right and w <= 0.3 * width and 0.25 * height <= h < 0.95 * height:
            kind, zone = 4, (b[0], outer[1], outer[2], outer[3])
        elif bottom and h <= 0.3 * height and 0.25 * width <= w < 0.95 * width:
            kind, zone = 5, (outer[0], outer[1], outer[2], b[3])
        else:
            continue
        key = (kind, -w * h)
        if best_key is None or key < best_key:
            best, best_key = zone, key
    return best


def covered_length(intervals):
    total, end = 0.0, None
    for a, b in sorted(intervals):
        if end is None or a > end:
            total += b - a
            end = b
        elif b > end:
            total += b - end
            end = b
    return total


def read_title_block(texts):
    code = name = scale = None
    lines = [t["text"] for t in texts]
    for text in lines:
        m = SHEET_CODE.search(text)
        if m and code is None and re.search(r"\d", m.group(1)):
            code = re.sub(r"\s+", "", m.group(1))
            if re.fullmatch(r"\d+", code):
                code = code.zfill(2)
        m = SCALE.search(text) or BARE_SCALE.match(text)
        if m and scale is None:
            scale = f"1:{int(m.group(1))}"
    if code is None:
        bare = [t for t in texts if BARE_CODE.match(t["text"].strip())]
        labels = [t for t in texts if SHEET_LABEL.match(t["text"])]
        if bare:
            near = min(bare, key=lambda t: min((math.hypot(t["x"] - lb["x"], t["y"] - lb["y"]) for lb in labels),
                                               default=0.0))
            code = BARE_CODE.match(near["text"].strip()).group(1)
    for label in (t for t in texts if NAME_LABEL.match(t["text"])):
        values = [t for t in texts if t is not label and not NAME_LABEL.match(t["text"])
                  and len(t["text"].strip()) >= 4 and not NOT_A_NAME.search(t["text"])
                  and -1.5 <= t["y"] - label["y"] <= 0.5 and t["x"] >= label["x"] - 0.5]
        if values:
            name = min(values, key=lambda t: math.hypot(t["x"] - label["x"], t["y"] - label["y"]))["text"].strip()
            return code, name, scale

    def candidates(only_own):
        return [t["text"].strip() for t in texts if (t.get("handle") is not None or not only_own)
                and not t.get("template")
                and not NOT_A_NAME.search(t["text"]) and not SHEET_LABEL.match(t["text"])
                and not BARE_CODE.match(t["text"].strip()) and 4 <= len(t["text"].strip()) <= MAX_TITLE_LENGTH]
    names = candidates(True) or candidates(False)
    if names:
        name = max(names, key=len)
    return code, name, scale


def group_views(df, boxes, rects, rest, texts, view_texts, gap, view_model=None):
    rest_set = set(rest)
    groups, titles = [], []
    used = set()
    title_idx = [k for k in view_texts if TITLE.search(texts[k]["text"]) and len(texts[k]["text"]) <= MAX_TITLE_LENGTH]
    for i in sorted((int(i) for i in rects if int(i) in rest_set), key=lambda i: -(boxes[i][2] - boxes[i][0])):
        if i in used:
            continue
        b = boxes[i]
        h = b[3] - b[1]
        named = [k for k in title_idx if BOXED_TITLE.search(texts[k]["text"])
                 and b[0] <= texts[k]["x"] <= b[2] and b[1] <= texts[k]["y"] <= b[3] + max(0.25 * h, gap)]
        if not named:
            continue
        group = [j for j in rest if j not in used and contains(b, boxes[j], 1e-6)]
        if len(group) < 2:
            continue
        used.update(group)
        groups.append(group)
        titles.append(named[:1])
    boxed = [group_box(boxes, g) for g in groups]
    title_idx = [k for k in title_idx if not any(b[0] <= texts[k]["x"] <= b[2] and b[1] <= texts[k]["y"] <= b[3]
                                                 for b in boxed)]
    others = [j for j in rest if j not in used]
    annotation = df["annotation"].to_numpy() if "annotation" in df else np.zeros(len(df), int)
    notes = [j for j in others if annotation[j]]
    others = [j for j in others if not annotation[j]]
    if others:
        parts = union_find_groups(boxes[others], gap)
        parts = [[others[k] for k in part] for part in parts]
    else:
        parts = []
    protected = []
    for p in parts:
        b = group_box(boxes, p)
        protected.append(len(p) >= MIN_VIEW_CANDIDATES and any(
            OWN_VIEW_TITLE.search(texts[k]["text"]) and b[0] - 2 * gap <= texts[k]["x"] <= b[2] + 2 * gap
            and b[1] - 2 * gap <= texts[k]["y"] <= b[3] + 2 * gap for k in title_idx))
    parts = absorb_attachments(parts, boxes, gap, protected)
    part_boxes = [group_box(boxes, p) for p in parts]
    part_titles = [[] for _ in parts]
    for k in title_idx:
        if any(k in t for t in titles):
            continue
        x, y = texts[k]["x"], texts[k]["y"]
        target, best = None, None
        for p, b in enumerate(part_boxes):
            if b[0] - gap <= x <= b[2] + gap and b[1] - gap <= y <= b[3] + gap:
                d = 0.0
            elif b[0] - gap <= x <= b[2] + gap and y < b[1]:
                d = b[1] - y
            else:
                continue
            if best is None or d < best or (d == best and len(parts[p]) > len(parts[target])):
                target, best = p, d
        if target is not None and best <= 8 * gap:
            part_titles[target].append(k)
    title_bars(parts, part_boxes, part_titles, gap)
    big = [p for p in range(len(parts)) if len(parts[p]) >= MIN_VIEW_CANDIDATES or part_titles[p]]
    if not big and parts:
        big = [max(range(len(parts)), key=lambda p: len(parts[p]))]
    merged = {p: list(parts[p]) for p in big}
    merged_titles = {p: list(part_titles[p]) for p in big}
    for p in range(len(parts)):
        if p in merged:
            continue
        nearest = min(big, key=lambda q: box_distance(part_boxes[p], part_boxes[q]))
        merged[nearest] += parts[p]
    keys = list(big)
    changed = True
    while changed and len(keys) > 1:
        changed = False
        kboxes = {k: group_box(boxes, merged[k]) for k in keys}
        for k in sorted(keys, key=lambda k: len(merged[k])):
            if merged_titles[k]:
                continue
            q = min((j for j in keys if j != k), key=lambda j: box_distance(kboxes[k], kboxes[j]))
            larger = max(kboxes[k], kboxes[q], key=lambda b: max(b[2] - b[0], b[3] - b[1]))
            near = box_distance(kboxes[k], kboxes[q]) <= UNTITLED_MERGE_SHARE * max(larger[2] - larger[0],
                                                                                     larger[3] - larger[1])
            if near and same_span(kboxes[k], kboxes[q]) and strip_apart(kboxes[k], kboxes[q]) and not surely_different(
                    df, merged[k], merged[q], kboxes[k], kboxes[q], texts, view_texts, view_model):
                merged[q] += merged.pop(k)
                merged_titles[q] += merged_titles.pop(k)
                keys.remove(k)
                changed = True
                break
    for p in keys:
        groups.append(merged[p])
        titles.append(merged_titles[p])
    attach_annotations(df, boxes, groups, titles, notes)
    order = sorted(range(len(groups)), key=lambda g: (-round(group_box(boxes, groups[g])[3], 6),
                                                       round(group_box(boxes, groups[g])[0], 6)))
    return [groups[g] for g in order], [titles[g] for g in order]


def title_bars(parts, part_boxes, part_titles, gap):
    for p in sorted(range(len(parts)), key=lambda k: len(parts[k])):
        b = part_boxes[p]
        if not part_titles[p] or not parts[p] or len(parts[p]) > ATTACHMENT_SIZE or b[3] - b[1] > 4 * gap:
            continue
        above = [q for q in range(len(parts)) if q != p and parts[q] and part_boxes[q][1] >= b[1]
                 and min(b[2], part_boxes[q][2]) - max(b[0], part_boxes[q][0]) > 0.5 * (b[2] - b[0])
                 and part_boxes[q][1] - b[3] <= 12 * gap and len(parts[q]) > len(parts[p])]
        if not above:
            continue
        q = min(above, key=lambda q: part_boxes[q][1] - b[3])
        parts[q] += parts[p]
        part_titles[q] += part_titles[p]
        parts[p], part_titles[p] = [], []
        part_boxes[q] = (min(b[0], part_boxes[q][0]), min(b[1], part_boxes[q][1]), max(b[2], part_boxes[q][2]),
                         max(b[3], part_boxes[q][3]))
    for p in range(len(parts) - 1, -1, -1):
        if not parts[p]:
            del parts[p], part_boxes[p], part_titles[p]


def attach_annotations(df, boxes, groups, titles, notes):
    if not notes:
        return
    if not groups:
        groups.append(list(notes))
        titles.append([])
        return
    pieces = {}
    for j in notes:
        pieces.setdefault(df.iloc[j]["handles"].split("~")[0], []).append(j)
    view_boxes = [group_box(boxes, g) for g in groups]
    for members in pieces.values():
        b = group_box(boxes, members)
        nearest = min(range(len(groups)), key=lambda g: box_distance(b, view_boxes[g]))
        groups[nearest] += members


def view_type_of(df, group, box, texts, view_texts, view_model):
    own = [dict(texts[k], x=texts[k].get("ox", texts[k]["x"]), y=texts[k].get("oy", texts[k]["y"]))
           for k in view_texts if box[0] <= texts[k]["x"] <= box[2] and box[1] <= texts[k]["y"] <= box[3]]
    if getattr(view_model["model"], "n_jobs", None) not in (None, 1):
        view_model["model"].n_jobs = 1
    P = view_model["model"].predict_proba(to_view_matrix([view_features(df.iloc[group], own)],
                                                         view_model["columns"]))[0]
    best = int(np.argmax(P))
    return str(view_model["classes"][best]), float(P[best])


def surely_different(df, a, b, box_a, box_b, texts, view_texts, view_model):
    if view_model is None:
        return False
    type_a, sure_a = view_type_of(df, a, box_a, texts, view_texts, view_model)
    type_b, sure_b = view_type_of(df, b, box_b, texts, view_texts, view_model)
    return type_a != type_b and min(sure_a, sure_b) >= SURE_VIEW_TYPE


def strip_apart(a, b):
    shared_width = min(a[2], b[2]) - max(a[0], b[0]) >= 0.8 * max(a[2] - a[0], b[2] - b[0], 1e-12)
    for c in (a, b):
        w, h = c[2] - c[0], c[3] - c[1]
        if (h < 0.5 * w) if shared_width else (w < 0.5 * h):
            return True
    return False


def same_span(a, b, share=0.8):
    for lo, hi in ((0, 2), (1, 3)):
        overlap = min(a[hi], b[hi]) - max(a[lo], b[lo])
        if overlap >= share * max(a[hi] - a[lo], b[hi] - b[lo], 1e-12):
            return True
    return False


def absorb_attachments(parts, boxes, gap, protected=None):
    parts = [list(p) for p in parts]
    protected = list(protected) if protected is not None else [False] * len(parts)
    changed = True
    while changed and len(parts) > 1:
        changed = False
        part_boxes = [group_box(boxes, p) for p in parts]
        for p in sorted(range(len(parts)), key=lambda k: len(parts[k])):
            if len(parts[p]) >= ATTACHMENT_SIZE:
                break
            if protected[p]:
                continue
            q = min((k for k in range(len(parts)) if k != p),
                    key=lambda k: box_distance(part_boxes[p], part_boxes[k]))
            if (box_distance(part_boxes[p], part_boxes[q]) <= ATTACHMENT_GAPS * gap
                    and len(parts[q]) >= ATTACHMENT_RATIO * len(parts[p])):
                parts[q] += parts[p]
                protected[q] = protected[q] or protected[p]
                del parts[p]
                del protected[p]
                changed = True
                break
    return parts


def view_texts_of(groups, titles, boxes, texts, view_texts, gap):
    out = [list(t) for t in titles]
    assigned = {k for t in titles for k in t}
    gboxes = [group_box(boxes, g) for g in groups]
    for k in view_texts:
        if k in assigned:
            continue
        x, y = texts[k]["x"], texts[k]["y"]
        for v, b in enumerate(gboxes):
            if b[0] - gap <= x <= b[2] + gap and b[1] - gap <= y <= b[3] + gap:
                out[v].append(k)
                break
    return out


def describe_view(df, boxes, group, title_texts, own_texts, sheet_scale, view_model):
    members = df.iloc[group]
    title = None
    if title_texts:
        main = max(title_texts, key=lambda t: (bool(KIND_TITLE.match(t["text"])),
                                               len(SCALE.sub("", t["text"]).strip())))
        title = re.sub(r"\s{2,}", " ", SCALE.sub("", main["text"])).strip() or None
    scale = None
    for t in title_texts + own_texts:
        m = SCALE.search(t["text"])
        if m and (t in title_texts or near_any(t, title_texts)):
            scale = f"1:{int(m.group(1))}"
            break
    view_type, confidence = "OTHER", None
    if view_model is not None:
        if getattr(view_model["model"], "n_jobs", None) not in (None, 1):
            view_model["model"].n_jobs = 1
        row = view_features(members, [dict(t, x=t["ox"], y=t["oy"]) for t in own_texts])
        P = view_model["model"].predict_proba(to_view_matrix([row], view_model["columns"]))[0]
        best = int(np.argmax(P))
        view_type, confidence = str(view_model["classes"][best]), round(float(P[best]), 3)
    b = group_box(boxes, group)
    xs = [b[0], b[2]] + [t["x"] for t in own_texts]
    ys = [b[1], b[3]] + [t["y"] for t in own_texts]
    return {"title": title, "viewType": view_type, "floorLevel": floor_level(title or "") if title else None,
            "scale": scale or sheet_scale, "outline": rectangle((min(xs), min(ys), max(xs), max(ys))),
            "confidence": confidence}


KIND_TITLE = re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?(?:CORTE|SECCION|ELEVACION|FACHADA|DETALLE|CUADRO|LEYENDA)\b",
                        re.IGNORECASE)
LEVEL_MARK = re.compile(r"\b(?:N\W?P\W?T|N\W?F\W?P|N\W?T\W?T)[^\w+-]*([+-]?)\s*(\d{3,4})\b", re.IGNORECASE)
SECTION_LEVELS, SECTION_SPAN = 3, 2.2


def looks_like_section(own_texts):
    levels = set()
    for t in own_texts:
        for sign, digits in LEVEL_MARK.findall(t["text"]):
            levels.add((-1 if sign == "-" else 1) * int(digits) / 100)
    return len(levels) >= SECTION_LEVELS and max(levels) - min(levels) >= SECTION_SPAN


def near_any(t, others, distance=None):
    return any(abs(t["y"] - o["y"]) < 1.0 and abs(t["x"] - o["x"]) < 15 for o in others)


def floor_level(text):
    for rx, level in FLOORS:
        if rx.search(text):
            return level
    return None


TITLE_TYPES = [
    (re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?(?:CUADRO|LEYENDA|SIMBOLOGIA|ESPECIFICACIONES|NOTAS)"), "SCHEDULE_LEGEND"),
    (re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?(?:DETALLE|DIAGRAMA|ESQUEMA|ISOMETRI)"), "DETAIL"),
    (re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?SECCION\s+(?:DE\s+(?:LA\s+)?)?(?:V|VS|VCH|VB|VIGA|C|COL|COLUMNA|Z|ZAPATA|P|PL|"
                r"PLACA|L|LOSA|CC|CIMIENTO|T|TIRANTE)\b"), "DETAIL"),
    (re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?(?:CORTE|SECCION)"), "SECTION"),
    (re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?(?:ELEVACION|FACHADA)"), "ELEVATION"),
    (re.compile(r"CIMENTACION|CIMIENTOS"), "FOUNDATION_PLAN"),
    (re.compile(r"ENCOFRADO|ALIGERADO|LOSA"), "STRUCTURAL_PLAN"),
    (re.compile(r"^\W*(?:\d+\s*[.)-]\s*)?(?:PLANTA|DISTRIBUCION|AZOTEA|TECHO|" + FLOOR_NAME + r")"), "PLAN"),
]
PLAN_OF = {"ARCHITECTURE": "ARCHITECTURE_PLAN", "STRUCTURES": "STRUCTURAL_PLAN", "ELECTRICAL": "ELECTRICAL_PLAN",
           "PLUMBING": "PLUMBING_PLAN"}
TITLE_TYPE_CONFIDENCE = 0.95
PLAN_MIN_AREA_SHARE = 0.15


def typed_by_titles(views, discipline, sheet_name=None):
    def area(v):
        xs = [p[0] for p in v["outline"]]
        ys = [p[1] for p in v["outline"]]
        return (max(xs) - min(xs)) * (max(ys) - min(ys))
    largest = max((area(v) for v in views), default=0.0)
    for v in views:
        title = v["title"]
        if not title:
            continue
        for rx, view_type in TITLE_TYPES:
            if not rx.search(title):
                continue
            if view_type == "PLAN":
                view_type = PLAN_OF.get(discipline)
            if view_type in PLAN_TYPES and area(v) < PLAN_MIN_AREA_SHARE * largest:
                break
            if view_type:
                v["viewType"], v["confidence"], v["byTitle"] = view_type, TITLE_TYPE_CONFIDENCE, True
            break


def assign_roles(views, discipline):
    for v in views:
        by_title = v.pop("byTitle", False)
        v["role"] = role_of(v["viewType"]) if v["title"] or len(views) == 1 else "OTHER"
        own = VIEW_DISCIPLINE.get(v["viewType"]) if by_title else None
        v["discipline"] = own if own and own != discipline else None


def code_discipline(code):
    if code:
        prefix = re.match(r"[A-Z]*", code).group(0)
        for p, discipline in CODE_DISCIPLINE:
            if prefix == p:
                return discipline
    return None


def sheet_discipline(code, views):
    if code_discipline(code):
        return code_discipline(code)
    plans = [VIEW_DISCIPLINE[v["viewType"]] for v in views if v.get("viewType") in VIEW_DISCIPLINE]
    return max(set(plans), key=plans.count) if plans else None


def group_box(boxes, group):
    b = boxes[group]
    return (float(b[:, 0].min()), float(b[:, 1].min()), float(b[:, 2].max()), float(b[:, 3].max()))


def box_distance(a, b):
    dx = max(0.0, max(a[0], b[0]) - min(a[2], b[2]))
    dy = max(0.0, max(a[1], b[1]) - min(a[3], b[3]))
    return math.hypot(dx, dy)


def unrotated(points, rotation):
    return [[round(float(x), 4), round(float(y), 4)] for x, y in rotate(points, rotation)]


def rectangle(box):
    x0, y0, x1, y1 = box
    return [[round(x0, 4), round(y0, 4)], [round(x1, 4), round(y0, 4)], [round(x1, 4), round(y1, 4)],
            [round(x0, 4), round(y1, 4)]]


def block_attribute_texts(doc, factor):
    out = []
    for e in doc.modelspace().query("INSERT"):
        for a in getattr(e, "attribs", ()):
            try:
                p = a.dxf.insert
                out.append({"x": p.x * factor, "y": p.y * factor, "text": normalize(a.dxf.text),
                            "handle": a.dxf.handle})
            except Exception:
                continue
    return out


def insert_text_reader(doc, factor):
    def read(handle):
        e = doc.entitydb.get(handle)
        if e is None or e.dxftype() != "INSERT":
            return []
        out = []
        try:
            for v in e.virtual_entities():
                if v.dxftype() in ("TEXT", "MTEXT"):
                    p = v.dxf.insert
                    text = v.plain_text() if v.dxftype() == "MTEXT" else v.dxf.text
                    out.append({"x": p.x * factor, "y": p.y * factor, "text": normalize(text), "handle": None})
        except Exception:
            return out
        return out
    return read


PAPER_LONG_SIDES = (1.189, 0.841, 0.594, 0.420, 0.297)


def unit_from_sheets(sheets, factor, unit_factors):
    votes = Counter()
    for sheet in sheets:
        if not sheet.get("framed"):
            continue
        scales = [v["scale"] for v in sheet["views"] if v["scale"]]
        if not scales:
            continue
        denominator = int(Counter(scales).most_common(1)[0][0].split(":")[1])
        xs = [p[0] for p in sheet["outline"]]
        ys = [p[1] for p in sheet["outline"]]
        long_units = max(max(xs) - min(xs), max(ys) - min(ys)) / factor
        best = None
        for unit, metres in unit_factors.items():
            paper = long_units * metres / denominator
            error = min(abs(paper / side - 1) for side in PAPER_LONG_SIDES)
            if error <= 0.12 and (best is None or error < best[0]):
                best = (error, unit)
        if best:
            votes[best[1]] += 1
    return votes.most_common(1)[0][0] if votes else None


def frames_unit(doc, unit_factors):
    sizes = Counter()
    for e in doc.modelspace().query("LWPOLYLINE"):
        try:
            if not e.closed or len(e) not in (4, 5):
                continue
            xs = [p[0] for p in e.get_points("xy")]
            ys = [p[1] for p in e.get_points("xy")]
        except Exception:
            continue
        long_side, short_side = max(max(xs) - min(xs), max(ys) - min(ys)), min(max(xs) - min(xs), max(ys) - min(ys))
        if short_side > 0 and abs(long_side / short_side - math.sqrt(2)) <= 0.06:
            sizes[round(long_side, 6)] += 1
    if not sizes:
        return None
    largest = max(sizes)
    repeated = [s for s, k in sizes.items() if k >= 2 and s >= 0.5 * largest]
    frame = max(repeated) if repeated else largest
    written = Counter()
    for e in doc.modelspace().query("TEXT MTEXT"):
        try:
            text = normalize(e.plain_text() if e.dxftype() == "MTEXT" else e.dxf.text)
        except Exception:
            continue
        m = SCALE.search(text)
        if m:
            written[int(m.group(1))] += 1
    denominators = [written.most_common(1)[0][0]] if written else [50, 75, 100, 125]
    best = None
    for unit, metres in unit_factors.items():
        for denominator in denominators:
            paper = frame * metres / denominator
            error = min(abs(paper / side - 1) for side in PAPER_LONG_SIDES)
            if error <= 0.12 and (best is None or error < best[0]):
                best = (error, unit)
    return best[1] if best else None


def place_in_layout(df, layout):
    sheets, outlines = [], []
    for sheet in layout:
        discipline = sheet.get("discipline") or code_discipline(sheet.get("code"))
        views = [{"title": v.get("title"), "role": v.get("role") if v.get("role") in ROLES else "OTHER",
                  "discipline": v.get("discipline") or discipline, "confidence": 1.0, "outline": v.get("outline") or []}
                 for v in sheet.get("views") or []]
        outlines += [np.asarray(v.get("outline") or [], dtype=float).reshape(-1, 2) for v in sheet.get("views") or []]
        sheets.append({"code": sheet.get("code"), "name": sheet.get("name"), "discipline": discipline,
                       "views": views})
    view_of = np.full(len(df), -1)
    if not len(df):
        return sheets, view_of
    boxes = boxes_of(df)
    centres = np.column_stack([(boxes[:, 0] + boxes[:, 2]) / 2, (boxes[:, 1] + boxes[:, 3]) / 2])
    sizes = np.column_stack([boxes[:, 2] - boxes[:, 0], boxes[:, 3] - boxes[:, 1]])
    best_area = np.full(len(df), np.inf)
    for k, polygon in enumerate(outlines):
        if len(polygon) < 3:
            continue
        x0, y0 = polygon.min(axis=0)
        x1, y1 = polygon.max(axis=0)
        area = polygon_area(polygon)
        tolerance = 0.02 * max(x1 - x0, y1 - y0)
        fits = (sizes[:, 0] <= x1 - x0 + tolerance) & (sizes[:, 1] <= y1 - y0 + tolerance)
        here = fits & (area < best_area) & points_in_polygon(centres, polygon)
        view_of[here] = k
        best_area[here] = area
    return sheets, view_of


def polygon_area(polygon):
    x, y = polygon[:, 0], polygon[:, 1]
    return abs(float(np.dot(x, np.roll(y, -1)) - np.dot(y, np.roll(x, -1)))) / 2


def points_in_polygon(points, polygon):
    x, y = points[:, 0], points[:, 1]
    result = np.zeros(len(points), bool)
    for (xa, ya), (xb, yb) in zip(polygon, np.roll(polygon, -1, axis=0)):
        crosses = (ya > y) != (yb > y)
        with np.errstate(divide="ignore", invalid="ignore"):
            at = xa + (y - ya) * (xb - xa) / (yb - ya)
        result ^= crosses & (x < at)
    return result
