import ezdxf
import pytest

from app.main import MODEL_PATH
from core.inference import load_model
from app.pipeline.analyze import FROM_LEGEND, analyze_document
from core.legends import meaning_class

PLAN = [[0, 0], [20, 0], [20, 15], [0, 15]]
LEGEND = [[48, 0], [62, 0], [62, 11], [48, 11]]
ARCHITECTURE = [[0, 20], [20, 20], [20, 35], [0, 35]]


@pytest.fixture(scope="module")
def model():
    return load_model(MODEL_PATH)


def drawing():
    doc = ezdxf.new(setup=True)
    doc.header["$INSUNITS"] = 6
    light = doc.blocks.new("dfgg")
    light.add_circle((0, 0), 0.15)
    light.add_line((-0.1, -0.1), (0.1, 0.1))
    outlet = doc.blocks.new("tcx")
    outlet.add_lwpolyline([(-0.15, -0.08), (0.15, -0.08), (0.15, 0.08), (-0.15, 0.08)], close=True)
    outlet.add_line((-0.15, 0), (0.15, 0))
    elbow = doc.blocks.new("cdo")
    elbow.add_arc((0, 0), 0.1, 0, 90)
    valve = doc.blocks.new("zzq")
    valve.add_lwpolyline([(-0.1, -0.1), (0.1, 0.1), (0.1, -0.1), (-0.1, 0.1)], close=True)
    msp = doc.modelspace()
    msp.add_text("LEYENDA", dxfattribs={"height": 0.15, "insert": (50, 10)})
    rows = [("dfgg", "CENTRO DE LUZ, LAMPARA 25W"), ("tcx", "TOMACORRIENTE DOBLE 15A-220V"), ("cdo", "CODO DE 90 SUBE")]
    for k, (block, text) in enumerate(rows):
        y = 9.2 - 0.6 * k
        msp.add_blockref(block, (50.4, y))
        msp.add_text(text, dxfattribs={"height": 0.1, "insert": (51.5, y - 0.05)})
    msp.add_line((49.9, 7.4), (51.0, 7.4), dxfattribs={"linetype": "DASHED2"})
    msp.add_text("TUBERIA EMBUTIDA EN TECHO O PARED", dxfattribs={"height": 0.1, "insert": (51.5, 7.35)})
    msp.add_text("INTERRUPTOR SIMPLE, DOBLE, TRIPLE", dxfattribs={"height": 0.1, "insert": (51.5, 6.75)})
    for (x0, y0), (x1, y1) in [((0.5, 0.5), (19.5, 0.5)), ((19.5, 0.5), (19.5, 14.5)), ((19.5, 14.5), (0.5, 14.5)),
                               ((0.5, 14.5), (0.5, 0.5))]:
        msp.add_line((x0, y0), (x1, y1))
    for k in range(6):
        msp.add_blockref("dfgg", (3 + 2.5 * k, 11))
        msp.add_blockref("tcx", (3 + 2.5 * k, 4))
        msp.add_line((3 + 2.5 * k, 7), (4.5 + 2.5 * k, 9.5), dxfattribs={"linetype": "DASHED2"})
    for k in range(3):
        msp.add_text("S", dxfattribs={"height": 0.15, "insert": (4 + 5 * k, 7.5)})
    msp.add_blockref("cdo", (17, 2))
    msp.add_blockref("zzq", (17, 6))
    for k in range(4):
        msp.add_line((3 + 3 * k, 25), (4 + 3 * k, 30), dxfattribs={"linetype": "DASHED2"})
    return doc


def layout():
    return [{"code": "IE-01", "discipline": "ELECTRICAL",
             "views": [{"title": "PRIMER PISO", "role": "PLAN", "outline": PLAN},
                       {"title": "LEYENDA", "role": "SCHEDULE_LEGEND", "outline": LEGEND}]},
            {"code": "A-01", "discipline": "ARCHITECTURE",
             "views": [{"title": "PRIMER PISO", "role": "PLAN", "outline": ARCHITECTURE}]}]


