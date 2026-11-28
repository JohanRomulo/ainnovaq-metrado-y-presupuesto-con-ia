import logging
import math
from collections import defaultdict

from ezdxf.addons.drawing import config, frontend, properties
from ezdxf.addons.drawing.backend import BackendInterface

from .inspect import detect_units

BACKGROUND = "#212830"
PAPER = "#ffffff"
MODEL_STEP_M = 0.001
PAPER_STEP_M = 0.00001
FLATTENING_M = 0.002
MIN_HATCH_LINE_M = 0.01
PAPER_FLATTENING_M = 0.00005
PAPER_MIN_HATCH_LINE_M = 0.0005
MAX_POINTS = 6_000_000
HATCHING_TIMEOUT_S = 5.0

log = logging.getLogger(__name__)


TEXT_TYPES = {"TEXT", "MTEXT", "ATTRIB", "ATTDEF", "DIMENSION", "ARC_DIMENSION", "LARGE_RADIAL_DIMENSION", "LEADER",
              "MULTILEADER", "TOLERANCE"}


class TooManyPoints(Exception):
    pass


class SvgPaths(BackendInterface):
    def __init__(self, unit_factor, background=BACKGROUND, step=MODEL_STEP_M, flattening_m=FLATTENING_M):
        self.step = step
        self.flattening_m = flattening_m
        self.k = unit_factor / step
        self.background = background
        self.strokes = defaultdict(list)
        self.fills = defaultdict(list)
        self.points = 0
        self.box = [math.inf, math.inf, -math.inf, -math.inf]
        self.kind = "fill"

    def configure(self, cfg):
        pass

    def set_background(self, color):
        pass

    def enter_entity(self, entity, props):
        self.kind = "text" if entity.dxftype() in TEXT_TYPES else "fill"

    def exit_entity(self, entity):
        pass

    def draw_point(self, pos, props):
        pass

    def draw_image(self, image_data, props):
        pass

    def clear(self):
        pass

    def finalize(self):
        pass

    def draw_line(self, start, end, props):
        self._stroke(props, (start, end))

    def draw_solid_lines(self, lines, props):
        for start, end in lines:
            self._stroke(props, (start, end))

    def draw_path(self, path, props):
        for sub in path.sub_paths():
            self._stroke(props, sub.flattening(self.flattening), sub.is_closed)

    def draw_filled_paths(self, paths, props):
        for path in paths:
            for sub in path.sub_paths():
                self._fill(props, sub.flattening(self.flattening))

    def draw_filled_polygon(self, points, props):
        self._fill(props, points.vertices())

    @property
    def flattening(self):
        return max(self.flattening_m, self.step) / self.step / self.k

    def _stroke(self, props, points, closed=False):
        d = self._data(points, closed)
        if d:
            self.strokes[(props.color[:7], round(props.lineweight, 2))].append(d)

    def _fill(self, props, points):
        color = props.color[:7]
        if color == self.background:
            return
        d = self._data(points, True)
        if d:
            self.fills[(self.kind, color)].append(d)

    def _data(self, points, closed):
        k = self.k
        out = []
        px = py = None
        for p in points:
            x, y = round(p.x * k), round(p.y * k)
            if px is None:
                out.append(f"M{x} {y}")
                self._extend(x, y)
            elif x != px or y != py:
                out.append(f"l{x - px} {y - py}")
                self._extend(x, y)
            else:
                continue
            px, py = x, y
        if len(out) < 2:
            return ""
        self.points += len(out)
        if self.points > MAX_POINTS:
            raise TooManyPoints()
        return "".join(out) + ("z" if closed else "")

    def _extend(self, x, y):
        b = self.box
        if x < b[0]:
            b[0] = x
        if y < b[1]:
            b[1] = y
        if x > b[2]:
            b[2] = x
        if y > b[3]:
            b[3] = y

    def markup(self):
        parts = [f'<path style="fill:var(--dw-{kind},{color})" stroke="none" d="{"".join(ds)}"/>'
                 for (kind, color), ds in self.fills.items()]
        for (color, lineweight), ds in self.strokes.items():
            parts.append(f'<path style="stroke:var(--dw-stroke,{color})" stroke-width="{stroke_px(lineweight):g}" '
                         f'vector-effect="non-scaling-stroke" d="{"".join(ds)}"/>')
        return "".join(parts)


def stroke_px(lineweight_mm):
    return round(min(4.0, max(0.75, lineweight_mm * 4)), 2)


def render_svg(doc, unit_factor=None) -> str:
    if unit_factor is None:
        unit_factor = detect_units(doc)[0]
    return draw(doc, doc.modelspace(), unit_factor, BACKGROUND)


def presentation_layouts(doc):
    layouts = [doc.layouts.get(name) for name in doc.layouts.names_in_taborder() if name != "Model"]
    return [layout for layout in layouts if any(e.dxftype() != "VIEWPORT" for e in layout)]


def render_layout(doc, layout) -> str:
    paper_factor = 0.0254 if layout.dxf.get("plot_paper_units", 1) == 0 else 0.001
    return draw(doc, layout, paper_factor, PAPER, PAPER_STEP_M, PAPER_FLATTENING_M, PAPER_MIN_HATCH_LINE_M)


def draw(doc, layout, unit_factor, background, step=MODEL_STEP_M, flattening_m=FLATTENING_M,
         min_hatch_line_m=MIN_HATCH_LINE_M) -> str:
    ctx = properties.RenderContext(doc)
    ctx.set_current_layout(layout)
    out = SvgPaths(unit_factor, background, step, flattening_m)
    cfg = config.Configuration(
        background_policy=config.BackgroundPolicy.CUSTOM,
        custom_bg_color=background,
        max_flattening_distance=flattening_m / unit_factor,
        min_hatch_line_distance=min_hatch_line_m / unit_factor,
        hatching_timeout=HATCHING_TIMEOUT_S,
    )
    truncated = False
    try:
        frontend.Frontend(ctx, out, config=cfg).draw_layout(
            layout, finalize=True, filter_func=lambda e: e.dxftype() != "WIPEOUT")
    except TooManyPoints:
        truncated = True
        log.warning("The drawing has more than %d points: the rest is not drawn", MAX_POINTS)
    x0, y0, x1, y1 = (v * step for v in out.box) if out.points else (0, 0, 1, 1)
    return (
        '<svg xmlns="http://www.w3.org/2000/svg" '
        f'viewBox="{x0:.5f} {-y1:.5f} {x1 - x0:.5f} {y1 - y0:.5f}" data-unit="m" '
        f'data-background="{background}" data-truncated="{str(truncated).lower()}">'
        '<g id="drawing" transform="scale(1,-1)">'
        f'<g transform="scale({step:g})" fill="none" stroke-linecap="round" stroke-linejoin="round">'
        f'{out.markup()}</g></g></svg>'
    )
