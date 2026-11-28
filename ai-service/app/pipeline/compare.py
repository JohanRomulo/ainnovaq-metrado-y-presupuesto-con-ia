import math
from collections import Counter

HANDLE_OVERLAP = 0.5
HANDLES_RELIABLE = 0.5
HANDLE_DISTANCE = 1.5
MIN_IOU = 0.3
NEAR_DISTANCE = 1.5
SIZE_RATIO = 1.5
MIN_THICKNESS = 0.2
CENTIMETRE = 0.01


def compare(previous: list, current: list) -> dict:
    prev = [Shape(p) for p in previous]
    curr = [Shape(c) for c in current]
    offset = alignment(prev, curr)
    for p in prev:
        p.shift(offset)
    pairs, used_prev = [], set()
    pending = list(curr)

    def take(element, before, status, matched_by):
        pairs.append({"previousId": before.id, "currentId": element.id, "changeStatus": status,
                      "matchedBy": matched_by})
        used_prev.add(before.id)

    by_handles = {frozenset(p.handles): p for p in prev if p.handles}
    same_handles = [(e, by_handles[frozenset(e.handles)]) for e in pending
                    if e.handles and frozenset(e.handles) in by_handles]
    handles_reliable = not same_handles or sum(same_shape(p, e) for e, p in same_handles) >=         HANDLES_RELIABLE * len(same_handles)
    rest = []
    for e in pending:
        before = by_handles.get(frozenset(e.handles)) if e.handles else None
        if before and before.id not in used_prev and same_shape(before, e):
            take(e, before, "UNCHANGED", "HANDLES")
        else:
            rest.append(e)
    pending, rest = rest, []
    by_shape = {}
    for p in prev:
        if p.id not in used_prev:
            for key in p.shape_keys():
                by_shape.setdefault(key, []).append(p)
    for e in pending:
        candidates = []
        for key in e.shape_keys():
            candidates += [p for p in by_shape.get(key, []) if p.id not in used_prev and p not in candidates]
        candidates.sort(key=lambda p: p.element_class != e.element_class)
        if candidates:
            take(e, candidates[0], "UNCHANGED", "GEOMETRY")
        else:
            rest.append(e)
    pending, rest = rest, []
    for e in pending:
        before = by_handles.get(frozenset(e.handles)) if handles_reliable and e.handles else None
        if before and before.id not in used_prev and same_element(before, e):
            take(e, before, "MODIFIED", "HANDLES")
            continue
        handles = set(e.handles)
        best, best_share = None, 0.0
        for p in prev:
            if not handles_reliable or p.id in used_prev or not p.handles or not handles:
                continue
            share = len(handles & set(p.handles)) / len(handles | set(p.handles))
            if share > best_share and same_element(p, e):
                best, best_share = p, share
        if best and best_share >= HANDLE_OVERLAP:
            take(e, best, "MODIFIED", "HANDLES_PARTIAL")
        else:
            rest.append(e)
    scored = []
    left = [p for p in prev if p.id not in used_prev and p.box]
    for e in rest:
        if not e.box:
            continue
        for p in left:
            if p.element_class == e.element_class:
                score = overlap_score(p, e)
                if score > 0:
                    scored.append((score, p, e))
    matched_current = set()
    for score, p, e in sorted(scored, key=lambda s: -s[0]):
        if p.id in used_prev or e.id in matched_current:
            continue
        take(e, p, "UNCHANGED" if same_shape(p, e) else "MODIFIED", "OUTLINE")
        matched_current.add(e.id)
    for e in rest:
        if e.id not in matched_current:
            pairs.append({"previousId": None, "currentId": e.id, "changeStatus": "NEW", "matchedBy": None})
    removed = [p.id for p in prev if p.id not in used_prev]
    order = {e.id: k for k, e in enumerate(curr)}
    pairs.sort(key=lambda pair: order[pair["currentId"]])
    return {"pairs": pairs, "removed": removed, "offset": [round(offset[0], 4), round(offset[1], 4)]}


