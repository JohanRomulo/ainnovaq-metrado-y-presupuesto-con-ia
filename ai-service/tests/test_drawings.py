import base64
import gzip
import json
import re
from collections import Counter
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.pipeline.drawing_file import UNIT_FACTORS
from core.features import CANDIDATE_TYPES, load_mappings
from core.taxonomy import CLASS_LIST

SAMPLE_DIR = Path(__file__).resolve().parent / "data"
SAMPLE = SAMPLE_DIR / "plano_prueba.dxf"
LABELS = SAMPLE_DIR / "plano_prueba.labels.json"


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        yield c


def upload(path=SAMPLE, data=None, name="plano.dxf"):
    return {"file": (name, data if data is not None else path.read_bytes(), "application/octet-stream")}


@pytest.fixture(scope="module")
def analysis(client):
    response = client.post("/v1/drawings/analyze", files=upload())
    assert response.status_code == 200
    return response.json()


def test_health_reports_model_version(client):
    body = client.get("/health").json()
    assert body["status"] == "UP"
    assert body["modelVersion"] and body["viewModelVersion"]


def test_inspect_returns_units_extent_scale_and_the_sheets(client):
    body = client.post("/v1/drawings/inspect", files=upload()).json()

    assert body["detectedUnit"] in ("m", "cm", "mm")
    assert body["unitSource"] == "DECLARED"
    assert body["estimatedUnit"] == body["detectedUnit"] == "m"
    assert body["extent"]["widthM"] > 0 and body["extent"]["heightM"] > 0
    assert body["suggestedScale"].startswith("1:")
    assert body["entityCount"] > 0
    plans = [v["discipline"] or s["discipline"] for s in body["sheets"] for v in s["views"] if v["role"] == "PLAN"]
    assert len(body["sheets"]) == 3
    assert sorted(plans) == ["ARCHITECTURE", "ELECTRICAL", "STRUCTURES"]
    assert all("viewType" not in v for s in body["sheets"] for v in s["views"])


def test_health_model_has_review_band(client):
    thresholds = client.app.state.model["thresholds"]
    assert thresholds["ok"] > thresholds["review"]


def test_analyze_identifies_the_sample_elements(analysis):
    labels = json.loads(LABELS.read_text(encoding="utf-8"))["labels"]

    def seen(e):
        if e["warning"] and "se metra en las láminas de" in e["warning"]:
            return e["alternatives"][0]["elementClass"]
        return e["elementClass"]

    old = {"DRAIN_OR_CLEANOUT": {"FLOOR_DRAIN", "CLEANOUT_BOX", "THREADED_CLEANOUT"}}
    known = [e for e in analysis["elements"] if seen(e) != "UNKNOWN"]
    right = [seen(e) in {truth} | old.get(truth, set())
             for e in known for truth in [Counter(labels.get(h, "OTHER") for h in e["handles"]).most_common(1)[0][0]]]

    assert analysis["candidateCount"] == len(analysis["elements"]) > 300
    assert 1 - len(known) / len(analysis["elements"]) <= 0.05
    assert sum(right) / len(right) >= 0.93


def test_analyze_element_follows_the_contract(analysis):
    wall = next(e for e in analysis["elements"] if e["elementClass"] == "WALL")

    assert 0 <= wall["confidence"] <= 1
    assert wall["reviewStatus"] in ("OK", "REVIEW", "DOUBTFUL", "UNKNOWN")
    assert len(wall["alternatives"]) == 2 and all(a["elementClass"] in CLASS_LIST
                                                  for a in wall["alternatives"])
    assert wall["handles"] and all(wall["handles"])
    assert len(wall["outline"]) >= 2
    assert wall["baseUnit"] == "m" and wall["baseQuantity"] > 0
    assert len(wall["geometryHash"]) == 64


def test_analyze_accepts_gzip_and_gives_the_same_result(client, analysis):
    compressed = gzip.compress(SAMPLE.read_bytes())
    body = client.post("/v1/drawings/analyze", files=upload(data=compressed, name="plano.dxf.gz")).json()

    assert [e["geometryHash"] for e in body["elements"]] == [e["geometryHash"] for e in analysis["elements"]]


def test_analyze_uses_the_confirmed_unit(client, analysis):
    unit = "mm" if analysis["unitFactor"] != UNIT_FACTORS["mm"] else "cm"
    body = client.post("/v1/drawings/analyze", files=upload(), data={"unit": unit}).json()

    assert body["unitSource"] == "CONFIRMED"
    assert body["unitFactor"] == pytest.approx(UNIT_FACTORS[unit])


