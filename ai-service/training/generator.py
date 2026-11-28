import json
import math
import os
import random
import sys

import ezdxf
from ezdxf import bbox as ezbbox
from ezdxf.enums import TextEntityAlignment

SHEET_KINDS = ["ARCH", "STRUCT_FORMWORK", "STRUCT_FOUNDATION", "ELEC", "PLUMB"]
PLAN_VIEW = {"ARCH": "ARCHITECTURE_PLAN", "STRUCT_FORMWORK": "STRUCTURAL_PLAN", "STRUCT_FOUNDATION": "FOUNDATION_PLAN",
             "ELEC": "ELECTRICAL_PLAN", "PLUMB": "PLUMBING_PLAN"}
KIND_SPECIALTY = {"ARCH": "ARCHITECTURE", "SECTIONS": "ARCHITECTURE", "STRUCT_FORMWORK": "STRUCTURES",
                  "STRUCT_FOUNDATION": "STRUCTURES", "ELEC": "ELECTRICAL", "PLUMB": "PLUMBING"}
FLOOR_PATTERNS = ["NET", "SQUARE", "ANSI37", "AR-PARQ1", "AR-HBONE", "DOTS"]
_XREFS = ["ARQ-BASE", "PLANTA", "BASE", "X-ARQ", "ESTRUCTURAS"]
TRAINING_LAYER_STYLES = ["descriptive", "aia", "discipline", "random", "all_zero"]
TEST_LAYER_STYLES = ["abbreviated", "colors"]

_DESCRIPTIVE = {
    "WALL": ["MUROS", "MURO", "ALBAÑILERIA", "A-MUROS", "MUROS LADRILLO", "TABIQUERIA"],
    "COLUMN": ["COLUMNAS", "COLUMNA", "E-COLUMNAS", "COLUMNAS CONCRETO"],
    "SHEAR_WALL": ["PLACAS", "PLACA", "MUROS DE CORTE", "E-PLACAS"],
    "BEAM": ["VIGAS", "VIGA", "E-VIGAS", "VIGAS PERALTADAS"],
    "FOOTING": ["ZAPATAS", "ZAPATA", "CIM-ZAPATAS"],
    "STRIP_FOUNDATION": ["CIMIENTOS", "CIMIENTO CORRIDO", "CIM-CORRIDO", "CIMENTACION"],
    "RETAINING_WALL": ["MURO CONTENCION", "MUROS DE CONTENCION", "E-CONTENCION"],
    "FOUNDATION_BEAM": ["VIGAS DE CIMENTACION", "VIGA CIMENTACION", "V.C.", "E-VIGAS CIM"],
    "PLINTH": ["SOBRECIMIENTOS", "SOBRECIMIENTO", "S-C", "E-SOBRECIMIENTO"],
    "SLAB": ["LOSA", "ALIGERADO", "LOSA ALIGERADA", "LOSA MACIZA", "E-LOSAS"],
    "STAIRS": ["ESCALERA", "ESCALERAS", "A-ESCALERA", "E-ESCALERA"],
    "WATER_TANK": ["CISTERNA", "TANQUE ELEVADO", "E-CISTERNA"],
    "RAILING": ["BARANDA", "BARANDAS", "A-BARANDA", "PASAMANOS"],
    "DOOR": ["PUERTAS", "PUERTA", "CARPINTERIA PUERTAS", "A-PUERTAS"],
    "WINDOW": ["VENTANAS", "VENTANA", "CARPINTERIA VENTANAS", "VIDRIOS"],
    "OUTLET": ["TOMACORRIENTES", "TOMAS", "IE-TOMACORRIENTES"],
    "SWITCH": ["INTERRUPTORES", "IE-INTERRUPTORES", "INTERRUPTOR"],
    "LIGHT_POINT": ["ALUMBRADO", "LUMINARIAS", "IE-ALUMBRADO", "CENTROS DE LUZ"],
    "PANEL_BOARD": ["TABLERO", "TABLEROS", "IE-TABLERO"],
    "ELECTRICAL_CONDUIT": ["CIRCUITOS", "CANALIZACION", "IE-CIRCUITOS", "CIRCUITOS ALUMBRADO"],
    "TOILET": ["APARATOS SANITARIOS", "SANITARIOS", "IS-APARATOS"],
    "SINK": ["APARATOS SANITARIOS", "SANITARIOS", "IS-APARATOS"],
    "SHOWER": ["APARATOS SANITARIOS", "SANITARIOS", "IS-APARATOS"],
    "BIDET": ["APARATOS SANITARIOS", "SANITARIOS", "IS-APARATOS"],
    "URINAL": ["APARATOS SANITARIOS", "SANITARIOS", "IS-APARATOS"],
    "KITCHEN_SINK": ["APARATOS SANITARIOS", "LAVADEROS", "IS-APARATOS"],
    "FLOOR_DRAIN": ["SUMIDEROS", "IS-ACCESORIOS", "DESAGUE ACCESORIOS"],
    "CLEANOUT_BOX": ["CAJAS DE REGISTRO", "REGISTROS", "IS-CAJAS"],
    "THREADED_CLEANOUT": ["REGISTROS", "IS-ACCESORIOS", "DESAGUE ACCESORIOS"],
    "VALVE": ["VALVULAS", "IS-VALVULAS", "AGUA ACCESORIOS"],
    "WATER_HEATER": ["TERMA", "CALENTADOR", "IS-TERMA"],
    "VENT_PIPE": ["VENTILACION", "IS-VENTILACION", "RED VENTILACION"],
    "SPECIAL_OUTLET": ["SALIDAS ESPECIALES", "IE-FUERZA", "FUERZA"],
    "COMMUNICATIONS": ["COMUNICACIONES", "TV-DATA", "IE-COMUNICACIONES", "TELEFONO"],
    "DOORBELL": ["TIMBRE", "IE-TIMBRE", "COMUNICACIONES"],
    "GROUNDING": ["POZO A TIERRA", "IE-PUESTA A TIERRA", "TIERRA"],
    "GAS_POINT": ["GAS", "IG-PUNTOS", "SALIDAS GAS"],
    "GAS_PIPE": ["GAS", "TUBERIA GAS", "IG-TUBERIA"],
    "COLD_WATER_PIPE": ["AGUA FRIA", "IS-AGUA FRIA", "RED AGUA FRIA"],
    "HOT_WATER_PIPE": ["AGUA CALIENTE", "IS-AGUA CALIENTE", "RED AGUA CALIENTE"],
    "DRAIN_PIPE": ["DESAGUE", "IS-DESAGUE", "RED DESAGUE"],
    "FURNITURE": ["MOBILIARIO", "MUEBLES", "A-MOBILIARIO"],
    "DIMENSIONS": ["COTAS", "DIMENSIONES", "A-COTAS"],
    "TEXT": ["TEXTOS", "TEXTO", "NOMBRES AMBIENTES"],
    "GRID": ["EJES", "EJE", "E-EJES"],
    "HATCH": ["ACHURADO", "ACHURADOS", "HATCH", "PISOS"],
    "TITLE_BLOCK": ["MEMBRETE", "MARCO", "ROTULO"],
    "LEGEND": ["LEYENDA", "LEYENDA", "SIMBOLOGIA"],
}
_AIA = {
    "WALL": "A-WALL", "COLUMN": "S-COLS", "SHEAR_WALL": "S-WALL-SHER", "BEAM": "S-BEAM",
    "FOOTING": "S-FNDN", "STRIP_FOUNDATION": "S-FNDN-STRP", "RETAINING_WALL": "S-WALL-RETN",
    "DOOR": "A-DOOR", "WINDOW": "A-GLAZ", "OUTLET": "E-POWR", "SWITCH": "E-LITE-SWCH",
    "LIGHT_POINT": "E-LITE", "PANEL_BOARD": "E-PANL", "ELECTRICAL_CONDUIT": "E-COND",
    "TOILET": "P-FIXT", "SINK": "P-FIXT", "SHOWER": "P-FIXT",
    "COLD_WATER_PIPE": "P-DOMW-CWTR", "HOT_WATER_PIPE": "P-DOMW-HOTW",
    "DRAIN_PIPE": "P-SANR-PIPE", "FURNITURE": "A-FURN", "FOUNDATION_BEAM": "S-FNDN-BEAM", "PLINTH": "S-FNDN-PLTH",
    "SLAB": "S-SLAB", "STAIRS": "A-FLOR-STRS", "WATER_TANK": "P-TANK", "RAILING": "A-FLOR-HRAL", "BIDET": "P-FIXT",
    "URINAL": "P-FIXT", "KITCHEN_SINK": "P-FIXT", "FLOOR_DRAIN": "P-SANR-FLDR", "CLEANOUT_BOX": "P-SANR-CLNO",
    "THREADED_CLEANOUT": "P-SANR-CLNO", "VALVE": "P-DOMW-VALV", "WATER_HEATER": "P-DOMW-HTR", "VENT_PIPE": "P-SANR-VENT",
    "SPECIAL_OUTLET": "E-POWR-SPCL", "COMMUNICATIONS": "T-COMM", "DOORBELL": "T-COMM-BELL", "GROUNDING": "E-GRND",
    "GAS_POINT": "P-GAS-OUTL", "GAS_PIPE": "P-GAS-PIPE", "DIMENSIONS": "A-ANNO-DIMS",
    "TEXT": "A-ANNO-TEXT", "GRID": "S-GRID", "HATCH": "A-PATT", "TITLE_BLOCK": "G-ANNO-TTLB",
    "LEGEND": "G-ANNO-LEGN",
}
_ABBREVIATED = {
    "WALL": "MUR", "COLUMN": "COL", "SHEAR_WALL": "PLA", "BEAM": "VIG", "FOOTING": "ZAP",
    "STRIP_FOUNDATION": "C.C.", "RETAINING_WALL": "M.C.", "DOOR": "PTA", "WINDOW": "VEN",
    "OUTLET": "TOM", "SWITCH": "INT", "LIGHT_POINT": "LUZ", "PANEL_BOARD": "TAB",
    "ELECTRICAL_CONDUIT": "CIRC", "TOILET": "SSHH", "SINK": "SSHH", "SHOWER": "SSHH",
    "FLOOR_DRAIN": "SUM", "CLEANOUT_BOX": "C.R.", "THREADED_CLEANOUT": "R.R.", "COLD_WATER_PIPE": "A.F.",
    "HOT_WATER_PIPE": "A.C.", "FOUNDATION_BEAM": "V.C.", "PLINTH": "S.C.", "SLAB": "LOS", "STAIRS": "ESC",
    "WATER_TANK": "CIST", "RAILING": "BAR", "BIDET": "SSHH", "URINAL": "SSHH", "KITCHEN_SINK": "LAVAD",
    "VALVE": "VAL", "WATER_HEATER": "TERM", "VENT_PIPE": "VENT", "SPECIAL_OUTLET": "FZA", "COMMUNICATIONS": "COM",
    "DOORBELL": "TIM", "GROUNDING": "P.T.", "GAS_POINT": "GAS", "GAS_PIPE": "GAS",
    "DRAIN_PIPE": "DES", "FURNITURE": "MOB", "DIMENSIONS": "COT", "TEXT": "TXT",
    "GRID": "EJE", "HATCH": "ACH", "TITLE_BLOCK": "MARCO", "LEGEND": "LEY",
}
_DISCIPLINE = {
    "WALL": "ARQ", "DOOR": "ARQ", "WINDOW": "ARQ", "FURNITURE": "ARQ", "HATCH": "ARQ",
    "COLUMN": "EST", "SHEAR_WALL": "EST", "BEAM": "EST", "FOOTING": "EST", "STRIP_FOUNDATION": "EST",
    "RETAINING_WALL": "EST", "FOUNDATION_BEAM": "EST", "PLINTH": "EST", "SLAB": "EST", "STAIRS": "EST",
    "WATER_TANK": "EST", "RAILING": "ARQ", "OUTLET": "IIEE", "SWITCH": "IIEE", "LIGHT_POINT": "IIEE",
    "PANEL_BOARD": "IIEE", "ELECTRICAL_CONDUIT": "IIEE", "TOILET": "IISS", "SINK": "IISS",
    "SHOWER": "IISS", "BIDET": "IISS", "URINAL": "IISS", "KITCHEN_SINK": "IISS", "FLOOR_DRAIN": "IISS",
    "CLEANOUT_BOX": "IISS", "THREADED_CLEANOUT": "IISS", "VALVE": "IISS", "WATER_HEATER": "IISS", "VENT_PIPE": "IISS",
    "SPECIAL_OUTLET": "IIEE", "COMMUNICATIONS": "IIEE", "DOORBELL": "IIEE", "GROUNDING": "IIEE", "GAS_POINT": "IG",
    "GAS_PIPE": "IG", "COLD_WATER_PIPE": "IISS",
    "HOT_WATER_PIPE": "IISS", "DRAIN_PIPE": "IISS",
}
_COLORS = ["ROJO", "AZUL", "VERDE", "AMARILLO", "CYAN", "MAGENTA", "GRIS", "BLANCO", "NARANJA"]

