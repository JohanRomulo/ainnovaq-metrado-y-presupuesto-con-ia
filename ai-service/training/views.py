from training.generator import rect


class Place:
    def __init__(self, x, y, factor=1.0):
        self.x, self.y, self.factor = x, y, factor

    def __call__(self, p):
        return self.x + p[0] * self.factor, self.y + p[1] * self.factor

    def all(self, pts):
        return [self(p) for p in pts]


def view_title(dw, place, width, title, scale):
    if not dw.with_texts:
        return
    x = width * place.factor / 2
    dw.text(title, (place.x + x, place.y - 1.2), h=0.25)
    dw.line((place.x + x - 2.5, place.y - 1.45), (place.x + x + 2.5, place.y - 1.45), "OTHER", "TEXT")
    dw.text(f"ESC. 1/{scale}", (place.x + x, place.y - 1.8), h=0.15)


def level_mark(dw, p, value, prefix="NPT"):
    x, y = p
    dw.polyline([(x, y), (x - 0.15, y + 0.2), (x + 0.15, y + 0.2)], "OTHER", "DIMENSIONS")
    dw.line((x - 0.6, y), (x + 0.6, y), "OTHER", "DIMENSIONS")
    if dw.with_texts:
        dw.text(f"{prefix} {value:+.2f}", (x + 1.4, y + 0.15), "DIMENSIONS", h=0.15)


def vertical_dimension(dw, x, y0, y1):
    dw.line((x, y0), (x, y1), "OTHER", "DIMENSIONS")
    dw.line((x - 0.1, y0), (x + 0.1, y0), "OTHER", "DIMENSIONS")
    dw.line((x - 0.1, y1), (x + 0.1, y1), "OTHER", "DIMENSIONS")
    if dw.with_texts:
        dw.text(f"{y1 - y0:.2f}", (x - 0.35, (y0 + y1) / 2), "DIMENSIONS", h=0.15)


def section(dw, bld, x0, y0, sheet_scale, name, heights):
    r = dw.r
    place = Place(x0, y0 + 2.0)
    floors, floor_to_floor, slab, ground = (heights["floors"], heights["floor_to_floor"], heights["slab_thickness"],
                                            heights["first_floor_level"])
    previous = dw.begin_view("SECTION", name, None, sheet_scale, **heights)
    W = bld.W
    top = ground + floors * floor_to_floor
    dw.line(place((-1, 0)), place((W + 1, 0)), "OTHER", "HATCH")
    dw.hatch(place.all([(-1, -0.3), (W + 1, -0.3), (W + 1, 0), (-1, 0)]), "OTHER", "HATCH", pattern="EARTH", scale=0.05)
    depth = heights["foundation_depth"]
    for x in bld.xs:
        footing = rect(x, -depth + 0.3, r.uniform(1.0, 1.8), 0.6)
        dw.polyline(place.all(footing), "OTHER", "FOOTING")
        dw.hatch(place.all(footing), "OTHER", "HATCH", pattern="AR-CONC", scale=0.02)
    for k in range(floors):
        level = ground + k * floor_to_floor
        slab_bottom = level + floor_to_floor - slab
        slab_pts = [(-0.2, slab_bottom), (W + 0.2, slab_bottom), (W + 0.2, slab_bottom + slab), (-0.2, slab_bottom + slab)]
        dw.polyline(place.all(slab_pts), "OTHER", "BEAM")
        dw.hatch(place.all(slab_pts), "OTHER", "HATCH", pattern=r.choice(["ANSI31", "SOLID"]), scale=0.02)
        for x in bld.xs:
            column = [(x - 0.125, level), (x + 0.125, level), (x + 0.125, slab_bottom), (x - 0.125, slab_bottom)]
            dw.polyline(place.all(column), "OTHER", "COLUMN")
            dw.hatch(place.all(column), "OTHER", "HATCH")
        level_mark(dw, place((W + 1.2, level)), level)
        vertical_dimension(dw, place((W + 3.0, 0))[0], place((0, level))[1], place((0, slab_bottom))[1])
    level_mark(dw, place((W + 1.2, top)), top, "NTT")
    door_x = (bld.xs[0] + bld.xs[1]) / 2
    door = [(door_x - 0.45, ground), (door_x + 0.45, ground), (door_x + 0.45, ground + heights["door_height"]),
            (door_x - 0.45, ground + heights["door_height"])]
    dw.polyline(place.all(door), "OTHER", "DOOR")
    parapet = [(-0.2, top), (0.0, top), (0.0, top + 1.0), (-0.2, top + 1.0)]
    dw.polyline(place.all(parapet), "OTHER", "WALL")
    view_title(dw, place, W, name, sheet_scale)
    dw.end_view(previous)
    return W + 5.0, top + 1.0 + depth + 4.0


