import math
from collections import Counter

import numpy as np
from scipy.spatial import cKDTree

UNKNOWN = "UNKNOWN"

PIECE = 0.15
TOUCH = 0.03
STROKE = 0.06
SYMBOL = 0.8


def box(e):
    xs = [p[0] for p in e["outline"]]
    ys = [p[1] for p in e["outline"]]
    return min(xs), min(ys), max(xs), max(ys)


def size(b):
    return max(b[2] - b[0], b[3] - b[1])


def gap(a, b):
    dx = max(0.0, max(a[0], b[0]) - min(a[2], b[2]))
    dy = max(0.0, max(a[1], b[1]) - min(a[3], b[3]))
    return math.hypot(dx, dy)


def piece(e):
    return (e["elementClass"] == UNKNOWN and not e.get("blockName") and e.get("viewIndex") is not None
            and len(e["outline"]) >= 1 and size(box(e)) <= PIECE)


def components(boxes):
    parent = list(range(len(boxes)))

    def find(k):
        while parent[k] != k:
            parent[k] = parent[parent[k]]
            k = parent[k]
        return k

    centres = np.array([((b[0] + b[2]) / 2, (b[1] + b[3]) / 2) for b in boxes])
    tree = cKDTree(centres)
    for i, j in tree.query_pairs(r=PIECE + TOUCH):
        if gap(boxes[i], boxes[j]) <= TOUCH:
            parent[find(i)] = find(j)
    groups = {}
    for k in range(len(boxes)):
        groups.setdefault(find(k), []).append(k)
    return list(groups.values())


def merge(members, boxes):
    first = members[0]
    x0 = min(b[0] for b in boxes)
    y0 = min(b[1] for b in boxes)
    x1 = max(b[2] for b in boxes)
    y1 = max(b[3] for b in boxes)
    length, width = max(x1 - x0, y1 - y0), min(x1 - x0, y1 - y0)
    guesses = Counter(a["elementClass"] for m in members for a in m["alternatives"][:1] if a["elementClass"] != "OTHER")
    guess = guesses.most_common(1)[0][0] if guesses else None
    confidence = max((a["confidence"] for m in members for a in m["alternatives"][:1] if a["elementClass"] == guess),
                     default=0.0)
    merged = dict(first)
    merged.update({
        "handles": [h for m in members for h in m["handles"]],
        "outline": [[round(x0, 4), round(y0, 4)], [round(x1, 4), round(y0, 4)], [round(x1, 4), round(y1, 4)],
                    [round(x0, 4), round(y1, 4)]],
        "alternatives": ([{"elementClass": guess, "confidence": round(confidence, 3)}] if guess else [])
        + [{"elementClass": "OTHER", "confidence": 0.0}],
        "measurements": dict(first["measurements"], length=round(length, 4), width=round(width, 4),
                             area=round(length * width, 4), perimeter=round(2 * (length + width), 4)),
        "warning": f"Símbolo dibujado sin bloque ({len(members)} trazos): clasifícalo una vez para todo su grupo",
        "unknownGroup": f"SYMBOL:{first.get('sourceLayer') or ''}:{len(members)}:"
                        f"{round(length / 0.05) * 0.05:.2f}x{round(width / 0.05) * 0.05:.2f}",
    })
    return merged


def set_aside(e, b):
    detected = next((a["elementClass"] for a in e["alternatives"] if a["elementClass"] != "OTHER"), None)
    e.update({"elementClass": "OTHER", "reviewStatus": "OK", "baseQuantity": 0.0, "baseUnit": None,
              "mappingName": None, "unknownGroup": None,
              "warning": f"Trazo suelto de {size(b) * 100:.0f} cm: no es un elemento"
                         + (f" (la IA lo vio como {detected})" if detected else "")})


def regroup(elements):
    pieces = [k for k, e in enumerate(elements) if piece(e)]
    if not pieces:
        return elements
    by_place = {}
    for k in pieces:
        by_place.setdefault((elements[k]["viewIndex"], elements[k].get("sourceLayer")), []).append(k)
    replace, drop = {}, set()
    for ks in by_place.values():
        boxes = [box(elements[k]) for k in ks]
        for group in components(boxes):
            members = [ks[g] for g in group]
            group_boxes = [boxes[g] for g in group]
            whole = (min(b[0] for b in group_boxes), min(b[1] for b in group_boxes),
                     max(b[2] for b in group_boxes), max(b[3] for b in group_boxes))
            if len(members) == 1:
                if size(whole) <= STROKE:
                    set_aside(elements[members[0]], whole)
                continue
            if size(whole) > SYMBOL:
                continue
            replace[members[0]] = merge([elements[k] for k in members], group_boxes)
            drop.update(members[1:])
    return [replace.get(k, e) for k, e in enumerate(elements) if k not in drop]