_BLOCKS = {
    "DOOR": ["PUERTA", "P-1", "PUERTA_090", "PTA", "DOOR", "PUERTA CONTRAPLACADA"],
    "WINDOW": ["VENTANA", "V-1", "VENTANA_CORREDIZA", "WINDOW", "VEN"],
    "COLUMN": ["C-1", "COLUMNA", "COL 25X50", "C1"],
    "OUTLET": ["TOMACORRIENTE", "TOMA DOBLE", "TOMACORRIENTE BIPOLAR", "TC"],
    "SWITCH": ["INTERRUPTOR", "INTERRUPTOR SIMPLE", "S1", "INT-SIMPLE"],
    "LIGHT_POINT": ["CENTRO DE LUZ", "SALIDA TECHO", "LUMINARIA", "SPOT", "BRAQUETE"],
    "PANEL_BOARD": ["TABLERO", "TD-1", "TABLERO DISTRIBUCION", "TG"],
    "TOILET": ["INODORO", "WC", "INODORO TANQUE BAJO", "TOILET"],
    "SINK": ["LAVATORIO", "LAV", "LAVAMANOS", "OVALIN"],
    "KITCHEN_SINK": ["LAVADERO", "TARJA", "LAVADERO COCINA", "LAVADERO ROPA"],
    "BIDET": ["BIDET", "BIDE"],
    "URINAL": ["URINARIO", "URINARIO PARED"],
    "SHOWER": ["DUCHA", "SHOWER", "DUCHA 80X80"],
    "FLOOR_DRAIN": ["SUMIDERO", "SUM 2", "SUMIDERO 2"],
    "CLEANOUT_BOX": ["CAJA REGISTRO", "REG 12X24", "CR 12X24", "CAJA DE REGISTRO"],
    "THREADED_CLEANOUT": ["REGISTRO ROSCADO", "RR", "REG ROSCADO"],
    "VALVE": ["VALVULA", "VALVULA COMPUERTA", "LLAVE", "VC"],
    "WATER_HEATER": ["TERMA", "TERMA 80L", "CALENTADOR"],
    "SPECIAL_OUTLET": ["SALIDA COCINA", "SALIDA TERMA", "FUERZA", "SALIDA ESPECIAL"],
    "COMMUNICATIONS": ["TV", "DATA", "TELEFONO", "INTERCOMUNICADOR", "IE Salida TP 1", "IE Intercomunicador"],
    "DOORBELL": ["TIMBRE", "PULSADOR TIMBRE"],
    "GROUNDING": ["POZO TIERRA", "PUESTA A TIERRA", "PT"],
    "GAS_POINT": ["PUNTO GAS", "SALIDA GAS", "GAS"],
    "FURNITURE": ["CAMA", "MESA", "SOFA", "SILLA", "COMEDOR", "ESCRITORIO", "COCINA"],
    "OTHER": ["NORTE", "EJE", "NIVEL", "CORTE"],
}

AINNOVAQ_SHARE = 0.6
NO_HINTS_SHARE = 0.12
NAMED_LINETYPES = {"TV": [0.6, 0.4, -0.1, 0.0, -0.1], "DATA": [0.5, 0.3, -0.1, 0.0, -0.1],
                   "TP": [0.55, 0.35, -0.1, 0.0, -0.1], "INTERCOMUNICADOR": [0.7, 0.5, -0.1, 0.0, -0.1],
                   "RAYITAS": [0.2, 0.1, -0.1], "VENTILACION": [0.4, 0.25, -0.15]}
_AMBIGUOUS = ["0", "PLUMILLA 0.25", "PLUMA 2", "1", "2", "3", "0.20", "Layer1"]
_AINNOVAQ_LINEWEIGHTS = [-3, -3, -3, 25, 13, 20, 5, 9, 50]
_LINEWEIGHTS = [-3, -3, 0, 5, 9, 13, 15, 18, 20, 25, 30, 35, 40, 50, 70]
_KEYS = ["asdfg", "hjkl", "qwert", "yuiop", "zxcv", "bnm"]


BOOSTED = 0.9


def chance(r, p, boost=False):
    return r.random() < (max(p, BOOSTED) if boost else p)


def gibberish(r):
    if r.random() < 0.15:
        return r.choice(["Caja Cuadrada 15x15", "IE Salida", "simbolo", "Bloque"]) + f" {r.randint(1, 9)}"
    row = r.choice(_KEYS)
    return "".join(r.choice(row) for _ in range(r.randint(4, 8))) + ("o" * r.randint(0, 4) if r.random() < 0.1 else "")


AINNOVAQ_COLUMNS = [(0.25, 0.5), (0.3, 0.5), (0.25, 0.25), (0.15, 0.25), (0.25, 0.4), (0.15, 0.4)]
AINNOVAQ_COLUMN_WEIGHTS = [0.33, 0.24, 0.19, 0.11, 0.07, 0.06]
AINNOVAQ_BEAMS = ([0.25, 0.2, 0.15], [0.65, 0.2, 0.15])
AINNOVAQ_DOORS = [0.64, 0.74, 0.84, 0.94]


SYMBOLS_ENV = "AINNOVAQ_SYMBOLS"
EXCLUDE_ENV = "AINNOVAQ_SYMBOLS_EXCLUDE"
_library = None


def symbol_library():
    global _library
    if _library is None:
        path = os.environ.get(SYMBOLS_ENV, "")
        excluded = {p.strip() for p in os.environ.get(EXCLUDE_ENV, "").split(",") if p.strip()}
        _library = {}
        if path and os.path.exists(path):
            with open(path, encoding="utf-8") as fh:
                for symbol in json.load(fh)["symbols"]:
                    if symbol["project"] not in excluded:
                        _library.setdefault(symbol["elementClass"], []).append(symbol)
    return _library


def draw_library_symbol(b, symbol, r):
    mx = -1.0 if r.random() < 0.25 else 1.0
    for e in symbol["entities"]:
        t = e["type"]
        if t == "LINE":
            b.add_line((e["a"][0] * mx, e["a"][1]), (e["b"][0] * mx, e["b"][1]))
        elif t == "POLYLINE":
            b.add_lwpolyline([(x * mx, y) for x, y in e["points"]], close=e["closed"])
        elif t == "CIRCLE":
            b.add_circle((e["c"][0] * mx, e["c"][1]), e["r"])
        elif t == "ARC":
            a0, a1 = (e["a0"], e["a1"]) if mx > 0 else (180 - e["a1"], 180 - e["a0"])
            b.add_arc((e["c"][0] * mx, e["c"][1]), e["r"], a0, a1)
        elif t == "HATCH":
            h = b.add_hatch()
            h.paths.add_polyline_path([(x * mx, y) for x, y in e["points"]], is_closed=True)
        elif t == "TEXT":
            b.add_text(e["text"], height=e["h"], dxfattribs={"insert": (e["p"][0] * mx, e["p"][1])})


class Drawing:
    def __init__(self, seed, kind=None, layer_style=None, block_style=None, test=False, profile=None, boost=False):
        self.r = r = random.Random(seed)
        self.boost = boost
        self.seed = seed
        self.kind = kind or r.choice(SHEET_KINDS)
        self.profile = profile or ("ainnovaq" if r.random() < AINNOVAQ_SHARE else "general")
        ainnovaq = self.profile == "ainnovaq"
        styles = TEST_LAYER_STYLES if test else TRAINING_LAYER_STYLES
        no_hints = not test and layer_style is None and block_style is None and r.random() < NO_HINTS_SHARE
        self.layer_style = layer_style or ("all_zero" if no_hints else "descriptive" if ainnovaq else r.choice(styles))
        self.block_style = block_style or ("anonymous" if no_hints else r.choices(
            ["gibberish", "descriptive", "code"], [0.6, 0.25, 0.15])[0] if ainnovaq else r.choices(
            ["descriptive", "code", "anonymous", "gibberish"], [0.45, 0.2, 0.2, 0.15])[0])
        self.doc = ezdxf.new("R2018", setup=True)
        for name, pattern in NAMED_LINETYPES.items():
            self.doc.linetypes.add(name, pattern=pattern, description=name)
        self.msp = self.doc.modelspace()
        self.labels = {}
        u = r.random()
        self.s = 1.0 if ainnovaq or u < 0.75 else (100.0 if u < 0.9 else 1000.0)
        self.doc.header["$INSUNITS"] = {1.0: 6, 100.0: 5, 1000.0: 4}[self.s]
        if r.random() < 0.1:
            self.doc.header["$INSUNITS"] = 0
        u = r.random()
        self.ang = 0.0 if ainnovaq or u < 0.7 else (90.0 if u < 0.8 else r.uniform(0, 360))
        self.ox = r.choice([0.0, r.uniform(-50, 50), r.uniform(200000, 900000)])
        self.oy = r.choice([0.0, r.uniform(-50, 50), r.uniform(8000000, 8900000)])
        self._layers = {}
        self._block_defs = {}
        self._random_layers = [f"Capa{i}" for i in range(1, r.randint(3, 8))]
        self.ambiguous = r.uniform(0.02, 0.29) if ainnovaq and self.layer_style != "all_zero" else 0.0
        self._ambiguous_layers = r.sample(_AMBIGUOUS, k=r.randint(1, 3))
        self.with_texts = r.random() < (0.85 if ainnovaq else 0.7)
        self.plot_scale = 50 if ainnovaq else r.choice([50, 50, 75, 100])
        self.text_height = (r.choice([0.06, 0.08, 0.08, 0.08, 0.1, 0.12, 0.15, 0.18]) if ainnovaq else
                            r.choice([0.08, 0.12, 0.15, 0.2, 0.25])) * self.plot_scale / 50
        self.symbols = symbol_library() if r.random() < (0.6 if ainnovaq else 0.3) else {}
        self.gas = False
        self.gas_choice = None
        self.views = []
        self.entity_views = {}
        self.current_view = None
        self.in_sheet = False
        self.xref_prefix = (r.choice(_XREFS) + r.choice(["$0$", "|"])) if r.random() < 0.15 else ""
        self.lower_case_texts = r.random() < 0.15
        self.nested_blocks = r.random() < 0.15

    def T(self, p):
        a = math.radians(self.ang)
        x, y = p
        return ((x * math.cos(a) - y * math.sin(a)) * self.s + self.ox,
                (x * math.sin(a) + y * math.cos(a)) * self.s + self.oy)

    def layer(self, key):
        if key in self._layers:
            return self._layers[key]
        r, style = self.r, self.layer_style
        if style == "descriptive":
            n = r.choice(_DESCRIPTIVE.get(key, ["0"]))
            if r.random() < 0.2:
                n = n.lower()
        elif style == "aia":
            n = _AIA.get(key, "0")
        elif style == "discipline":
            n = _DISCIPLINE.get(key, r.choice(["0", "ANOTACIONES", "VARIOS"]))
        elif style == "random":
            n = r.choice(self._random_layers)
        elif style == "all_zero":
            n = "0"
        elif style == "abbreviated":
            n = _ABBREVIATED.get(key, "0")
        elif style == "colors":
            n = r.choice(_COLORS)
        else:
            n = "0"
        if self.xref_prefix and n != "0":
            n = self.xref_prefix + n
        if n not in self.doc.layers:
            weights = _AINNOVAQ_LINEWEIGHTS if self.profile == "ainnovaq" else _LINEWEIGHTS
            self.doc.layers.add(n, color=r.randint(1, 254), lineweight=r.choice(weights))
        self._layers[key] = n
        return n

    def put(self, entity, element_class):
        view = self.views[self.current_view] if self.current_view is not None else None
        measured = view is not None and view["view_type"] in PLAN_VIEW.values()
        self.labels[entity.dxf.handle] = element_class if measured or view is None else "OTHER"
        if self.current_view is not None:
            self.entity_views[entity.dxf.handle] = self.current_view
        return entity

    def begin_view(self, view_type, title=None, floor_level=None, scale=None, **extra):
        self.views.append({"view_type": view_type, "title": title, "floor_level": floor_level, "scale": scale,
                           "specialty": KIND_SPECIALTY.get(self.kind), **extra})
        previous, self.current_view = self.current_view, len(self.views) - 1
        return previous

    def end_view(self, previous):
        self.current_view = previous

    def attrs(self, key, **kw):
        d = {"layer": self.layer(key)}
        if self.ambiguous and self.r.random() < self.ambiguous:
            name = self.r.choice(self._ambiguous_layers)
            if name not in self.doc.layers:
                self.doc.layers.add(name, color=7)
            d["layer"] = name
        d.update(kw)
        return d

    def line(self, p1, p2, element_class, key, **kw):
        return self.put(self.msp.add_line(self.T(p1), self.T(p2), dxfattribs=self.attrs(key, **kw)), element_class)

    def polyline(self, pts, element_class, key, closed=True, **kw):
        return self.put(self.msp.add_lwpolyline([self.T(p) for p in pts], close=closed,
                                                dxfattribs=self.attrs(key, **kw)), element_class)

    def hatch(self, pts, element_class, key, pattern="SOLID", scale=0.05, color=None):
        kw = {} if color is None else {"color": color}
        h = self.msp.add_hatch(dxfattribs=self.attrs(key, **kw))
        h.paths.add_polyline_path([self.T(p) for p in pts], is_closed=True)
        if pattern != "SOLID":
            h.set_pattern_fill(pattern, scale=scale * self.s)
        return self.put(h, element_class)

    def arc(self, c, radius, a0, a1, element_class, key, **kw):
        return self.put(self.msp.add_arc(self.T(c), radius * self.s, a0 + self.ang, a1 + self.ang,
                                         dxfattribs=self.attrs(key, **kw)), element_class)

    def circle(self, c, radius, element_class, key, **kw):
        return self.put(self.msp.add_circle(self.T(c), radius * self.s, dxfattribs=self.attrs(key, **kw)),
                        element_class)

    def text(self, t, p, key="TEXT", h=None):
        if self.lower_case_texts:
            t = t.lower()
        e = self.msp.add_text(t, height=(h or self.text_height) * self.s, dxfattribs=self.attrs(key))
        e.set_placement(self.T(p), align=TextEntityAlignment.MIDDLE_CENTER)
        return self.put(e, "OTHER")

    def block_name(self, element_class, variant):
        r = self.r
        if self.block_style == "descriptive":
            base = r.choice(_BLOCKS.get(element_class, ["SIMBOLO"]))
        elif self.block_style == "code":
            base = f"B{r.randint(1, 999):03d}"
        elif self.block_style == "gibberish":
            base = gibberish(r)
        else:
            base = "A$C" + "".join(r.choice("0123456789ABCDEF") for _ in range(8))
        return f"{base}_{variant}" if r.random() < 0.5 else base

    def block(self, element_class, variant, draw):
        k = (element_class, variant)
        if k not in self._block_defs:
            name = self.block_name(element_class, variant)
            while name in self.doc.blocks:
                name += "_" + str(self.r.randint(0, 9))
            blk = self.doc.blocks.new(name)
            choices = self.symbols.get(element_class)
            if choices:
                draw_library_symbol(blk, choices[self.seed % len(choices)], self.r)
            else:
                draw(blk)
            if self.nested_blocks and self.r.random() < 0.5:
                wrapper = self.doc.blocks.new(name + "$W")
                wrapper.add_blockref(name, (0, 0))
                name = wrapper.name
            self._block_defs[k] = name
        return self._block_defs[k]

    def insert(self, name, p, element_class, key, scale=1.0, scale_y=None, rot=0.0):
        entity = self.msp.add_blockref(name, self.T(p), dxfattribs=self.attrs(
            key, xscale=scale * self.s, yscale=(scale_y if scale_y is not None else scale) * self.s,
            rotation=(rot + self.ang) % 360))
        return self.put(entity, element_class)