def inside(e, polygon):
    xs = [p[0] for p in e["outline"]]
    ys = [p[1] for p in e["outline"]]
    cx, cy = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2
    return polygon[0][0] <= cx <= polygon[1][0] and polygon[0][1] <= cy <= polygon[2][1]


def test_the_meaning_of_a_description():
    assert meaning_class("CENTRO DE LUZ, LAMPARA 25W") == "LIGHT_POINT"
    assert meaning_class("POZO DE PUESTA A TIERRA") == "GROUNDING"
    assert meaning_class("SALIDA PARA TELEVISION CABLE") == "COMMUNICATIONS"
    assert meaning_class("CODO DE 90 SUBE") == "-"
    assert meaning_class("5- LOS INTERRUPTORES DE CONTROL DE ILUMINACION SERAN DE 10A") is None


def test_the_legend_names_the_symbols_of_the_plan(model):
    body = analyze_document(drawing(), model, 1.0, None, layout=layout())
    plan = [e for e in body["elements"] if e["viewIndex"] == 0]

    def named(block):
        return [e for e in plan if e["blockName"] == block]
    assert len(named("dfgg")) == 6 and all(e["elementClass"] == "LIGHT_POINT" for e in named("dfgg"))
    assert len(named("tcx")) == 6 and all(e["elementClass"] == "OUTLET" for e in named("tcx"))
    for e in named("dfgg") + named("tcx"):
        assert e["reviewStatus"] == "OK" and e["warning"].startswith(FROM_LEGEND) and e["baseUnit"] == "und"
    assert named("cdo")[0]["elementClass"] == "OTHER" and "CODO DE 90" in named("cdo")[0]["warning"]
    conduits = [e for e in plan if e["elementClass"] == "ELECTRICAL_CONDUIT" and (e["warning"] or "").startswith(FROM_LEGEND)]
    assert len(conduits) >= 6 and all(e["baseUnit"] == "m" for e in conduits)


def test_the_switches_written_as_letters_are_elements(model):
    body = analyze_document(drawing(), model, 1.0, None, layout=layout())
    switches = [e for e in body["elements"] if e["elementClass"] == "SWITCH" and e["id"].startswith("T")]

    assert len(switches) == 3
    assert all(e["viewIndex"] == 0 and e["baseQuantity"] == 1.0 and e["warning"].startswith(FROM_LEGEND)
               for e in switches)


def test_the_symbols_of_the_legend_are_not_measured(model):
    body = analyze_document(drawing(), model, 1.0, None, layout=layout())
    legend = [e for e in body["elements"] if e["viewIndex"] == 1 and e["blockName"]]

    assert legend and all(e["elementClass"] == "OTHER" for e in legend)


def test_the_dashed_lines_of_another_specialty_are_not_conduits(model):
    body = analyze_document(drawing(), model, 1.0, None, layout=layout())
    architecture = [e for e in body["elements"] if e["viewIndex"] == 2]

    assert architecture
    assert not any((e["warning"] or "").startswith(FROM_LEGEND) for e in architecture)


def test_an_exact_block_equivalence_gives_the_class(model):
    mappings = [{"name": "zzq", "elementType": "SPECIAL_OUTLET", "appliesTo": "BLOCK"}]
    body = analyze_document(drawing(), model, 1.0, mappings, layout=layout())
    outlet = next(e for e in body["elements"] if e["blockName"] == "zzq")

    assert outlet["elementClass"] == "SPECIAL_OUTLET" and outlet["warning"] == "Según la equivalencia del bloque «zzq»"


def test_an_equivalence_of_another_specialty_is_not_measured_in_the_sheet(model):
    mappings = [{"name": "zzq", "elementType": "VALVE", "appliesTo": "BLOCK"}]
    body = analyze_document(drawing(), model, 1.0, mappings, layout=layout())
    valve = next(e for e in body["elements"] if e["blockName"] == "zzq")

    assert valve["elementClass"] == "OTHER" and valve["alternatives"][0]["elementClass"] == "VALVE"
    assert "que este juego no trae" in valve["warning"]