def elevation(dw, bld, x0, y0, sheet_scale, heights):
    r = dw.r
    place = Place(x0, y0 + 2.0)
    floors, floor_to_floor, ground = heights["floors"], heights["floor_to_floor"], heights["first_floor_level"]
    name = r.choice(["ELEVACION PRINCIPAL", "FACHADA PRINCIPAL", "ELEVACION FRONTAL"])
    previous = dw.begin_view("ELEVATION", name, None, sheet_scale)
    W = bld.W
    top = ground + floors * floor_to_floor
    dw.line(place((-1, 0)), place((W + 1, 0)), "OTHER", "HATCH")
    dw.polyline(place.all([(0, 0), (W, 0), (W, top + 1.0), (0, top + 1.0)]), "OTHER", "WALL")
    for k in range(floors):
        level = ground + k * floor_to_floor
        if k:
            dw.line(place((0, level)), place((W, level)), "OTHER", "WALL", linetype="DASHED")
        for i in range(len(bld.xs) - 1):
            cx = (bld.xs[i] + bld.xs[i + 1]) / 2
            if k == 0 and i == 0:
                width, sill, height = 0.9, 0.0, heights["door_height"]
            else:
                width, sill, height = r.uniform(1.0, 2.0), heights["window_sill"], heights["window_height"]
            opening = rect(cx, level + sill + height / 2, width, height)
            dw.polyline(place.all(opening), "OTHER", "WINDOW")
            if r.random() < 0.5:
                dw.line(place((cx, level + sill)), place((cx, level + sill + height)), "OTHER", "WINDOW")
    view_title(dw, place, W, name, sheet_scale)
    dw.end_view(previous)
    return W + 2.0, top + 1.0 + 4.0


def footing_detail(dw, x0, y0, sheet_scale, code):
    r = dw.r
    detail_scale = 25
    place = Place(x0, y0 + 2.0, sheet_scale / detail_scale)
    B, h, depth = round(r.uniform(1.2, 2.2), 2), r.choice([0.5, 0.6, 0.7]), r.choice([1.2, 1.5, 1.8])
    name = f"DETALLE DE ZAPATA {code}"
    previous = dw.begin_view("DETAIL", name, None, detail_scale, width=B, height=h, depth=depth)
    footing = [(0, 0), (B, 0), (B, h), (0, h)]
    dw.polyline(place.all(footing), "OTHER", "FOOTING")
    dw.hatch(place.all(footing), "OTHER", "HATCH", pattern="AR-CONC", scale=0.01)
    column = [(B / 2 - 0.15, h), (B / 2 + 0.15, h), (B / 2 + 0.15, depth + 0.3), (B / 2 - 0.15, depth + 0.3)]
    dw.polyline(place.all(column), "OTHER", "COLUMN")
    dw.line(place((0.075, 0.075)), place((B - 0.075, 0.075)), "OTHER", "BEAM")
    for k in range(int(B / 0.2)):
        dw.circle(place((0.1 + 0.2 * k, 0.1)), 0.008 * place.factor, "OTHER", "BEAM")
    dw.line(place((-0.5, depth)), place((B + 0.5, depth)), "OTHER", "HATCH")
    if dw.with_texts:
        dw.text(f"B = {B:.2f}", place((B / 2, -0.25)), "DIMENSIONS", h=0.15)
        dw.text(f"h = {h:.2f}", place((B + 0.45, h / 2)), "DIMENSIONS", h=0.15)
        dw.text(f"NFZ -{depth:.2f}", place((B + 0.6, 0)), "DIMENSIONS", h=0.15)
        dw.text('Ø 5/8" @ 0.20', place((B / 2, 0.25)), "TEXT", h=0.12)
    view_title(dw, place, B, name, detail_scale)
    dw.end_view(previous)
    return B * place.factor + 3.0, (depth + 0.3) * place.factor + 4.0