def rect(cx, cy, w, h, ang=0.0):
    a = math.radians(ang)
    ca, sa = math.cos(a), math.sin(a)
    pts = [(-w / 2, -h / 2), (w / 2, -h / 2), (w / 2, h / 2), (-w / 2, h / 2)]
    return [(cx + x * ca - y * sa, cy + x * sa + y * ca) for x, y in pts]


def segment_rect(p1, p2, t):
    dx, dy = p2[0] - p1[0], p2[1] - p1[1]
    length = math.hypot(dx, dy) or 1e-9
    nx, ny = -dy / length * t / 2, dx / length * t / 2
    return [(p1[0] + nx, p1[1] + ny), (p2[0] + nx, p2[1] + ny), (p2[0] - nx, p2[1] - ny), (p1[0] - nx, p1[1] - ny)]


def door_symbol(v):
    def d(b):
        if v == 0:
            b.add_lwpolyline([(0, 0), (0.04, 0), (0.04, 1), (0, 1)], close=True)
            b.add_arc((0, 0), 1, 0, 90)
        elif v == 1:
            b.add_line((0, 0), (0, 1))
            b.add_arc((0, 0), 1, 0, 90)
        elif v == 2:
            b.add_line((0, 0), (0, 0.5))
            b.add_arc((0, 0), 0.5, 0, 90)
            b.add_line((1, 0), (1, 0.5))
            b.add_arc((1, 0), 0.5, 90, 180)
        else:
            b.add_lwpolyline([(0, -0.02), (0.55, -0.02), (0.55, 0.02), (0, 0.02)], close=True)
            b.add_lwpolyline([(0.45, 0.03), (1, 0.03), (1, 0.07), (0.45, 0.07)], close=True)
    return d


def window_symbol(v):
    def d(b):
        b.add_line((0, -0.5), (1, -0.5))
        b.add_line((0, 0.5), (1, 0.5))
        if v == 0:
            b.add_line((0, 0), (1, 0))
        elif v == 1:
            b.add_line((0, -0.1), (1, -0.1))
            b.add_line((0, 0.1), (1, 0.1))
        else:
            b.add_line((0, -0.15), (0.55, -0.15))
            b.add_line((0.45, 0.15), (1, 0.15))
        b.add_line((0, -0.5), (0, 0.5))
        b.add_line((1, -0.5), (1, 0.5))
    return d


def outlet_symbol(v):
    def d(b):
        if v == 0:
            b.add_circle((0, 0), 0.1)
            b.add_line((-0.15, 0.04), (0.15, 0.04))
            b.add_line((-0.15, -0.04), (0.15, -0.04))
        elif v == 1:
            b.add_arc((0, 0), 0.1, 0, 180)
            b.add_line((-0.1, 0), (0.1, 0))
            b.add_line((0, 0.1), (0, 0.18))
        else:
            b.add_circle((0, 0), 0.09)
            b.add_line((-0.09, 0), (0.09, 0))
            b.add_line((0, -0.09), (0, -0.2))
            h = b.add_hatch()
            h.paths.add_polyline_path([(-0.09, 0), (0.09, 0), (0, 0.09)], is_closed=True)
    return d


def switch_symbol(v):
    def d(b):
        if v == 0:
            b.add_circle((0, 0), 0.05)
            b.add_line((0.035, 0.035), (0.18, 0.18))
            b.add_line((0.18, 0.18), (0.22, 0.14))
        elif v == 1:
            b.add_text("S", height=0.18, dxfattribs={"insert": (-0.05, -0.09)})
        else:
            b.add_circle((0, 0), 0.06)
            h = b.add_hatch()
            h.paths.add_polyline_path([(-0.04, -0.04), (0.04, -0.04), (0.04, 0.04), (-0.04, 0.04)], is_closed=True)
            b.add_line((0.04, 0.04), (0.16, 0.2))
    return d


def light_point_symbol(v):
    def d(b):
        if v == 0:
            b.add_circle((0, 0), 0.15)
            b.add_line((-0.106, -0.106), (0.106, 0.106))
            b.add_line((-0.106, 0.106), (0.106, -0.106))
        elif v == 1:
            b.add_circle((0, 0), 0.15)
            b.add_line((-0.15, 0), (0.15, 0))
            b.add_line((0, -0.15), (0, 0.15))
        elif v == 2:
            b.add_circle((0, 0), 0.12)
            h = b.add_hatch()
            h.paths.add_polyline_path([(0, 0), (0.12, 0), (0, 0.12)], is_closed=True)
        else:
            b.add_arc((0, 0), 0.12, 0, 180)
            b.add_line((-0.12, 0), (0.12, 0))
            b.add_line((-0.085, 0.085), (0.085, 0.0))
    return d


def panel_board_symbol(v):
    def d(b):
        b.add_lwpolyline([(0, 0), (0.5, 0), (0.5, 0.18), (0, 0.18)], close=True)
        h = b.add_hatch()
        pts = [(0, 0), (0.25, 0), (0.25, 0.18), (0, 0.18)] if v == 0 else [(0, 0), (0.5, 0), (0, 0.18)]
        h.paths.add_polyline_path(pts, is_closed=True)
    return d


def toilet_symbol(v):
    def d(b):
        b.add_lwpolyline([(-0.25, 0), (0.25, 0), (0.25, 0.2), (-0.25, 0.2)], close=True)
        b.add_ellipse((0, 0.45), major_axis=(0, 0.25), ratio=0.72)
        if v == 1:
            b.add_ellipse((0, 0.45), major_axis=(0, 0.18), ratio=0.65)
    return d


def sink_symbol(v):
    def d(b):
        if v == 0:
            b.add_lwpolyline([(-0.28, 0), (0.28, 0), (0.28, 0.45), (-0.28, 0.45)], close=True)
            b.add_ellipse((0, 0.22), major_axis=(0.2, 0), ratio=0.7)
            b.add_circle((0, 0.22), 0.025)
        elif v == 1:
            b.add_ellipse((0, 0.22), major_axis=(0.28, 0), ratio=0.75)
            b.add_circle((0, 0.22), 0.025)
            b.add_line((-0.05, 0.38), (0.05, 0.38))
        else:
            b.add_lwpolyline([(-0.5, 0), (0.5, 0), (0.5, 0.55), (-0.5, 0.55)], close=True)
            b.add_lwpolyline([(-0.42, 0.08), (0.05, 0.08), (0.05, 0.47), (-0.42, 0.47)], close=True)
            b.add_circle((-0.18, 0.27), 0.025)
    return d


def shower_symbol(v):
    def d(b):
        b.add_lwpolyline([(0, 0), (0.8, 0), (0.8, 0.8), (0, 0.8)], close=True)
        if v == 0:
            b.add_line((0, 0), (0.8, 0.8))
            b.add_line((0, 0.8), (0.8, 0))
        b.add_circle((0.4, 0.4), 0.04)
    return d


def floor_drain_symbol(v):
    def d(b):
        b.add_circle((0, 0), 0.075)
        if v == 0:
            b.add_line((-0.075, 0), (0.075, 0))
            b.add_line((0, -0.075), (0, 0.075))
        else:
            b.add_circle((0, 0), 0.05)
            h = b.add_hatch()
            h.paths.add_polyline_path(rect(0, 0, 0.03, 0.03), is_closed=True)
    return d


def cleanout_box_symbol(v):
    def d(b):
        b.add_lwpolyline(rect(0, 0, 0.3, 0.6), close=True)
        b.add_line((-0.15, -0.3), (0.15, 0.3))
        b.add_line((-0.15, 0.3), (0.15, -0.3))
        if v == 1:
            b.add_lwpolyline(rect(0, 0, 0.4, 0.7), close=True)
    return d


def threaded_cleanout_symbol(v):
    def d(b):
        b.add_circle((0, 0), 0.06)
        if v == 0:
            h = b.add_hatch()
            h.paths.add_polyline_path([(-0.06, 0), (0.06, 0), (0, 0.06)], is_closed=True)
        else:
            b.add_lwpolyline(rect(0, 0, 0.08, 0.08), close=True)
    return d


def valve_symbol(v):
    def d(b):
        b.add_lwpolyline([(-0.1, -0.06), (0.1, 0.06), (0.1, -0.06), (-0.1, 0.06)], close=True)
        if v == 1:
            b.add_line((0, 0), (0, 0.12))
            b.add_line((-0.04, 0.12), (0.04, 0.12))
    return d


def water_heater_symbol(v):
    def d(b):
        if v == 0:
            b.add_circle((0, 0), 0.25)
            b.add_line((-0.25, 0), (0.25, 0))
        else:
            b.add_lwpolyline(rect(0, 0, 0.5, 0.5), close=True)
            b.add_circle((0, 0), 0.18)
        b.add_text("T", height=0.12, dxfattribs={"insert": (-0.04, 0.05)})
    return d


def bidet_symbol(v):
    def d(b):
        b.add_ellipse((0, 0.3), major_axis=(0, 0.28), ratio=0.6)
        b.add_circle((0, 0.3), 0.025)
        if v == 1:
            b.add_line((-0.1, 0.05), (0.1, 0.05))
    return d


def urinal_symbol(v):
    def d(b):
        b.add_lwpolyline([(-0.2, 0), (0.2, 0), (0.2, 0.08), (-0.2, 0.08)], close=True)
        if v:
            b.add_arc((0, 0.08), 0.2, 0, 180)
        else:
            b.add_ellipse((0, 0.25), major_axis=(0, 0.17), ratio=0.9)
    return d


def kitchen_sink_symbol(v):
    def d(b):
        if v == 0:
            b.add_lwpolyline([(-0.5, 0), (0.5, 0), (0.5, 0.55), (-0.5, 0.55)], close=True)
            b.add_lwpolyline([(-0.42, 0.08), (0.05, 0.08), (0.05, 0.47), (-0.42, 0.47)], close=True)
            b.add_circle((-0.18, 0.27), 0.025)
        elif v == 1:
            b.add_lwpolyline([(-0.6, 0), (0.6, 0), (0.6, 0.55), (-0.6, 0.55)], close=True)
            for x0 in (-0.52, 0.04):
                b.add_lwpolyline([(x0, 0.08), (x0 + 0.48, 0.08), (x0 + 0.48, 0.47), (x0, 0.47)], close=True)
        else:
            b.add_lwpolyline([(-0.35, 0), (0.35, 0), (0.35, 0.6), (-0.35, 0.6)], close=True)
            for k in range(4):
                b.add_line((-0.3, 0.35 + 0.05 * k), (0.3, 0.35 + 0.05 * k))
            b.add_circle((0, 0.15), 0.025)
    return d


def special_outlet_symbol(v):
    def d(b):
        if v == 0:
            b.add_lwpolyline([(-0.12, -0.08), (0.12, -0.08), (0, 0.13)], close=True)
        elif v == 1:
            b.add_lwpolyline(rect(0, 0, 0.2, 0.2), close=True)
            h = b.add_hatch()
            h.paths.add_polyline_path([(-0.1, -0.1), (0.1, -0.1), (0.1, 0.1)], is_closed=True)
        else:
            b.add_circle((0, 0), 0.12)
            b.add_text("C", height=0.1, dxfattribs={"insert": (-0.03, -0.05)})
    return d


