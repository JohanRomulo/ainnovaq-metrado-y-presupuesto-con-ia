import re
import sys

import joblib

from app.main import VIEW_MODEL_PATH
from app.pipeline.drawing_file import read_document
from app.pipeline.inspect import inspect_document
from core import heights


def before(texts):
    old = re.compile(r"\b(NPT|NTT|NFP|NPP)\b\s*:?\s*([+-]?\s*\d+(?:[.,]\d+)?)")
    levels, roof = set(), None
    for t in texts:
        m = old.search(t["raw"].upper())
        if m:
            value = round(heights.number(m.group(2)), 3)
            if m.group(1) == "NTT":
                roof = value
            else:
                levels.add(value)
    return sorted(levels), roof


def line(s):
    return f"{s['elementClass']} {s['parameter']} {s['value']:.2f} piso {s['floorLevel'] or '-'} · {s['evidence']}"


def main(path):
    doc = read_document(path)
    view_model = joblib.load(VIEW_MODEL_PATH)
    sections = []
    original = heights.section_heights

    def spy(texts):
        sections.append(texts)
        return original(texts)

    heights.section_heights = spy
    now = inspect_document(doc, view_model)["heightSuggestions"]
    heights.section_heights = original
    print(f"cortes: {len(sections)}")
    for k, texts in enumerate(sections):
        levels, roof = before(texts)
        found = original(texts)
        print(f"  corte {k + 1}: antes {len(levels)} niveles {levels}{' NTT ' + str(roof) if roof else ''}; "
              f"ahora {len([s for s in found if s['elementClass'] == 'COLUMN'])} entrepisos")
    if "--debug" in sys.argv:
        for k, texts in enumerate(sections):
            print(f"  corte {k + 1}, {len(texts)} textos:", [t.get("raw") or t.get("text") for t in texts][:25])
        from collections import Counter
        from app.pipeline.inspect import detect_units, sheets_and_views
        from app.pipeline.drawing_file import UNIT_FACTORS
        from core.sheets import frames_unit
        factor = detect_units(doc)[0]
        framed = frames_unit(doc, UNIT_FACTORS)
        print(f"  unidad: {factor} (por marcos: {framed and UNIT_FACTORS[framed]})")
        if framed:
            factor = UNIT_FACTORS[framed]
        sheets, per_view = sheets_and_views(doc, factor, view_model)
        roles = Counter(v["role"] for s in sheets for v in s["views"])
        print("  vistas por rol:", dict(roles))
        for s in sheets:
            for v, texts in zip(s["views"], per_view):
                pass
        flat = [(s, v) for s in sheets for v in s["views"]]
        for (s, v), texts in zip(flat, per_view):
            marks = [t for t in texts if "NPT" in (t.get("text") or "").upper().replace(".", "")]
            if marks:
                print(f"  {v['role']:<16} {v['title']!r}: {len(marks)} marcas NPT, p. ej. "
                      f"{[(t.get('text'), heights.raw_text(doc, t.get('handle'))) for t in marks[:3]]}")
    print(f"alturas sugeridas ahora: {len(now)}")
    for s in now:
        print("  " + line(s))


if __name__ == "__main__":
    main(sys.argv[1])
