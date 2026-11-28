from training import views
from training.generator import Building, Drawing, _save, draw_plan

A1 = (0.841, 0.594)
SHEET_SCALES = [50, 75, 100, 125]
DISCIPLINE = {"ARCH": "ARCHITECTURE", "STRUCT_FORMWORK": "STRUCTURES", "STRUCT_FOUNDATION": "STRUCTURES",
              "ELEC": "ELECTRICAL", "PLUMB": "PLUMBING", "SECTIONS": "ARCHITECTURE"}
CODE_PREFIX = {"ARCH": "A", "STRUCT_FORMWORK": "E", "STRUCT_FOUNDATION": "E", "ELEC": "IE", "PLUMB": "IS",
               "SECTIONS": "A"}
SHEET_NAMES = {"ARCH": ["ARQUITECTURA - PLANTA {floor}", "DISTRIBUCION {floor}"],
               "STRUCT_FORMWORK": ["ENCOFRADO DE TECHO {floor}", "ESTRUCTURAS - ALIGERADO {floor}"],
               "STRUCT_FOUNDATION": ["CIMENTACION", "ESTRUCTURAS - CIMENTACION Y DETALLES"],
               "ELEC": ["INSTALACIONES ELECTRICAS {floor}", "ALUMBRADO Y TOMACORRIENTES {floor}"],
               "PLUMB": ["INSTALACIONES SANITARIAS {floor}", "AGUA Y DESAGUE {floor}"],
               "SECTIONS": ["CORTES Y ELEVACIONES", "ARQUITECTURA - CORTES Y ELEVACION"]}
FLOOR_NAMES = {"1": "PRIMER PISO", "2": "SEGUNDO PISO", "3": "TERCER PISO"}


def fitting_scale(width, height, share_w, share_h):
    for scale in SHEET_SCALES:
        if width <= share_w * A1[0] * scale and height <= share_h * A1[1] * scale:
            return scale
    return SHEET_SCALES[-1]


def frame_and_title_block(dw, width, height, scale, code, name):
    m = 0.01 * scale
    dw.polyline([(0, 0), (width, 0), (width, height), (0, height)], "OTHER", "TITLE_BLOCK")
    dw.polyline([(m, m), (width - m, m), (width - m, height - m), (m, height - m)], "OTHER", "TITLE_BLOCK")
    tw, th = 0.18 * scale, 0.07 * scale
    x0, y0 = width - m - tw, m
    dw.polyline([(x0, y0), (x0 + tw, y0), (x0 + tw, y0 + th), (x0, y0 + th)], "OTHER", "TITLE_BLOCK")
    for k in range(1, 4):
        dw.line((x0, y0 + k * th / 4), (x0 + tw, y0 + k * th / 4), "OTHER", "TITLE_BLOCK")
    h = 0.003 * scale
    if dw.with_texts:
        dw.text("PROYECTO: " + dw.r.choice(["VIVIENDA UNIFAMILIAR", "VIVIENDA MULTIFAMILIAR", "REMODELACION"]),
                (x0 + tw / 2, y0 + 3.5 * th / 4), "TITLE_BLOCK", h=h)
        dw.text(name, (x0 + tw / 2, y0 + 2.5 * th / 4), "TITLE_BLOCK", h=h)
        dw.text(f"ESCALA: 1/{scale}", (x0 + tw / 4, y0 + 1.5 * th / 4), "TITLE_BLOCK", h=h)
        dw.text("FECHA: " + dw.r.choice(["OCTUBRE 2026", "SET. 2026", "2026"]), (x0 + tw / 2, y0 + 0.5 * th / 4),
                "TITLE_BLOCK", h=h)
    dw.text(f"LAMINA: {code}", (x0 + 3 * tw / 4, y0 + 1.5 * th / 4), "TITLE_BLOCK", h=1.4 * h)
    return tw, th


def section_sizes(bld, heights):
    top = heights["first_floor_level"] + heights["floors"] * heights["floor_to_floor"]
    return {"section": (bld.W + 5.0, top + 1.0 + heights["foundation_depth"] + 4.0),
            "elevation": (bld.W + 2.0, top + 5.0)}