def communications_symbol(v):
    def d(b):
        if v == 0:
            b.add_lwpolyline(rect(0, 0, 0.22, 0.22), close=True)
            b.add_lwpolyline([(-0.08, -0.06), (0.08, -0.06), (0, 0.08)], close=True)
        elif v == 1:
            b.add_lwpolyline([(-0.11, -0.09), (0.11, -0.09), (0, 0.11)], close=True)
            h = b.add_hatch()
            h.paths.add_polyline_path([(-0.11, -0.09), (0.11, -0.09), (0, 0.11)], is_closed=True)
        elif v == 2:
            b.add_circle((0, 0), 0.1)
            b.add_lwpolyline(rect(0, 0, 0.14, 0.04), close=True)
        else:
            b.add_lwpolyline(rect(0, 0, 0.18, 0.26), close=True)
            b.add_circle((0, 0.04), 0.05)
    return d


def doorbell_symbol(v):
    def d(b):
        b.add_arc((0, 0), 0.1, 0, 180)
        b.add_line((-0.1, 0), (0.1, 0))
        if v == 1:
            b.add_line((0, 0), (0, -0.08))
            b.add_circle((0, -0.1), 0.02)
    return d


def grounding_symbol(v):
    def d(b):
        b.add_circle((0, 0), 0.2)
        for k, w in enumerate((0.16, 0.1, 0.04)):
            b.add_line((-w, -0.04 * k), (w, -0.04 * k))
        if v == 1:
            b.add_line((0, 0), (0, 0.2))
    return d


def gas_point_symbol(v):
    def d(b):
        if v == 0:
            b.add_circle((0, 0), 0.08)
            b.add_text("G", height=0.09, dxfattribs={"insert": (-0.03, -0.045)})
        else:
            b.add_lwpolyline(rect(0, 0, 0.16, 0.16), close=True)
            b.add_line((-0.08, -0.08), (0.08, 0.08))
    return d


def furniture_symbol(v):
    def d(b):
        if v == 0:
            b.add_lwpolyline([(0, 0), (1.4, 0), (1.4, 1.9), (0, 1.9)], close=True)
            b.add_lwpolyline([(0.1, 1.5), (0.65, 1.5), (0.65, 1.8), (0.1, 1.8)], close=True)
            b.add_lwpolyline([(0.75, 1.5), (1.3, 1.5), (1.3, 1.8), (0.75, 1.8)], close=True)
        elif v == 1:
            b.add_lwpolyline([(0, 0), (1.2, 0), (1.2, 0.8), (0, 0.8)], close=True)
            for x in (0.3, 0.9):
                b.add_lwpolyline([(x - 0.2, -0.5), (x + 0.2, -0.5), (x + 0.2, -0.1), (x - 0.2, -0.1)], close=True)
                b.add_lwpolyline([(x - 0.2, 0.9), (x + 0.2, 0.9), (x + 0.2, 1.3), (x - 0.2, 1.3)], close=True)
        elif v == 2:
            b.add_lwpolyline([(0, 0), (2, 0), (2, 0.85), (0, 0.85)], close=True)
            b.add_lwpolyline([(0.15, 0.15), (1.85, 0.15), (1.85, 0.65), (0.15, 0.65)], close=True)
        elif v == 3:
            b.add_circle((0, 0), 0.5)
            for k in range(4):
                a = k * math.pi / 2
                b.add_circle((0.75 * math.cos(a), 0.75 * math.sin(a)), 0.2)
        else:
            b.add_lwpolyline([(0, 0), (0.6, 0), (0.6, 0.6), (0, 0.6)], close=True)
            for x in (0.17, 0.43):
                for y in (0.17, 0.43):
                    b.add_circle((x, y), 0.09)
    return d


class Building:
    def __init__(self, r, profile="general", boost=False):
        self.r = r
        self.profile = profile
        ainnovaq = profile == "ainnovaq"
        self.xs = [0.0]
        W = r.uniform(6, 12) if ainnovaq else r.uniform(7, 20)
        while self.xs[-1] < W:
            self.xs.append(round(self.xs[-1] + r.uniform(2.8, 6.0), 2))
        self.ys = [0.0]
        D = r.uniform(12, 25) if ainnovaq else r.uniform(8, 26)
        while self.ys[-1] < D:
            self.ys.append(round(self.ys[-1] + r.uniform(2.8, 6.0), 2))
        self.W, self.D = self.xs[-1], self.ys[-1]
        sizes = AINNOVAQ_COLUMNS if ainnovaq else [(0.25, 0.25), (0.25, 0.4), (0.25, 0.5), (0.3, 0.3), (0.3, 0.5),
                                                   (0.3, 0.6), (0.4, 0.4), (0.25, 0.6)]
        self.columns = {}
        self.shear_walls = []
        nx, ny = len(self.xs), len(self.ys)
        edges = [(i, j) for i in range(nx) for j in range(ny) if i in (0, nx - 1) or j in (0, ny - 1)]
        shear_wall_at = set(r.sample(edges, k=min(len(edges), r.randint(2, 4) if boost else r.randint(0, 1) if ainnovaq else r.randint(0, 4))))
        for i, x in enumerate(self.xs):
            for j, y in enumerate(self.ys):
                interior = 0 < i < nx - 1 and 0 < j < ny - 1
                if interior and r.random() < 0.15:
                    continue
                if (i, j) in shear_wall_at:
                    L = r.uniform(1.2, 1.8) if ainnovaq else r.uniform(1.0, 2.6)
                    t = 0.3 if ainnovaq else r.choice([0.2, 0.25, 0.3])
                    if j in (0, ny - 1) and not (i in (0, nx - 1) and r.random() < 0.5):
                        cx = min(max(x, L / 2), self.W - L / 2)
                        poly = rect(cx, y, L, t)
                        self.columns[(i, j)] = (cx, y, L, t)
                    else:
                        cy = min(max(y, L / 2), self.D - L / 2)
                        poly = rect(x, cy, t, L)
                        self.columns[(i, j)] = (x, cy, t, L)
                    if r.random() < 0.25 and i in (0, nx - 1) and j in (0, ny - 1):
                        L2 = r.uniform(0.8, 1.6)
                        sx = 1 if i == 0 else -1
                        sy = 1 if j == 0 else -1
                        poly = [(x - sx * t / 2, y - sy * t / 2), (x + sx * L, y - sy * t / 2),
                                (x + sx * L, y + sy * t / 2), (x + sx * t / 2, y + sy * t / 2),
                                (x + sx * t / 2, y + sy * L2), (x - sx * t / 2, y + sy * L2)]
                        self.columns[(i, j)] = (x + sx * L / 2, y + sy * L2 / 2, max(L, t), max(L2, t))
                    self.shear_walls.append(((i, j), poly))
                else:
                    w, h = r.choices(sizes, AINNOVAQ_COLUMN_WEIGHTS)[0] if ainnovaq else r.choice(sizes)
                    if r.random() < 0.5:
                        w, h = h, w
                    self.columns[(i, j)] = (x, y, w, h)
        self.shear_wall_ids = {k for k, _ in self.shear_walls}
        self.walls = []
        for j, y in enumerate(self.ys):
            ext = j in (0, ny - 1)
            if not ext and r.random() < 0.45:
                continue
            for i in range(nx - 1):
                a, b = self.columns.get((i, j)), self.columns.get((i + 1, j))
                x0 = (a[0] + a[2] / 2) if a else self.xs[i]
                x1 = (b[0] - b[2] / 2) if b else self.xs[i + 1]
                if x1 - x0 > 0.3:
                    self.walls.append(((x0, y), (x1, y), self.wall_thickness(ext),
                                       ext))
        for i, x in enumerate(self.xs):
            ext = i in (0, nx - 1)
            if not ext and r.random() < 0.45:
                continue
            for j in range(ny - 1):
                a, b = self.columns.get((i, j)), self.columns.get((i, j + 1))
                y0 = (a[1] + a[3] / 2) if a else self.ys[j]
                y1 = (b[1] - b[3] / 2) if b else self.ys[j + 1]
                if y1 - y0 > 0.3:
                    self.walls.append(((x, y0), (x, y1), self.wall_thickness(ext),
                                       ext))
        for _ in range(r.randint(0, 4)):
            i = r.randrange(nx - 1)
            j = r.randrange(ny - 1)
            if r.random() < 0.5:
                y = r.uniform(self.ys[j] + 1.0, self.ys[j + 1] - 1.0)
                if self.ys[j + 1] - self.ys[j] > 2.2:
                    self.walls.append(((self.xs[i] + 0.15, y), (self.xs[i + 1] - 0.15, y), 0.1, False))
            else:
                x = r.uniform(self.xs[i] + 1.0, self.xs[i + 1] - 1.0)
                if self.xs[i + 1] - self.xs[i] > 2.2:
                    self.walls.append(((x, self.ys[j] + 0.15), (x, self.ys[j + 1] - 0.15), 0.1, False))
        self.railings = []
        if chance(r, 0.5 if ainnovaq else 0.25, boost):
            y = self.ys[-1] + r.uniform(0.6, 1.2)
            x0 = r.uniform(0, self.W / 3)
            self.railings.append(((x0, y), (r.uniform(2 * self.W / 3, self.W), y)))
            if boost:
                self.railings.append(((self.W + 0.8, self.ys[1]), (self.W + 0.8, self.ys[-2])))
                self.railings.append(((r.uniform(0, self.W / 3), -0.9), (r.uniform(2 * self.W / 3, self.W), -0.9)))
        self.bays = [(self.xs[i], self.ys[j], self.xs[i + 1], self.ys[j + 1])
                     for i in range(nx - 1) for j in range(ny - 1)]
        self.bathrooms = r.sample(self.bays, k=min(len(self.bays), r.randint(1, 3)))
        others = [b for b in self.bays if b not in self.bathrooms]
        self.kitchen = r.choice(others) if others else None
        self.stair_bay = r.choice(others) if others and chance(r, 0.6 if ainnovaq else 0.35, boost) else None

    def wall_thickness(self, exterior):
        r = self.r
        if self.profile == "ainnovaq":
            return r.choices([0.15, 0.25, 0.10, 0.20], [0.5, 0.3, 0.05, 0.15] if exterior else [0.7, 0.05, 0.2, 0.05])[0]
        return r.choice([0.25, 0.15]) if exterior else r.choice([0.15, 0.15, 0.1])


def split_wall(r, wall, wants_openings=True, profile="general"):
    p1, p2, t, ext = wall
    L = math.hypot(p2[0] - p1[0], p2[1] - p1[1])
    ux, uy = (p2[0] - p1[0]) / L, (p2[1] - p1[1]) / L
    openings, cuts, pos = [], [], 0.25
    while wants_openings and L - pos > 1.6 and r.random() < 0.55:
        kind = "WINDOW" if (ext and r.random() < 0.75) or (not ext and r.random() < 0.08) else "DOOR"
        doors = AINNOVAQ_DOORS if profile == "ainnovaq" else [0.7, 0.8, 0.9, 1.0, 1.6]
        width = r.uniform(1.0, 2.4) if kind == "WINDOW" else r.choice(doors)
        start = pos + r.uniform(0.1, max(0.11, L - pos - width - 0.25))
        if start + width > L - 0.2:
            break
        cuts.append((start, start + width))
        openings.append((kind, start, width))
        pos = start + width + 0.3
    stretches, a = [], 0.0
    for c0, c1 in cuts:
        if c0 - a > 0.05:
            stretches.append((a, c0))
        a = c1
    if L - a > 0.05:
        stretches.append((a, L))
    P = lambda d: (p1[0] + ux * d, p1[1] + uy * d)
    return ([(P(a), P(b), t) for a, b in stretches],
            [(kind, P(i), P(i + w), w, t, (ux, uy)) for kind, i, w in openings])