def beam_detail(dw, x0, y0, sheet_scale, code):
    r = dw.r
    detail_scale = 20
    place = Place(x0, y0 + 2.0, sheet_scale / detail_scale)
    b, h = r.choice([(0.25, 0.5), (0.3, 0.6), (0.25, 0.4), (0.15, 0.2)])
    name = f"SECCION {code}"
    previous = dw.begin_view("DETAIL", name, None, detail_scale, width=b, height=h)
    dw.polyline(place.all([(0, 0), (b, 0), (b, h), (0, h)]), "OTHER", "BEAM")
    c = 0.04
    dw.polyline(place.all([(c, c), (b - c, c), (b - c, h - c), (c, h - c)]), "OTHER", "BEAM")
    bars = r.choice([2, 3])
    for row in (c + 0.015, h - c - 0.015):
        for k in range(bars):
            x = c + 0.015 + k * (b - 2 * c - 0.03) / (bars - 1)
            dw.circle(place((x, row)), 0.008 * place.factor, "OTHER", "BEAM")
    if dw.with_texts:
        dw.text(f"{b:.2f}", place((b / 2, -0.08)), "DIMENSIONS", h=0.12)
        dw.text(f"{h:.2f}", place((b + 0.08, h / 2)), "DIMENSIONS", h=0.12)
        dw.text(f'{2 * bars} Ø 5/8"', place((b / 2, h + 0.1)), "TEXT", h=0.12)
        dw.text('[] Ø 3/8": 1@0.05, 8@0.10, R@0.20', place((b / 2, h + 0.2)), "TEXT", h=0.1)
    view_title(dw, place, b, name, detail_scale)
    dw.end_view(previous)
    return max(b * place.factor + 3.0, 5.0), h * place.factor + 4.5


def openings_schedule(dw, x0, y0, sheet_scale, heights):
    r = dw.r
    rows = [("TIPO", "ANCHO", "ALTO", "ALFEIZAR", "CANT.")]
    for k in range(r.randint(2, 4)):
        rows.append((f"P-{k + 1}", f"{r.choice([0.7, 0.8, 0.9, 1.0]):.2f}", f"{heights['door_height']:.2f}", "-",
                     str(r.randint(1, 6))))
    for k in range(r.randint(1, 3)):
        rows.append((f"V-{k + 1}", f"{r.uniform(1.0, 2.4):.2f}", f"{heights['window_height']:.2f}",
                     f"{heights['window_sill']:.2f}", str(r.randint(1, 6))))
    previous = dw.begin_view("SCHEDULE_LEGEND", "CUADRO DE VANOS", None, sheet_scale)
    cell_w, cell_h = 1.6, 0.5
    width, height = cell_w * 5, cell_h * len(rows)
    top = y0 + height + 1.0
    dw.polyline([(x0, top - height), (x0 + width, top - height), (x0 + width, top), (x0, top)], "OTHER", "LEGEND")
    for k in range(1, len(rows)):
        dw.line((x0, top - k * cell_h), (x0 + width, top - k * cell_h), "OTHER", "LEGEND")
    for k in range(1, 5):
        dw.line((x0 + k * cell_w, top - height), (x0 + k * cell_w, top), "OTHER", "LEGEND")
    if dw.with_texts:
        dw.text("CUADRO DE VANOS", (x0 + width / 2, top + 0.4), "LEGEND", h=0.25)
        for i, row in enumerate(rows):
            for j, value in enumerate(row):
                dw.text(value, (x0 + (j + 0.5) * cell_w, top - (i + 0.5) * cell_h), "LEGEND", h=0.12)
    dw.end_view(previous)
    return width + 1.0, height + 2.0