class Shape:
    def __init__(self, element):
        self.id = element["id"]
        self.element_class = element.get("elementClass")
        self.handles = list(element.get("handles") or ())
        self.hash = element.get("geometryHash")
        self.outline = [(float(x), float(y)) for x, y in (element.get("outline") or ())]
        self.offset = (0.0, 0.0)

    def shift(self, offset):
        self.offset = offset

    @property
    def points(self):
        dx, dy = self.offset
        return [(x + dx, y + dy) for x, y in self.outline]

    @property
    def box(self):
        if not self.outline:
            return None
        xs, ys = zip(*self.points)
        x0, y0, x1, y1 = min(xs), min(ys), max(xs), max(ys)
        if x1 - x0 < MIN_THICKNESS:
            x0, x1 = (x0 + x1) / 2 - MIN_THICKNESS / 2, (x0 + x1) / 2 + MIN_THICKNESS / 2
        if y1 - y0 < MIN_THICKNESS:
            y0, y1 = (y0 + y1) / 2 - MIN_THICKNESS / 2, (y0 + y1) / 2 + MIN_THICKNESS / 2
        return x0, y0, x1, y1

    @property
    def centre(self):
        b = self.box
        return ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2) if b else None

    @property
    def size(self):
        b = self.box
        return max(b[2] - b[0], b[3] - b[1]) if b else 0.0

    def shape_keys(self):
        keys = []
        if self.hash and self.offset == (0.0, 0.0):
            keys.append(("hash", self.hash))
        if self.outline:
            keys.append(("outline", tuple(sorted((round(x / CENTIMETRE), round(y / CENTIMETRE))
                                                 for x, y in self.points))))
        return keys


def same_shape(a, b):
    if a.hash and b.hash and a.hash == b.hash and a.offset == (0.0, 0.0):
        return True
    return bool(a.outline and b.outline) and a.shape_keys()[-1] == b.shape_keys()[-1]


def same_element(before, element):
    if same_shape(before, element):
        return True
    if not (before.outline and element.outline):
        return True
    if before.element_class != element.element_class:
        return False
    return distance(before.centre, element.centre) <= max(HANDLE_DISTANCE, before.size, element.size)


def overlap_score(p, e):
    iou = box_iou(p.box, e.box)
    if iou >= MIN_IOU:
        return 1.0 + iou
    small, large = sorted((max(p.size, 1e-9), max(e.size, 1e-9)))
    d = distance(p.centre, e.centre)
    if large / small <= SIZE_RATIO and d <= NEAR_DISTANCE:
        return 1.0 - d / (NEAR_DISTANCE + 1e-9)
    return 0.0


def box_iou(a, b):
    w = min(a[2], b[2]) - max(a[0], b[0])
    h = min(a[3], b[3]) - max(a[1], b[1])
    if w <= 0 or h <= 0:
        return 0.0
    inter = w * h
    return inter / ((a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - inter)


def distance(a, b):
    return math.hypot(a[0] - b[0], a[1] - b[1])


def alignment(prev, curr):
    if not prev or not curr or not any(p.outline for p in prev) or not any(c.outline for c in curr):
        return 0.0, 0.0
    hashes = Counter(p.hash for p in prev if p.hash)
    same = sum(1 for c in curr if c.hash and hashes[c.hash])
    if same >= 0.2 * min(len(prev), len(curr)):
        return 0.0, 0.0
    votes = Counter()
    by_class = {}
    for c in curr:
        if c.outline:
            by_class.setdefault(c.element_class, [[], []])[1].append(c)
    for p in prev:
        if p.outline and p.element_class in by_class:
            by_class[p.element_class][0].append(p)
    for before, after in by_class.values():
        if not before or not after or len(before) * len(after) > 4000:
            continue
        for p in before:
            for c in after:
                (px, py), (cx, cy) = p.centre, c.centre
                votes[(round((cx - px) / CENTIMETRE), round((cy - py) / CENTIMETRE))] += 1
    if not votes:
        return 0.0, 0.0
    (dx, dy), support = votes.most_common(1)[0]
    voters = sum(min(len(b), len(a)) for b, a in by_class.values() if b and a and len(b) * len(a) <= 4000)
    if support < max(3, 0.3 * voters):
        return 0.0, 0.0
    return dx * CENTIMETRE, dy * CENTIMETRE