def draw_walls(dw, bld, stretches, gray=False):
    r = dw.r
    mode = r.choices(["lines", "closed_polyline", "open_polyline"], [0.55, 0.3, 0.15])[0]
    kw = {"color": r.choice([8, 9, 253])} if gray else {}
    for p1, p2, t in stretches:
        q = segment_rect(p1, p2, t)
        if mode == "closed_polyline":
            dw.polyline(q, "WALL", "WALL", **kw)
        elif mode == "lines":
            dw.line(q[0], q[1], "WALL", "WALL", **kw)
            dw.line(q[3], q[2], "WALL", "WALL", **kw)
            if r.random() < 0.8:
                dw.line(q[0], q[3], "WALL", "WALL", **kw)
                dw.line(q[1], q[2], "WALL", "WALL", **kw)
        else:
            dw.polyline([q[0], q[1]], "WALL", "WALL", closed=False, **kw)
            dw.polyline([q[3], q[2]], "WALL", "WALL", closed=False, **kw)
    if not gray and r.random() < 0.15:
        for p1, p2, t in stretches[: len(stretches) // 2]:
            dw.hatch(segment_rect(p1, p2, t), "WALL", "WALL", pattern=r.choice(["ANSI31", "AR-BRSTD", "ANSI32"]),
                     scale=0.02)
    if r.random() < 0.35:
        draw_wall_layer_negatives(dw, stretches)


def draw_wall_layer_negatives(dw, stretches):
    r = dw.r
    long_ones = [s for s in stretches if math.dist(s[0], s[1]) > 1.5]
    for p1, p2, t in r.sample(long_ones, min(len(long_ones), r.randint(1, 3))):
        ux, uy = (p2[0] - p1[0]), (p2[1] - p1[1])
        n = math.hypot(ux, uy)
        ux, uy = ux / n, uy / n
        side = r.choice([-1, 1])
        depth = r.uniform(0.8, 3.0)
        a = r.uniform(0, 0.3) * n
        b = r.uniform(0.6, 1.0) * n
        P = lambda d, h: (p1[0] + ux * d - side * uy * h, p1[1] + uy * d + side * ux * h)
        if r.random() < 0.6:
            pts = [P(a, t / 2), P(b, t / 2), P(r.choice([a, b, (a + b) / 2]), t / 2 + depth)]
        else:
            pts = [P(a, t / 2), P(b, t / 2), P(b - r.uniform(0, 0.4) * (b - a), t / 2 + depth * r.uniform(0.4, 1)),
                   P(a + r.uniform(0.2, 0.6) * (b - a), t / 2 + depth), P(a, t / 2 + depth * r.uniform(0.3, 0.9))]
        if r.random() < 0.5:
            dw.hatch(pts, "OTHER", "WALL", pattern=r.choice(["SOLID", "ANSI31", "AR-BRSTD"]), scale=0.02)
        else:
            dw.polyline(pts, "OTHER", "WALL")


def draw_columns(dw, bld, fill_mode=None, gray=False, block_prob=0.15):
    r = dw.r
    fill_mode = fill_mode or r.choices(["SOLID", "ANSI31", "NONE"], [0.65, 0.2, 0.15])[0]
    col = {"color": r.choice([8, 9, 252])} if gray else {}
    as_block = r.random() < block_prob
    for k, (cx, cy, w, h) in bld.columns.items():
        if k in bld.shear_wall_ids:
            continue
        if as_block:
            name = dw.block("COLUMN", f"{w}x{h}", lambda b, w=w, h=h: (
                b.add_lwpolyline(rect(0, 0, w, h), close=True),
                b.add_hatch().paths.add_polyline_path(rect(0, 0, w, h), is_closed=True)))
            dw.insert(name, (cx, cy), "COLUMN", "COLUMN")
            continue
        pts = rect(cx, cy, w, h)
        dw.polyline(pts, "COLUMN", "COLUMN", **col)
        if fill_mode != "NONE":
            dw.hatch(pts, "COLUMN", "HATCH" if r.random() < 0.3 else "COLUMN", pattern=fill_mode,
                     color=col.get("color"))
    for k, poly in bld.shear_walls:
        dw.polyline(poly, "SHEAR_WALL", "SHEAR_WALL" if dw.r.random() < 0.7 else "COLUMN", **col)
        if fill_mode != "NONE":
            dw.hatch(poly, "SHEAR_WALL", "SHEAR_WALL", pattern=fill_mode, color=col.get("color"))


def draw_openings(dw, openings, gray=False, explode_prob=0.25):
    r = dw.r
    door_variant = r.randrange(4)
    window_variant = r.randrange(3)
    explode = r.random() < explode_prob
    kw = {"color": 8} if gray else {}
    for kind, a, b, width, t, (ux, uy) in openings:
        rot = math.degrees(math.atan2(uy, ux))
        if kind == "DOOR":
            side = r.choice([1, -1])
            if explode:
                nx, ny = -uy * side, ux * side
                dw.line(a, (a[0] + nx * width, a[1] + ny * width), "DOOR", "DOOR", **kw)
                a0 = math.degrees(math.atan2(uy, ux))
                a1 = math.degrees(math.atan2(ny, nx))
                if side == 1:
                    dw.arc(a, width, a0, a1, "DOOR", "DOOR", **kw)
                else:
                    dw.arc(a, width, a1, a0, "DOOR", "DOOR", **kw)
            else:
                name = dw.block("DOOR", door_variant, door_symbol(door_variant))
                dw.insert(name, a, "DOOR", "DOOR", scale=width, scale_y=width * side, rot=rot)
        else:
            name = dw.block("WINDOW", window_variant, window_symbol(window_variant))
            dw.insert(name, a, "WINDOW", "WINDOW", scale=width, scale_y=t, rot=rot)


def draw_grid(dw, bld):
    r = dw.r
    if r.random() < 0.2:
        return
    ext = r.uniform(1.0, 2.0)
    rad = r.choice([0.25, 0.3, 0.4])
    for k, x in enumerate(bld.xs):
        dw.line((x, -ext), (x, bld.D + ext), "OTHER", "GRID", linetype=r.choice(["CENTER", "DASHDOT", "CENTER2"]))
        dw.circle((x, -ext - rad), rad, "OTHER", "GRID")
        dw.text(str(k + 1), (x, -ext - rad), "GRID", h=rad)
    for k, y in enumerate(bld.ys):
        dw.line((-ext, y), (bld.W + ext, y), "OTHER", "GRID", linetype=r.choice(["CENTER", "DASHDOT"]))
        dw.circle((-ext - rad, y), rad, "OTHER", "GRID")
        dw.text("ABCDEFGHIJKLMNOP"[k % 16], (-ext - rad, y), "GRID", h=rad)


def draw_dimensions(dw, bld):
    r = dw.r
    if r.random() < 0.25:
        return
    off = r.uniform(2.5, 3.5)
    real = r.random() < 0.5
    for i in range(len(bld.xs) - 1):
        a, b = (bld.xs[i], -off), (bld.xs[i + 1], -off)
        if real:
            try:
                d = dw.msp.add_linear_dim(base=dw.T((a[0], -off)), p1=dw.T((a[0], 0)), p2=dw.T((b[0], 0)),
                                          angle=dw.ang, dxfattribs={"layer": dw.layer("DIMENSIONS")})
                d.render()
                dw.put(d.dimension, "OTHER")
            except Exception:
                real = False
        if not real:
            dw.line(a, b, "OTHER", "DIMENSIONS")
            dw.line((a[0], -off - 0.1), (a[0], -off + 0.1), "OTHER", "DIMENSIONS")
            dw.text(f"{b[0]-a[0]:.2f}", ((a[0] + b[0]) / 2, -off + 0.15), "DIMENSIONS")


def draw_title_block(dw, bld):
    r = dw.r
    if dw.in_sheet or r.random() < 0.4:
        return
    x0, y0 = -6, -8
    x1, y1 = bld.W + 14, bld.D + 6
    dw.polyline([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], "OTHER", "TITLE_BLOCK")
    dw.polyline([(x1 - 7, y0), (x1, y0), (x1, y0 + 3.5), (x1 - 7, y0 + 3.5)], "OTHER", "TITLE_BLOCK")
    for k in range(1, 4):
        dw.line((x1 - 7, y0 + k * 0.875), (x1, y0 + k * 0.875), "OTHER", "TITLE_BLOCK")
    if dw.with_texts:
        titles = {"ARCH": ["PLANTA DE DISTRIBUCION", "ARQUITECTURA - PRIMER PISO", "PLANTA PRIMER NIVEL"],
                  "STRUCT_FORMWORK": ["ENCOFRADO DE TECHO", "ESTRUCTURAS - ALIGERADO", "PLANTA DE ENCOFRADO"],
                  "STRUCT_FOUNDATION": ["CIMENTACION", "PLANTA DE CIMENTACION", "ESTRUCTURAS - CIMENTACION"],
                  "ELEC": ["INSTALACIONES ELECTRICAS", "ALUMBRADO Y TOMACORRIENTES", "IIEE - PRIMER PISO"],
                  "PLUMB": ["INSTALACIONES SANITARIAS", "AGUA Y DESAGUE", "IISS - RED DE AGUA FRIA Y DESAGUE"]}
        dw.text(r.choice(titles[dw.kind]), (x1 - 3.5, y0 + 2.6), "TITLE_BLOCK", h=0.3)
        dw.text("ESC. 1/50", (x1 - 3.5, y0 + 1.7), "TITLE_BLOCK", h=0.2)
        generic = r.choice(range(5)) == 4
        code = "01" if generic else {"ARCH": "A-01", "STRUCT_FORMWORK": "E-02", "STRUCT_FOUNDATION": "E-01",
                                     "ELEC": "IG-01" if dw.gas else "IE-01", "PLUMB": "IS-01"}[dw.kind]
        dw.text("LAMINA " + code, (x1 - 3.5, y0 + 0.8), "TITLE_BLOCK",
                h=0.2)


def draw_legend(dw, bld, items):
    previous = dw.begin_view("SCHEDULE_LEGEND", "LEYENDA")
    x0, y0 = bld.W + 4, bld.D - 1
    dw.polyline([(x0 - 0.5, y0 + 0.8), (x0 + 6, y0 + 0.8), (x0 + 6, y0 - 0.8 * len(items) - 0.5),
                 (x0 - 0.5, y0 - 0.8 * len(items) - 0.5)], "OTHER", "LEGEND")
    dw.text("LEYENDA", (x0 + 2.5, y0 + 0.4), "LEGEND")
    for k, (kind, data, name) in enumerate(items):
        y = y0 - 0.8 * k
        if kind == "block":
            block_name, scale = data
            dw.insert(block_name, (x0 + 0.3, y), "OTHER", "LEGEND", scale=scale)
        else:
            dw.line((x0, y), (x0 + 1.0, y), "OTHER", "LEGEND", **data)
        dw.text(name, (x0 + 3.2, y), "LEGEND", h=0.15)
    dw.end_view(previous)


def draw_floor(dw, bay, room=None):
    r = dw.r
    x0, y0, x1, y1 = bay
    inset = r.choice([0.0, 0.05, 0.1])
    pts = [(x0 + inset, y0 + inset), (x1 - inset, y0 + inset), (x1 - inset, y1 - inset), (x0 + inset, y1 - inset)]
    if r.random() < 0.3:
        dw.polyline(pts, "FLOOR", "HATCH")
    dw.hatch(pts, "FLOOR", "HATCH", pattern=r.choice(FLOOR_PATTERNS), scale=r.choice([0.1, 0.2, 0.4]))
    if dw.with_texts:
        level = r.choice(["N.P.T. +0.15", "NPT +0.15", "N.P.T. ±0.00", "NPT +0.30", "N.F.P. +0.10"])
        dw.text(level, (x0 + 0.9, y1 - 0.5), h=0.12)
        if r.random() < 0.5:
            finish = r.choice(["PISO CERAMICO 40x40", "PORCELANATO 60x60", "CONTRAPISO e=0.04", "LOSETA"])
            dw.text(finish if room is None else f"{room}: {finish}", (x0 + 1.2, y1 - 0.8), h=0.1)


def draw_roof_cover(dw, bay):
    r = dw.r
    x0, y0, x1, y1 = bay
    inset = r.choice([0.0, 0.1, 0.15])
    pts = [(x0 + inset, y0 + inset), (x1 - inset, y0 + inset), (x1 - inset, y1 - inset), (x0 + inset, y1 - inset)]
    if r.random() < 0.4:
        dw.polyline(pts, "ROOF_COVER", "HATCH")
    dw.hatch(pts, "ROOF_COVER", "HATCH", pattern=r.choice(["ANSI31", "ANSI32", "LINE", "AR-RROOF"]),
             scale=r.choice([0.2, 0.4, 0.8]))
    if dw.with_texts:
        dw.text(r.choice(["COBERTURA LIGERA DE POLICARBONATO", "PLANCHA DE ETERNIT TRANSPARENTE",
                          "COBERTURA DE CALAMINA", "TECHO LIVIANO", "COBERTURA DE TEJA ANDINA"]),
                ((x0 + x1) / 2, (y0 + y1) / 2), h=0.12)


def draw_noise(dw, bld):
    r = dw.r
    if r.random() < 0.3:
        layer = "Defpoints"
        if layer not in dw.doc.layers:
            dw.doc.layers.add(layer, color=7)
        for _ in range(r.randint(1, 6)):
            x, y = r.uniform(0, bld.W), r.uniform(0, bld.D)
            dw.put(dw.msp.add_line(dw.T((x, y)), dw.T((x + r.uniform(0.2, 2), y)), dxfattribs={"layer": layer}),
                   "OTHER")
    if r.random() < 0.2:
        for _ in range(r.randint(1, 4)):
            x, y = r.uniform(0, bld.W), r.uniform(0, bld.D)
            dw.put(dw.msp.add_line(dw.T((x, y)), dw.T((x, y + r.uniform(0.3, 1.5))), dxfattribs={"layer": "0"}),
                   "OTHER")


def bathroom_fixtures(dw, bld, bay, sink_variant, toilet_variant, shower_variant, drain=True):
    r = dw.r
    x0, y0, x1, y1 = bay
    e = r.uniform(0.9, 1.3)
    points = {"TOILET": (x0 + 0.6, y0 + 0.2), "SINK": (x0 + 1.5, y0 + 0.2), "SHOWER": (x1 - 0.6, y1 - 0.6)}
    dw.insert(dw.block("TOILET", toilet_variant, toilet_symbol(toilet_variant)), points["TOILET"], "TOILET", "TOILET",
              scale=e)
    dw.insert(dw.block("SINK", sink_variant, sink_symbol(sink_variant)), points["SINK"], "SINK", "SINK", scale=e)
    if r.random() < 0.85:
        dw.insert(dw.block("SHOWER", shower_variant, shower_symbol(shower_variant)), (x1 - 1.0, y1 - 1.0), "SHOWER",
                  "SHOWER")
    if chance(r, 0.2, dw.boost) and (x1 - x0 > 2.6 or dw.boost):
        points["BIDET"] = (x0 + 2.3, y0 + 0.2)
        v = r.randrange(2)
        dw.insert(dw.block("BIDET", v, bidet_symbol(v)), points["BIDET"], "BIDET", "BIDET", scale=e)
    if chance(r, 0.06, dw.boost) and "BIDET" not in points or dw.boost:
        points["URINAL"] = (x0 + 0.2, y0 + 1.4)
        v = r.randrange(2)
        dw.insert(dw.block("URINAL", v, urinal_symbol(v)), points["URINAL"], "URINAL", "URINAL", rot=270)
    if drain:
        points["FLOOR_DRAIN"] = ((x0 + x1) / 2, (y0 + y1) / 2)
        v = 1 if bld.profile == "ainnovaq" else r.randrange(2)
        dw.insert(dw.block("FLOOR_DRAIN", v, floor_drain_symbol(v)), points["FLOOR_DRAIN"], "FLOOR_DRAIN",
                  "FLOOR_DRAIN")
    return points


def kitchen_fixtures(dw, bld):
    r = dw.r
    if bld.kitchen is None:
        return []
    x0, y0, x1, y1 = bld.kitchen
    points = [(x1 - 1.0, y0 + 0.2)]
    v = r.randrange(2)
    dw.insert(dw.block("KITCHEN_SINK", v, kitchen_sink_symbol(v)), points[0], "KITCHEN_SINK", "KITCHEN_SINK")
    if r.random() < 0.5:
        points.append((x0 + 0.6, y1 - 0.8))
        dw.insert(dw.block("KITCHEN_SINK", 2, kitchen_sink_symbol(2)), points[1], "KITCHEN_SINK", "KITCHEN_SINK",
                  rot=180)
    return points


def draw_stairs(dw, bld, element_class="STAIRS"):
    r = dw.r
    if bld.stair_bay is None:
        return
    x0, y0, x1, y1 = bld.stair_bay
    width = min(r.choice([0.9, 1.0, 1.1, 1.2]), (x1 - x0 - 0.3) / 2)
    run = min(r.uniform(2.2, 3.0), y1 - y0 - 1.2)
    if width < 0.7 or run < 1.5:
        return
    ax, ay = x0 + 0.15, y0 + 0.15
    dw.polyline([(ax, ay), (ax + 2 * width + 0.1, ay), (ax + 2 * width + 0.1, ay + run + width),
                 (ax, ay + run + width)], element_class, "STAIRS")
    tread = r.choice([0.25, 0.25, 0.27, 0.3])
    for k in range(1, int(run / tread)):
        y = ay + k * tread
        dw.line((ax, y), (ax + width, y), element_class, "STAIRS")
        dw.line((ax + width + 0.1, y), (ax + 2 * width + 0.1, y), element_class, "STAIRS")
    dw.line((ax + width, ay), (ax + width, ay + run), element_class, "STAIRS")
    dw.line((ax + width + 0.1, ay), (ax + width + 0.1, ay + run), element_class, "STAIRS")
    dw.polyline([(ax + width / 2, ay + 0.2), (ax + width / 2, ay + run + width / 2),
                 (ax + 1.5 * width + 0.1, ay + run + width / 2), (ax + 1.5 * width + 0.1, ay + 0.6)], "OTHER", "TEXT",
                closed=False)
    if dw.with_texts:
        dw.text(r.choice(["SUBE", "S", "BAJA"]), (ax + width / 2, ay - 0.15), h=dw.text_height)


def draw_railings(dw, bld):
    r = dw.r
    for p1, p2 in bld.railings:
        if r.random() < 0.6:
            q = segment_rect(p1, p2, r.choice([0.05, 0.08, 0.1]))
            dw.line(q[0], q[1], "RAILING", "RAILING")
            dw.line(q[3], q[2], "RAILING", "RAILING")
        else:
            dw.line(p1, p2, "RAILING", "RAILING")
        dw.line((p1[0], p1[1] + 0.1), (p2[0], p2[1] + 0.1), "OTHER", "HATCH")


def draw_overlaps(dw, bld):
    r = dw.r
    if r.random() > 0.5:
        return
    for _ in range(r.randint(2, 8)):
        x, y = r.uniform(0, bld.W), r.choice(bld.ys) + r.uniform(-0.1, 0.1)
        if dw.with_texts:
            dw.text(r.choice(["V-101 (0.25x0.50)", "h=2.10", "NPT +0.15", "e=0.15", "M-1", "VER DETALLE"]), (x, y),
                    h=dw.text_height)
        if r.random() < 0.4:
            dw.line((x - 0.8, y), (x + 0.8, y), "OTHER", "DIMENSIONS")


def sheet_arch(dw, bld):
    r = dw.r
    stretches, openings = [], []
    for wall in bld.walls:
        s, o = split_wall(r, wall, profile=bld.profile)
        stretches += s
        openings += o
    draw_walls(dw, bld, stretches)
    draw_columns(dw, bld)
    draw_openings(dw, openings)
    vt, vs, vh = r.randrange(2), r.randrange(2), r.randrange(2)
    for (x0, y0, x1, y1) in bld.bays:
        if (x0, y0, x1, y1) in bld.bathrooms:
            bathroom_fixtures(dw, bld, (x0, y0, x1, y1), vs, vt, vh, drain=r.random() < 0.5)
            if r.random() < 0.5:
                draw_floor(dw, (x0, y0, x1, y1), "BAÑO")
        elif (x0, y0, x1, y1) != bld.stair_bay:
            if r.random() < 0.7:
                v = r.randrange(5)
                cx, cy = (x0 + x1) / 2 + r.uniform(-0.5, 0.5), (y0 + y1) / 2 + r.uniform(-0.5, 0.5)
                dw.insert(dw.block("FURNITURE", v, furniture_symbol(v)), (cx, cy), "OTHER", "FURNITURE",
                          rot=r.choice([0, 90, 180]))
            if dw.with_texts:
                dw.text(r.choice(["SALA", "COMEDOR", "DORMITORIO", "COCINA", "ESTUDIO", "HALL", "LAVANDERIA"]),
                        ((x0 + x1) / 2, (y0 + y1) / 2 - 0.9))
            if r.random() < 0.3:
                draw_floor(dw, (x0, y0, x1, y1))
    others = [b for b in bld.bays if b not in bld.bathrooms and b != bld.stair_bay]
    if others and chance(r, 0.2, dw.boost):
        draw_roof_cover(dw, r.choice(others))
    kitchen_fixtures(dw, bld)
    draw_stairs(dw, bld)
    draw_railings(dw, bld)
    draw_noise(dw, bld)
    draw_overlaps(dw, bld)
    draw_grid(dw, bld)
    draw_dimensions(dw, bld)
    draw_title_block(dw, bld)


def sheet_formwork(dw, bld):
    r = dw.r
    draw_columns(dw, bld, block_prob=0.1)
    lt = r.choice(["DASHED", "HIDDEN", "DASHED2", "HIDDEN2"])
    continuous = r.random() < 0.15
    for j, y in enumerate(bld.ys):
        for i in range(len(bld.xs) - 1):
            a, b = bld.columns.get((i, j)), bld.columns.get((i + 1, j))
            x0 = (a[0] + a[2] / 2) if a else bld.xs[i]
            x1 = (b[0] - b[2] / 2) if b else bld.xs[i + 1]
            if x1 - x0 < 0.4:
                continue
            t = beam_width(dw)
            kw = {} if continuous else {"linetype": lt}
            dw.line((x0, y - t / 2), (x1, y - t / 2), "BEAM", "BEAM", **kw)
            dw.line((x0, y + t / 2), (x1, y + t / 2), "BEAM", "BEAM", **kw)
            if dw.with_texts and r.random() < 0.6:
                dw.text(f"V-{100 + i + 1} ({t:.2f}x0.50)", ((x0 + x1) / 2, y + t / 2 + 0.25), h=0.15)
    for i, x in enumerate(bld.xs):
        for j in range(len(bld.ys) - 1):
            a, b = bld.columns.get((i, j)), bld.columns.get((i, j + 1))
            y0 = (a[1] + a[3] / 2) if a else bld.ys[j]
            y1 = (b[1] - b[3] / 2) if b else bld.ys[j + 1]
            if y1 - y0 < 0.4 or r.random() < 0.3:
                continue
            t = beam_width(dw)
            kw = {} if continuous else {"linetype": lt}
            dw.line((x - t / 2, y0), (x - t / 2, y1), "BEAM", "BEAM", **kw)
            dw.line((x + t / 2, y0), (x + t / 2, y1), "BEAM", "BEAM", **kw)
    draw_slabs(dw, bld)
    draw_stairs(dw, bld)
    if chance(r, 0.35, dw.boost):
        draw_water_tank(dw, bld)
    if dw.with_texts:
        for k, (cx, cy, w, h) in bld.columns.items():
            if r.random() < 0.6:
                dw.text(("PL-" if k in bld.shear_wall_ids else "C-") + str(r.randint(1, 4)),
                        (cx + w / 2 + 0.35, cy + h / 2 + 0.2), h=0.15)
    if r.random() < 0.5:
        previous = dw.begin_view("SCHEDULE_LEGEND", "CUADRO DE COLUMNAS")
        x0, y0 = bld.W + 4, 0
        for k in range(r.randint(2, 4)):
            w, h = r.choice([(0.25, 0.5), (0.3, 0.3), (0.25, 0.25)])
            dw.polyline(rect(x0 + 1.5 * k, y0, w, h), "OTHER", "COLUMN")
            dw.hatch(rect(x0 + 1.5 * k, y0, w, h), "OTHER", "COLUMN", pattern="ANSI31", scale=0.02)
            dw.polyline(rect(x0 + 1.5 * k, y0, 1.4, 1.4), "OTHER", "TITLE_BLOCK")
            dw.text(f"C-{k+1}", (x0 + 1.5 * k, y0 + 0.9), h=0.15)
        if dw.with_texts:
            dw.text("CUADRO DE COLUMNAS", (x0 + 2, y0 + 1.6), h=0.2)
        dw.end_view(previous)
    draw_grid(dw, bld)
    draw_dimensions(dw, bld)
    draw_title_block(dw, bld)


def beam_width(dw):
    if dw.profile == "ainnovaq":
        return dw.r.choices(*AINNOVAQ_BEAMS)[0]
    return dw.r.choice([0.25, 0.3, 0.15])


def draw_slabs(dw, bld):
    r = dw.r
    for (x0, y0, x1, y1) in bld.bays:
        if (x0, y0, x1, y1) == bld.stair_bay or r.random() < 0.15:
            continue
        m = 0.15
        pts = [(x0 + m, y0 + m), (x1 - m, y0 + m), (x1 - m, y1 - m), (x0 + m, y1 - m)]
        solid = r.random() < 0.25
        cy = (y0 + y1) / 2
        if solid:
            if r.random() < 0.6:
                dw.hatch(pts, "SLAB", "SLAB", pattern=r.choice(["AR-CONC", "ANSI37", "ANSI31"]), scale=0.04)
            else:
                dw.polyline(pts, "SLAB", "SLAB")
                dw.line(pts[0], pts[2], "SLAB", "SLAB")
                dw.line(pts[1], pts[3], "SLAB", "SLAB")
        else:
            if r.random() < 0.5:
                dw.polyline(pts, "SLAB", "SLAB")
            if r.random() < 0.4:
                strip = [(x0 + m, cy - 0.3), (x1 - m, cy - 0.3), (x1 - m, cy + 0.3), (x0 + m, cy + 0.3)]
                dw.hatch(strip, "SLAB", "SLAB", pattern="ANSI31", scale=0.03)
        dw.line((x0 + 0.4, cy), (x1 - 0.4, cy), "OTHER", "TEXT")
        dw.polyline([(x0 + 0.4, cy), (x0 + 0.65, cy + 0.08), (x0 + 0.65, cy - 0.08)], "OTHER", "TEXT")
        if dw.with_texts:
            dw.text("LOSA MACIZA e=0.20" if solid else r.choice(["ALIG. h=0.20", "ALIGERADO h=0.20", "h=0.17"]),
                    ((x0 + x1) / 2, cy + 0.25), h=dw.text_height)


def draw_water_tank(dw, bld):
    r = dw.r
    w, h = r.uniform(1.5, 2.5), r.uniform(1.5, 2.2)
    cx, cy = bld.W - w / 2 - 0.3, bld.D - h / 2 - 0.3
    outer, inner = rect(cx, cy, w, h), rect(cx, cy, w - 0.4, h - 0.4)
    dw.polyline(outer, "WATER_TANK", "WATER_TANK")
    dw.polyline(inner, "WATER_TANK", "WATER_TANK")
    dw.line(inner[0], inner[2], "WATER_TANK", "WATER_TANK", linetype="DASHED")
    dw.line(inner[1], inner[3], "WATER_TANK", "WATER_TANK", linetype="DASHED")
    if dw.with_texts:
        dw.text(r.choice(["CISTERNA", "TANQUE ELEVADO", "T.E."]), (cx, cy + h / 2 + 0.25), h=dw.text_height)


def sheet_foundation(dw, bld):
    r = dw.r
    draw_columns(dw, bld, block_prob=0.05)
    lt = r.choice(["DASHED", "HIDDEN", "DASHED2"])
    for k, (cx, cy, w, h) in bld.columns.items():
        if k in bld.shear_wall_ids:
            dw.polyline(rect(cx, cy, w + 0.8, h + 0.8), "FOOTING", "FOOTING", linetype=lt)
            continue
        if dw.profile == "ainnovaq":
            B, Lf = (r.uniform(0.8, 1.0), r.uniform(1.6, 2.3)) if r.random() < 0.3 else (r.uniform(1.0, 1.8),) * 2
        else:
            B = r.uniform(1.0, 2.4)
            Lf = B * r.uniform(1.0, 1.4)
        if r.random() < 0.5:
            B, Lf = Lf, B
        dw.polyline(rect(cx, cy, B, Lf), "FOOTING", "FOOTING", linetype=lt if r.random() < 0.8 else "Continuous")
        if dw.with_texts and r.random() < 0.6:
            dw.text(f"Z-{r.randint(1, 4)}", (cx + B / 2 + 0.3, cy - Lf / 2 - 0.2), h=0.15)
    ainnovaq = dw.profile == "ainnovaq"
    if r.random() < (0.85 if ainnovaq else 0.3):
        draw_foundation_beams(dw, bld, lt)
    strips = chance(r, 0.1 if ainnovaq else 0.85, dw.boost)
    width = r.choice([0.4, 0.5, 0.6])
    retaining = []
    if chance(r, 0.45, dw.boost):
        sides = r.sample(["S", "N", "O", "E"], k=r.randint(1, 2))
        for side in sides:
            if side == "S":
                retaining.append(((0, -0.0), (bld.W, 0.0)))
            if side == "N":
                retaining.append(((0, bld.D), (bld.W, bld.D)))
            if side == "O":
                retaining.append(((0, 0), (0, bld.D)))
            if side == "E":
                retaining.append(((bld.W, 0), (bld.W, bld.D)))
    for (p1, p2, t, ext) in bld.walls:
        L = math.hypot(p2[0] - p1[0], p2[1] - p1[1])
        if L < 0.8:
            continue
        ux, uy = (p2[0] - p1[0]) / L, (p2[1] - p1[1]) / L
        q1 = (p1[0] + ux * 0.5, p1[1] + uy * 0.5)
        q2 = (p2[0] - ux * 0.5, p2[1] - uy * 0.5)
        if strips:
            q = segment_rect(q1, q2, width)
            dw.line(q[0], q[1], "STRIP_FOUNDATION", "STRIP_FOUNDATION", linetype=lt)
            dw.line(q[3], q[2], "STRIP_FOUNDATION", "STRIP_FOUNDATION", linetype=lt)
        if r.random() < 0.5:
            qm = segment_rect(q1, q2, t)
            dw.line(qm[0], qm[1], "PLINTH", "PLINTH")
            dw.line(qm[3], qm[2], "PLINTH", "PLINTH")
        if strips and dw.with_texts and r.random() < 0.2:
            dw.text("C.C. 0.%d0x0.80" % int(width * 10), ((q1[0] + q2[0]) / 2 + 0.3, (q1[1] + q2[1]) / 2 + 0.4),
                    h=0.12)
    for p1, p2 in retaining:
        t = r.choice([0.2, 0.25, 0.3])
        q = segment_rect(p1, p2, t)
        if r.random() < 0.6:
            dw.line(q[0], q[1], "RETAINING_WALL", "RETAINING_WALL")
            dw.line(q[3], q[2], "RETAINING_WALL", "RETAINING_WALL")
        else:
            dw.polyline(q, "RETAINING_WALL", "RETAINING_WALL")
        if r.random() < 0.7:
            dw.hatch(q, "RETAINING_WALL", "RETAINING_WALL", pattern=r.choice(["ANSI31", "ANSI37", "AR-CONC"]),
                     scale=0.03)
        qf = segment_rect(p1, p2, t + r.uniform(0.8, 1.6))
        dw.line(qf[0], qf[1], "RETAINING_WALL", "RETAINING_WALL", linetype=lt)
        dw.line(qf[3], qf[2], "RETAINING_WALL", "RETAINING_WALL", linetype=lt)
        if dw.with_texts and r.random() < 0.6:
            dw.text("MURO DE CONTENCION" if r.random() < 0.5 else "M.C.", ((p1[0] + p2[0]) / 2, (p1[1] + p2[1]) / 2 + 0.6),
                    h=0.15)
    draw_grid(dw, bld)
    draw_dimensions(dw, bld)
    draw_title_block(dw, bld)


def draw_foundation_beams(dw, bld, lt):
    r = dw.r
    t = r.choice([0.25, 0.25, 0.3])
    dashed = {"linetype": lt} if r.random() < 0.5 else {}
    for j, y in enumerate(bld.ys):
        for i in range(len(bld.xs) - 1):
            if r.random() < 0.25:
                continue
            x0, x1 = bld.xs[i] + 0.7, bld.xs[i + 1] - 0.7
            if x1 - x0 > 0.5:
                dw.line((x0, y - t / 2), (x1, y - t / 2), "FOUNDATION_BEAM", "FOUNDATION_BEAM", **dashed)
                dw.line((x0, y + t / 2), (x1, y + t / 2), "FOUNDATION_BEAM", "FOUNDATION_BEAM", **dashed)
                if dw.with_texts and r.random() < 0.3:
                    dw.text(f"VC-{i + 1} ({t:.2f}x0.60)", ((x0 + x1) / 2, y + t / 2 + 0.2), h=dw.text_height)
    for i, x in enumerate(bld.xs):
        for j in range(len(bld.ys) - 1):
            if r.random() < 0.4:
                continue
            y0, y1 = bld.ys[j] + 0.7, bld.ys[j + 1] - 0.7
            if y1 - y0 > 0.5:
                dw.line((x - t / 2, y0), (x - t / 2, y1), "FOUNDATION_BEAM", "FOUNDATION_BEAM", **dashed)
                dw.line((x + t / 2, y0), (x + t / 2, y1), "FOUNDATION_BEAM", "FOUNDATION_BEAM", **dashed)


def gray_base(dw, bld):
    r = dw.r
    stretches, openings = [], []
    for wall in bld.walls:
        s, o = split_wall(r, wall, profile=bld.profile)
        stretches += s
        openings += o
    draw_walls(dw, bld, stretches, gray=r.random() < (0.9 if dw.profile == "ainnovaq" else 0.7))
    draw_columns(dw, bld, gray=True, block_prob=0.0)
    if r.random() < 0.6:
        draw_openings(dw, openings, gray=True)


def sheet_electrical(dw, bld):
    r = dw.r
    ainnovaq = dw.profile == "ainnovaq"
    gray_base(dw, bld)
    vo, vs, vl, vp = r.randrange(3), r.randrange(3), r.randrange(4), r.randrange(2)
    symbol_scale = r.uniform(0.8, 1.6) * dw.plot_scale / 50
    outlet = dw.block("OUTLET", vo, outlet_symbol(vo))
    light = dw.block("LIGHT_POINT", vl, light_point_symbol(vl))
    panel = dw.block("PANEL_BOARD", vp, panel_board_symbol(vp))
    letters = r.random() < (0.6 if ainnovaq else 0.15)
    switch = None if letters else dw.block("SWITCH", vs, switch_symbol(vs))
    floor_linetype = r.choice(["DASHED", "HIDDEN"] + (["DASHED2", "DASHED2"] if ainnovaq else []))
    x_panel, y_panel = bld.xs[0] + 0.6, bld.ys[0] + 0.3
    dw.insert(panel, (x_panel, y_panel), "PANEL_BOARD", "PANEL_BOARD", scale=r.uniform(0.9, 1.3))
    if dw.with_texts:
        dw.text("TD", (x_panel + 0.3, y_panel + 0.45), h=dw.text_height)

    def feed(p, linetype=None, element_class="ELECTRICAL_CONDUIT"):
        kw = {"linetype": linetype or floor_linetype}
        dw.polyline([(x_panel, y_panel), (x_panel, p[1]), p], element_class, "ELECTRICAL_CONDUIT", closed=False, **kw)

    for (x0, y0, x1, y1) in bld.bays:
        if (x0, y0, x1, y1) == bld.stair_bay and r.random() < 0.5:
            continue
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        lights = [(cx, cy)] if r.random() < 0.7 else [((x0 + cx) / 2, cy), ((x1 + cx) / 2, cy)]
        for p in lights:
            dw.insert(light, p, "LIGHT_POINT", "LIGHT_POINT", scale=symbol_scale)
        ps = (x0 + 0.35, y0 + r.uniform(0.6, 1.2))
        if letters:
            dw.text(r.choice(["S", "S", "S2", "S3", "S'", "SP"]), ps, h=dw.text_height * 1.5)
        else:
            dw.insert(switch, ps, "SWITCH", "SWITCH", scale=symbol_scale, rot=r.choice([0, 90]))
        for p in lights:
            if r.random() < 0.6:
                dw.put(dw.msp.add_lwpolyline([dw.T(ps) + (0, 0, 0.4), dw.T(p)], format="xyseb",
                                             dxfattribs=dw.attrs("ELECTRICAL_CONDUIT")), "ELECTRICAL_CONDUIT")
            else:
                dw.polyline([ps, (ps[0], p[1]), p], "ELECTRICAL_CONDUIT", "ELECTRICAL_CONDUIT", closed=False)
        prev = None
        for _ in range(r.randint(1, 4)):
            side = r.randrange(4)
            if side == 0:
                p, rot = (r.uniform(x0 + 0.5, x1 - 0.5), y0 + 0.2), 0
            elif side == 1:
                p, rot = (r.uniform(x0 + 0.5, x1 - 0.5), y1 - 0.2), 180
            elif side == 2:
                p, rot = (x0 + 0.2, r.uniform(y0 + 0.5, y1 - 0.5)), 270
            else:
                p, rot = (x1 - 0.2, r.uniform(y0 + 0.5, y1 - 0.5)), 90
            dw.insert(outlet, p, "OUTLET", "OUTLET", scale=symbol_scale, rot=rot)
            if prev is not None:
                dw.polyline([prev, (prev[0], p[1]), p], "ELECTRICAL_CONDUIT", "ELECTRICAL_CONDUIT", closed=False,
                            linetype=floor_linetype)
            prev = p
        if prev is not None and r.random() < 0.5:
            feed(prev)
    legend = [("block", (light, symbol_scale), "SALIDA DE TECHO"),
              ("block", (outlet, symbol_scale), "TOMACORRIENTE DOBLE"),
              ("block", (panel, 1.0), "TABLERO DE DISTRIBUCION"),
              ("line", {}, "CIRCUITO POR TECHO"),
              ("line", {"linetype": floor_linetype}, "CIRCUITO POR PISO")]
    if switch:
        legend.insert(1, ("block", (switch, symbol_scale), "INTERRUPTOR SIMPLE"))
    vx = r.randrange(3)
    special = dw.block("SPECIAL_OUTLET", vx, special_outlet_symbol(vx))
    places = ([(bld.kitchen[2] - 0.6, bld.kitchen[1] + 0.25)] if bld.kitchen else [])
    places += [(x1 - 0.3, y1 - 0.3) for (x0, y0, x1, y1) in bld.bathrooms if chance(r, 0.6, dw.boost)]
    for p in places:
        dw.insert(special, p, "SPECIAL_OUTLET", "SPECIAL_OUTLET", scale=symbol_scale)
        feed(p)
    if places:
        legend.append(("block", (special, symbol_scale), "SALIDA PARA COCINA ELECTRICA / TERMA"))
    if chance(r, 0.85 if ainnovaq else 0.5, dw.boost):
        for v, linetype, name in r.sample([(0, "TV", "SALIDA PARA TV"), (1, "DATA", "SALIDA DE DATOS"),
                                           (2, "TP", "SALIDA PARA TELEFONO"),
                                           (3, "INTERCOMUNICADOR", "INTERCOMUNICADOR")], k=r.randint(1, 4)):
            block = dw.block("COMMUNICATIONS", v, communications_symbol(v))
            linetype = linetype if ainnovaq or r.random() < 0.5 else r.choice(["DASHDOT", "HIDDEN2"])
            for bay in r.sample(bld.bays, k=min(len(bld.bays), r.randint(1, 3))):
                p = (bay[2] - 0.2, (bay[1] + bay[3]) / 2 + r.uniform(-0.5, 0.5))
                dw.insert(block, p, "COMMUNICATIONS", "COMMUNICATIONS", scale=symbol_scale, rot=90)
                feed(p, linetype)
            legend += [("block", (block, symbol_scale), name), ("line", {"linetype": linetype}, "TUBERIA " + name[7:])]
    if chance(r, 0.4, dw.boost):
        v = r.randrange(2)
        p = (bld.xs[0] + 0.3, bld.ys[0] + 0.15)
        dw.insert(dw.block("DOORBELL", v, doorbell_symbol(v)), p, "DOORBELL", "DOORBELL", scale=symbol_scale)
        feed(p)
    if chance(r, 0.5, dw.boost):
        v = r.randrange(2)
        p = (x_panel - 1.2, y_panel - 1.0)
        dw.insert(dw.block("GROUNDING", v, grounding_symbol(v)), p, "GROUNDING", "GROUNDING", scale=symbol_scale)
        dw.line(p, (x_panel, y_panel), "ELECTRICAL_CONDUIT", "ELECTRICAL_CONDUIT", linetype=floor_linetype)
        if dw.with_texts:
            dw.text("POZO A TIERRA", (p[0], p[1] - 0.4), h=dw.text_height)
    dw.gas = dw.gas_choice if dw.gas_choice is not None else chance(r, 0.5 if ainnovaq else 0.15, dw.boost)
    if dw.gas and bld.kitchen:
        meter = (bld.W + 0.8, bld.ys[0] + 0.5)
        dw.polyline(rect(meter[0], meter[1], 0.4, 0.3), "OTHER", "GAS_PIPE")
        v = r.randrange(2)
        point = dw.block("GAS_POINT", v, gas_point_symbol(v))
        targets = [(bld.kitchen[2] - 1.2, bld.kitchen[1] + 0.25)]
        targets += [(x1 - 0.5, y1 - 0.2) for (x0, y0, x1, y1) in bld.bathrooms[:1 + 2 * dw.boost]
                    if chance(r, 0.4, dw.boost)]
        for p in targets:
            dw.insert(point, p, "GAS_POINT", "GAS_POINT", scale=symbol_scale)
            dw.polyline([meter, (meter[0], p[1]), p], "GAS_PIPE", "GAS_PIPE", closed=False,
                        linetype="RAYITAS" if ainnovaq or r.random() < 0.5 else "DASHED")
        legend += [("block", (point, symbol_scale), "PUNTO DE GAS"), ("line", {"linetype": "RAYITAS"},
                                                                      "TUBERIA DE GAS COBRE")]
    if r.random() < (0.7 if ainnovaq else 0.5):
        draw_legend(dw, bld, legend)
    draw_overlaps(dw, bld)
    draw_grid(dw, bld)
    draw_title_block(dw, bld)


def sheet_plumbing(dw, bld):
    r = dw.r
    ainnovaq = dw.profile == "ainnovaq"
    gray_base(dw, bld)
    cold = {"color": r.choice([5, 150, 4])}
    hot = {"color": r.choice([1, 10, 6]), "linetype": r.choice(["DASHDOT", "PHANTOM", "DIVIDE"])}
    drain = {"color": r.choice([3, 94, 30]), "linetype": r.choice(["DASHED", "HIDDEN", "Continuous"])}
    if drain["linetype"] == "Continuous":
        drain["lineweight"] = 50
    vent = {"color": r.choice([3, 8, 30]), "linetype": "VENTILACION" if ainnovaq else r.choice(["DASHDOT", "DOT"])}
    vt, vs, vh = r.randrange(2), r.randrange(2), r.randrange(2)
    meter = (bld.xs[0] - 1.0, bld.ys[0] + 1.0)
    main_y = bld.ys[0] + 0.8
    has_hot = chance(r, 0.6, dw.boost)
    heater = None
    if has_hot:
        v = r.randrange(2)
        heater_bay = bld.kitchen or bld.bathrooms[0]
        heater = (heater_bay[0] + 0.4, heater_bay[3] - 0.4)
        dw.insert(dw.block("WATER_HEATER", v, water_heater_symbol(v)), heater, "WATER_HEATER", "WATER_HEATER")
    valve_variant = r.randrange(2)
    valve = dw.block("VALVE", valve_variant, valve_symbol(valve_variant))
    dw.insert(valve, (meter[0], meter[1] + 0.3), "VALVE", "VALVE", rot=90)
    rr_variant = r.randrange(2)
    for (x0, y0, x1, y1) in bld.bathrooms:
        points = bathroom_fixtures(dw, bld, (x0, y0, x1, y1), vs, vt, vh)
        pt, ps, ph, floor_drain = points["TOILET"], points["SINK"], points["SHOWER"], points["FLOOR_DRAIN"]
        dw.polyline([meter, (meter[0], y0 + 0.6), (pt[0], y0 + 0.6), pt], "COLD_WATER_PIPE", "COLD_WATER_PIPE",
                    closed=False, **cold)
        dw.insert(valve, (x0 + 0.25, y0 + 0.6), "VALVE", "VALVE")
        dw.polyline([(pt[0], y0 + 0.6), (ps[0], y0 + 0.6), ps], "COLD_WATER_PIPE", "COLD_WATER_PIPE", closed=False,
                    **cold)
        dw.polyline([(ps[0], y0 + 0.6), (ph[0], y0 + 0.6), ph], "COLD_WATER_PIPE", "COLD_WATER_PIPE", closed=False,
                    **cold)
        if has_hot:
            dw.polyline([heater, (heater[0], y1 - 0.3), (ph[0] - 0.15, y1 - 0.3), (ph[0] - 0.15, ph[1])],
                        "HOT_WATER_PIPE", "HOT_WATER_PIPE", closed=False, **hot)
            dw.polyline([(x0 + 0.3, y1 - 0.3), (x0 + 0.3, ps[1] + 0.4), (ps[0] - 0.1, ps[1] + 0.4)],
                        "HOT_WATER_PIPE", "HOT_WATER_PIPE", closed=False, **hot)
        for name, p in points.items():
            if name != "FLOOR_DRAIN":
                dw.line(p, floor_drain, "DRAIN_PIPE", "DRAIN_PIPE", **drain)
        dw.polyline([floor_drain, (floor_drain[0], main_y)], "DRAIN_PIPE", "DRAIN_PIPE", closed=False, **drain)
        dw.line(pt, (pt[0] - 0.4, y0 + 0.05), "VENT_PIPE", "VENT_PIPE", **vent)
        dw.circle((pt[0] - 0.4, y0 + 0.05), 0.04, "VENT_PIPE", "VENT_PIPE")
        if chance(r, 0.4, dw.boost):
            dw.insert(dw.block("THREADED_CLEANOUT", rr_variant, threaded_cleanout_symbol(rr_variant)),
                      ((floor_drain[0] + pt[0]) / 2, (floor_drain[1] + pt[1]) / 2), "THREADED_CLEANOUT",
                      "THREADED_CLEANOUT")
        if dw.with_texts:
            dw.text('Ø 1/2"', (pt[0] + 0.5, y0 + 0.75), h=dw.text_height)
            dw.text('Ø 4"', (floor_drain[0] + 0.4, (floor_drain[1] + bld.ys[0]) / 2), h=dw.text_height)
            if has_hot:
                dw.text('A.C. Ø 1/2"', (x0 + 0.9, y1 - 0.15), h=dw.text_height)
    for pk in kitchen_fixtures(dw, bld):
        dw.polyline([meter, (meter[0], pk[1] + 0.5), (pk[0], pk[1] + 0.5), pk], "COLD_WATER_PIPE", "COLD_WATER_PIPE",
                    closed=False, **cold)
        dw.line(pk, (pk[0], main_y), "DRAIN_PIPE", "DRAIN_PIPE", **drain)
    dw.line((bld.xs[0] + 0.5, main_y), (bld.W + 1.0, main_y), "DRAIN_PIPE", "DRAIN_PIPE", **drain)
    vb = r.randrange(2)
    box = dw.block("CLEANOUT_BOX", vb, cleanout_box_symbol(vb))
    for k in range(r.randint(1, 3)):
        dw.insert(box, (bld.W + 1.0 - k * r.uniform(2.5, 4.0), main_y), "CLEANOUT_BOX", "CLEANOUT_BOX",
                  rot=r.choice([0, 90]))
    if r.random() < (0.7 if ainnovaq else 0.5):
        draw_legend(dw, bld, [("line", cold, "TUBERIA AGUA FRIA"), ("line", hot, "TUBERIA AGUA CALIENTE"),
                              ("line", drain, "TUBERIA DE DESAGUE"), ("line", vent, "TUBERIA DE VENTILACION"),
                              ("block", (dw.block("FLOOR_DRAIN", 1, floor_drain_symbol(1)), 1.0), "SUMIDERO"),
                              ("block", (box, 1.0), "CAJA DE REGISTRO"),
                              ("block", (dw.block("THREADED_CLEANOUT", rr_variant,
                                                  threaded_cleanout_symbol(rr_variant)), 1.0), "REGISTRO ROSCADO"),
                              ("block", (valve, 1.0), "VALVULA COMPUERTA")])
    draw_overlaps(dw, bld)
    draw_grid(dw, bld)
    draw_title_block(dw, bld)


DRAW_SHEET = {"ARCH": sheet_arch, "STRUCT_FORMWORK": sheet_formwork, "STRUCT_FOUNDATION": sheet_foundation,
              "ELEC": sheet_electrical, "PLUMB": sheet_plumbing}


def draw_plan(dw, bld, kind, floor_level="1", title=None, scale=None):
    dw.kind = kind
    previous = dw.begin_view(PLAN_VIEW[kind], title, floor_level, scale)
    index = dw.current_view
    DRAW_SHEET[kind](dw, bld)
    dw.end_view(previous)
    return index


CLIP_SHARE = 0.15


def clip_view(dw, bld):
    if dw.ang != 0.0:
        return
    edge = dw.T((dw.r.uniform(0.55, 0.9) * bld.W, 0))[0]
    for e in list(dw.msp):
        try:
            box = ezbbox.extents([e], fast=True)
        except Exception:
            continue
        if not box.has_data or box.extmax.x <= edge:
            continue
        if box.extmin.x >= edge:
            handle = e.dxf.handle
            dw.msp.delete_entity(e)
            dw.labels.pop(handle, None)
            dw.entity_views.pop(handle, None)
        elif e.dxftype() == "LINE":
            a, b = e.dxf.start, e.dxf.end
            t = (edge - a.x) / (b.x - a.x)
            cut = (edge, a.y + t * (b.y - a.y))
            if a.x > edge:
                e.dxf.start = cut
            else:
                e.dxf.end = cut


def add_view_boxes(dw):
    by_view = {}
    for handle, view in dw.entity_views.items():
        by_view.setdefault(view, []).append(handle)
    for view, handles in by_view.items():
        entities = [e for e in (dw.doc.entitydb.get(h) for h in handles) if e is not None]
        box = ezbbox.extents(entities, fast=True)
        if box.has_data:
            dw.views[view]["box"] = [box.extmin.x, box.extmin.y, box.extmax.x, box.extmax.y]


def _save(dw, folder, name, sheet_kind, **extra):
    path = os.path.join(folder, name + ".dxf")
    add_view_boxes(dw)
    dw.doc.saveas(path)
    meta = {"seed": dw.seed, "sheet_kind": sheet_kind, "layer_style": dw.layer_style, "block_style": dw.block_style,
            "with_texts": dw.with_texts, "unit_scale": dw.s, "rotation": dw.ang, "labels": dw.labels,
            "views": dw.views, "entity_views": dw.entity_views, **extra}
    with open(os.path.join(folder, name + ".labels.json"), "w", encoding="utf-8") as fh:
        json.dump(meta, fh)
    return path


def generate(seed, folder, kind=None, layer_style=None, test=False, block_style=None, with_texts=None, profile=None,
             boost=False):
    dw = Drawing(seed, kind=kind, layer_style=layer_style, test=test, block_style=block_style, profile=profile,
                 boost=boost)
    if with_texts is not None:
        dw.with_texts = with_texts
    bld = Building(dw.r, dw.profile, boost)
    draw_plan(dw, bld, dw.kind)
    if dw.r.random() < CLIP_SHARE:
        clip_view(dw, bld)
    return _save(dw, folder, f"drawing_{seed:05d}_{dw.kind}_{dw.layer_style}", dw.kind)


def generate_multi(seed, folder, sheet_count=None, layer_style=None, test=False, block_style=None, with_texts=None):
    dw = Drawing(seed, layer_style=layer_style, test=test, block_style=block_style)
    if with_texts is not None:
        dw.with_texts = with_texts
    dw.ang = 0.0
    n = sheet_count or dw.r.randint(2, 6)
    x = dw.ox
    kinds = []
    for _ in range(n):
        kind = dw.r.choice(SHEET_KINDS)
        kinds.append(kind)
        dw.ox = x
        bld = Building(dw.r, dw.profile)
        draw_plan(dw, bld, kind)
        x += (bld.W + dw.r.uniform(25, 40)) * dw.s
    return _save(dw, folder, f"multi_{seed:05d}_{n}sheets_{dw.layer_style}", "MULTI:" + ",".join(kinds))


if __name__ == "__main__":
    out, count = sys.argv[1], int(sys.argv[2])
    first = int(sys.argv[3]) if len(sys.argv) > 3 else 0
    os.makedirs(out, exist_ok=True)
    for k in range(first, first + count):
        print(generate(k, out))