def generate_sheet_set(seed, folder, layer_style=None, test=False, block_style=None, with_texts=None):
    dw = Drawing(seed, layer_style=layer_style, test=test, block_style=block_style)
    if with_texts is not None:
        dw.with_texts = with_texts
    r = dw.r
    dw.ang = 0.0
    dw.in_sheet = True
    bld = Building(r, dw.profile)
    floors = r.choice([1, 2, 2, 3])
    heights = {"floors": floors, "floor_to_floor": round(round(r.uniform(2.6, 3.1) / 0.05) * 0.05, 2),
               "slab_thickness": r.choice([0.17, 0.2, 0.25]), "first_floor_level": r.choice([0.15, 0.3]),
               "foundation_depth": r.choice([1.2, 1.5, 1.8]), "door_height": r.choice([2.1, 2.2, 2.4]),
               "window_height": r.choice([1.0, 1.2, 1.5]), "window_sill": r.choice([0.9, 1.0, 1.1])}
    candidates = [("ARCH", str(f)) for f in range(1, floors + 1)] + [("SECTIONS", None), ("STRUCT_FOUNDATION", "1")]
    candidates += [("STRUCT_FORMWORK", str(f)) for f in range(1, floors + 1)] + [("ELEC", "1"), ("PLUMB", "1")]
    chosen = sorted(r.sample(range(len(candidates)), k=min(len(candidates), r.randint(2, 7))))
    sheets, counters = [], {}
    x = dw.ox
    y = dw.oy
    for index in chosen:
        kind, floor = candidates[index]
        prefix = CODE_PREFIX[kind]
        dw.kind = kind
        if kind == "ELEC":
            dw.gas_choice = r.random() < (0.5 if dw.profile == "ainnovaq" else 0.15)
            prefix = "IG" if dw.gas_choice else prefix
        counters[prefix] = counters.get(prefix, 0) + 1
        code = f"{prefix}-{counters[prefix]:02d}"
        name = r.choice(SHEET_NAMES[kind]).format(floor=FLOOR_NAMES.get(floor, "")).strip()
        first_view = len(dw.views)
        dw.ox, dw.oy = x, y
        if kind == "SECTIONS":
            scale, width = sections_sheet(dw, bld, heights, code, name)
        else:
            scale, width = plan_sheet(dw, bld, kind, floor, heights, code, name)
        height = A1[1] * scale
        sheets.append({"code": code, "name": name, "discipline": DISCIPLINE[kind], "scale": f"1:{scale}",
                       "sheet_kind": kind, "floor_level": floor,
                       "frame": [x, y, x + width * dw.s, y + height * dw.s],
                       "views": list(range(first_view, len(dw.views)))})
        x += (width + r.uniform(5, 20)) * dw.s
    return _save(dw, folder, f"sheets_{seed:05d}_{len(sheets)}sheets_{dw.layer_style}", "SHEET_SET",
                 sheets=sheets, heights=heights)


def plan_sheet(dw, bld, kind, floor, heights, code, name):
    r = dw.r
    scale = fitting_scale(bld.W + 14, bld.D + 8, 0.6, 0.85)
    width, height = A1[0] * scale, A1[1] * scale
    tw, th = frame_and_title_block(dw, width, height, scale, code, name)
    m = 0.01 * scale
    sheet_x, sheet_y = dw.ox, dw.oy
    dw.ox, dw.oy = sheet_x + (m + 4) * dw.s, sheet_y + (m + 5) * dw.s
    title = f"PLANTA {FLOOR_NAMES[floor]}" if kind in ("ARCH", "ELEC", "PLUMB") else name
    plan_view = draw_plan(dw, bld, kind, floor_level=floor, title=title, scale=f"1:{scale}")
    if dw.with_texts:
        previous, dw.current_view = dw.current_view, plan_view
        dw.text(f"{title}  ESC. 1/{scale}", (bld.W / 2, -4.5), h=0.004 * scale)
        dw.current_view = previous
    dw.ox, dw.oy = sheet_x, sheet_y
    pending = []
    if kind == "ARCH" and r.random() < 0.5:
        pending.append(lambda vx, vy: views.openings_schedule(dw, vx, vy, scale, heights))
    elif kind == "STRUCT_FORMWORK":
        for k in range(r.choice([0, 1, 2, 3])):
            pending.append(lambda vx, vy, k=k: views.beam_detail(dw, vx, vy, scale, f"V-{101 + k}"))
    elif kind == "STRUCT_FOUNDATION":
        for k in range(r.choice([0, 1, 2])):
            pending.append(lambda vx, vy, k=k: views.footing_detail(dw, vx, vy, scale, f"Z-{k + 1}"))
    vx, vy = m + 4 + bld.W + 12, m + th + 2
    for draw in pending:
        _, view_height = draw(vx, vy)
        vy += view_height + 1.0
    return scale, width


def sections_sheet(dw, bld, heights, code, name):
    r = dw.r
    sizes = section_sizes(bld, heights)
    names = ["CORTE A-A", "CORTE B-B"][: r.choice([1, 1, 2])]
    with_elevation = r.random() < 0.6
    total_height = len(names) * sizes["section"][1] + (sizes["elevation"][1] if with_elevation else 0)
    scale = fitting_scale(sizes["section"][0] + 4, total_height + 8, 0.75, 0.9)
    width, height = A1[0] * scale, A1[1] * scale
    _, th = frame_and_title_block(dw, width, height, scale, code, name)
    m = 0.01 * scale
    vx, vy = m + 3, m + th + 2
    for view_name in names:
        _, view_height = views.section(dw, bld, vx, vy, scale, view_name, heights)
        vy += view_height + 1.0
    if with_elevation:
        views.elevation(dw, bld, vx, vy, scale, heights)
    return scale, width