def test_analyze_accepts_mappings_from_the_database(client):
    mappings = json.dumps([{"name": "MURO", "elementType": "WALL", "appliesTo": "BOTH"}])
    response = client.post("/v1/drawings/analyze", files=upload(), data={"mappings": mappings})

    assert response.status_code == 200


def test_render_svg_uses_metres_with_y_up(client):
    response = client.post("/v1/drawings/render-svg", files=upload())

    assert response.status_code == 200
    assert response.headers["content-type"].startswith("image/svg+xml")
    assert '<g id="drawing" transform="scale(1,-1)"><g transform="scale(0.001)"' in response.text
    assert 'data-unit="m"' in response.text
    x, y, w, h = map(float, re.search(r'viewBox="([^"]+)"', response.text).group(1).split())
    assert 100 < w < 140 and 30 < h < 45 and y < 0


def test_render_keeps_the_colours_and_lineweights_of_autocad(client):
    svg = client.post("/v1/drawings/render-svg", files=upload()).text
    strokes = re.findall(r'stroke:var\(--dw-stroke,(#[0-9a-f]{6})\)" stroke-width="([0-9.]+)"', svg)

    assert len(strokes) > 1
    assert len({c for c, _ in strokes}) > 1
    assert all(0.75 <= float(w) <= 4 for _, w in strokes)
    assert 'vector-effect="non-scaling-stroke"' in svg


def test_render_writes_whole_millimetres_relative_to_the_previous_point():
    from app.pipeline.render import SvgPaths

    class P:
        def __init__(self, x, y):
            self.x, self.y = x, y

    out = SvgPaths(1.0)
    assert out._data([P(1.0, 2.0), P(1.0004, 2.0), P(1.5, 2.0), P(1.5, 2.25)], True) == "M1000 2000l500 0l0 250z"
    assert out._data([P(1.0, 2.0)], False) == ""
    assert out.box == [1000, 2000, 1500, 2250]


def test_inspect_can_draw_the_model_space_in_the_same_reading(client):
    body = client.post("/v1/drawings/inspect", files=upload(), data={"render": "true"}).json()
    plain = client.post("/v1/drawings/inspect", files=upload()).json()

    svg = gzip.decompress(base64.b64decode(body["svg"])).decode("utf-8")
    assert body["svgUnit"] == body["detectedUnit"] == "m"
    alone = client.post("/v1/drawings/render-svg", files=upload(), data={"unit": "m"}).text
    shape = lambda text: sorted((head, d.count("M")) for head, d in re.findall(r'<path (.*?) d="([^"]*)"', text))
    assert shape(svg) == shape(alone)
    assert "svg" not in plain


def drawing_with_a_presentation(path):
    import ezdxf

    doc = ezdxf.new("R2018", setup=True)
    doc.header["$INSUNITS"] = 6
    doc.modelspace().add_lwpolyline([(0, 0), (10, 0), (10, 8), (0, 8)], close=True, dxfattribs={"color": 1})
    layout = doc.layouts.new("A-01")
    layout.page_setup(size=(420, 297), margins=(0, 0, 0, 0), units="mm")
    layout.add_lwpolyline([(10, 10), (410, 10), (410, 287), (10, 287)], close=True)
    layout.add_viewport(center=(200, 150), size=(300, 200), view_center_point=(5, 4), view_height=10)
    doc.saveas(path)
    return path


def test_inspect_draws_the_presentations_with_something_on_the_paper(client, tmp_path):
    path = drawing_with_a_presentation(tmp_path / "presentacion.dxf")
    files = {"file": ("presentacion.dxf", path.read_bytes(), "application/octet-stream")}
    body = client.post("/v1/drawings/inspect", files=files, data={"render": "true"}).json()

    assert [layout["name"] for layout in body["layouts"]] == ["A-01"]
    svg = gzip.decompress(base64.b64decode(body["layouts"][0]["svg"])).decode("utf-8")
    assert 'data-background="#ffffff"' in svg
    x, y, w, h = map(float, re.search(r'viewBox="([^"]+)"', svg).group(1).split())
    assert abs(w - 0.4) < 0.01 and abs(h - 0.277) < 0.01
    assert "#ff0000" in svg
    assert '<g transform="scale(1e-05)"' in svg
    assert "layouts" not in client.post("/v1/drawings/inspect", files=files).json()


def test_invalid_file_is_a_problem_detail(client):
    response = client.post("/v1/drawings/inspect", files=upload(data=b"not a drawing"))

    assert response.status_code == 422
    assert response.headers["content-type"] == "application/problem+json"
    assert response.json()["code"] == "INVALID_DXF"


def test_unknown_unit_is_rejected(client):
    response = client.post("/v1/drawings/analyze", files=upload(), data={"unit": "yards"})

    assert response.status_code == 422
    assert response.json()["code"] == "INVALID_UNIT"


def test_elements_name_the_mapping_that_matches_their_class(analysis):
    classes = {}
    for pattern, element_class, _ in load_mappings():
        classes.setdefault(pattern, set()).add(element_class)
    named = [e for e in analysis["elements"] if e["mappingName"]]
    assert named, "the sample drawing uses layers like MURO and COLUMNA"
    assert all(e["elementClass"] in classes[e["mappingName"]] for e in named)


def test_feedback_records_the_features_of_the_corrected_elements(client, analysis, tmp_path):
    client.app.state.corrections_path = str(tmp_path / "corrections.csv")
    wall = next(e for e in analysis["elements"] if e["elementClass"] == "WALL")
    corrections = [{"handles": wall["handles"], "elementClass": "SHEAR_WALL", "proposedClass": "WALL"},
                   {"handles": ["NO-SUCH"], "elementClass": "WALL", "proposedClass": "WALL"}]
    response = client.post("/v1/drawings/feedback", files=upload(),
                           data={"corrections": json.dumps(corrections), "source": "test"})
    assert response.status_code == 200
    assert response.json() == {"recorded": 1, "skipped": [["NO-SUCH"]], "shapesRecorded": 0}
    import csv
    rows = list(csv.DictReader(open(tmp_path / "corrections.csv", encoding="utf-8")))
    assert len(rows) == 1
    assert rows[0]["label"] == "SHEAR_WALL" and rows[0]["proposed_class"] == "WALL" and rows[0]["source"] == "test"
    assert set(client.app.state.model["columns"]) <= set(rows[0])
    assert rows[0]["candidate_type"] in CANDIDATE_TYPES


def test_feedback_keeps_the_shapes_the_architect_corrected_apart(client, analysis, tmp_path):
    client.app.state.corrections_path = str(tmp_path / "corrections.csv")
    wall = next(e for e in analysis["elements"] if e["elementClass"] == "WALL")
    corrected = [[0.0, 0.0], [4.0, 0.0], [4.0, 0.15], [0.0, 0.15]]
    corrections = [{"handles": wall["handles"], "elementClass": "WALL", "proposedClass": "WALL",
                    "outline": corrected, "proposedOutline": wall["outline"]}]
    response = client.post("/v1/drawings/feedback", files=upload(),
                           data={"corrections": json.dumps(corrections), "source": "test"})

    assert response.json() == {"recorded": 1, "skipped": [], "shapesRecorded": 1}
    import csv
    shapes = list(csv.DictReader(open(tmp_path / "shape_corrections.csv", encoding="utf-8")))
    assert len(shapes) == 1 and shapes[0]["label"] == "WALL" and shapes[0]["handles"] == ";".join(wall["handles"])
    assert json.loads(shapes[0]["outline"]) == corrected
    assert json.loads(shapes[0]["proposed_outline"]) == wall["outline"]
    header = next(csv.reader(open(tmp_path / "corrections.csv", encoding="utf-8")))
    assert "outline" not in header


def test_feedback_sets_aside_corrections_of_another_model(client, analysis, tmp_path):
    path = tmp_path / "corrections.csv"
    v1_rows = "largo,clase\n1.0,MURO\n"
    path.write_text(v1_rows, encoding="utf-8")
    client.app.state.corrections_path = str(path)
    wall = next(e for e in analysis["elements"] if e["elementClass"] == "WALL")
    corrections = [{"handles": wall["handles"], "elementClass": "WALL", "proposedClass": "WALL"}]
    response = client.post("/v1/drawings/feedback", files=upload(), data={"corrections": json.dumps(corrections)})

    assert response.json()["recorded"] == 1
    old = [p for p in tmp_path.iterdir() if p.name.startswith("corrections.until-")]
    assert len(old) == 1 and old[0].read_text(encoding="utf-8") == v1_rows
    assert path.read_text(encoding="utf-8").startswith(next(iter(client.app.state.model["columns"])))


def test_feedback_rejects_malformed_corrections(client):
    response = client.post("/v1/drawings/feedback", files=upload(), data={"corrections": "{}"})
    assert response.status_code == 422
    assert response.json()["code"] == "INVALID_CORRECTIONS"
