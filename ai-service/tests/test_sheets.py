import json
from collections import Counter
from pathlib import Path

import ezdxf
import joblib
import pytest
from fastapi.testclient import TestClient

from app.main import VIEW_MODEL_PATH, app
from app.pipeline.analyze import other_specialty
from core.features import FeatureExtractor
from core.sheets import PLAN_TYPES, ROLES, assign_roles, detect, role_of
from training import generator


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        yield c


@pytest.fixture(scope="module")
def view_model():
    return joblib.load(VIEW_MODEL_PATH)


DATA = Path(__file__).resolve().parent / "data"


def frozen(name):
    return DATA / f"{name}.dxf", json.loads((DATA / f"{name}.labels.json").read_text(encoding="utf-8"))


@pytest.fixture(scope="module")
def project():
    return frozen("sheet_set_50003")


def upload(path):
    return {"file": ("plano.dxf", path.read_bytes(), "application/octet-stream")}


def test_inspect_reads_every_sheet_with_its_code_and_discipline(client, project):
    path, truth = project
    body = client.post("/v1/drawings/inspect", files=upload(path)).json()

    assert sorted(s["code"] for s in body["sheets"]) == sorted(s["code"] for s in truth["sheets"])
    expected = {s["code"]: s["discipline"] for s in truth["sheets"]}
    assert {s["code"]: s["discipline"] for s in body["sheets"]} == expected
    assert body["suggestedScale"] in {s["scale"] for s in truth["sheets"]}


def test_inspect_finds_the_views_with_their_role_and_title(client, project):
    path, truth = project
    body = client.post("/v1/drawings/inspect", files=upload(path)).json()
    found = Counter(v["role"] for s in body["sheets"] for v in s["views"])
    expected = Counter(role_of(v["view_type"]) for v in truth["views"])

    assert found == expected
    titles = {v["title"] for s in body["sheets"] for v in s["views"]}
    assert {v["title"] for v in truth["views"] if v["view_type"] not in PLAN_TYPES} <= titles


def test_analyze_puts_each_element_in_the_view_inspect_found(client, project):
    path, truth = project
    inspected = client.post("/v1/drawings/inspect", files=upload(path)).json()
    body = client.post("/v1/drawings/analyze", files=upload(path)).json()
    inspected_views = [(s["code"], v["title"], v["role"]) for s in inspected["sheets"] for v in s["views"]]

    assert [(v["sheetCode"], v["title"], v["role"]) for v in body["views"]] == inspected_views
    placed = [e for e in body["elements"] if e["viewIndex"] is not None]
    assert len(placed) > 0.9 * len(body["elements"])
    for e in placed:
        view = body["views"][e["viewIndex"]]
        assert (e["sheetCode"], e["viewTitle"]) == (view["sheetCode"], view["title"])


def test_nothing_drawn_in_a_detail_or_schedule_is_measured(client, project):
    path, _ = project
    body = client.post("/v1/drawings/analyze", files=upload(path)).json()
    not_plans = {i for i, v in enumerate(body["views"]) if v["role"] != "PLAN"}

    assert not_plans
    assert all(e["elementClass"] == "OTHER" for e in body["elements"] if e["viewIndex"] in not_plans)


def test_nothing_outside_the_views_is_measured(client, project):
    path, _ = project
    body = client.post("/v1/drawings/analyze", files=upload(path)).json()
    outside = [e for e in body["elements"] if e["viewIndex"] is None]

    assert outside
    assert all(e["elementClass"] == "OTHER" for e in outside)


def test_view_roles_confirmed_by_the_architect_replace_the_ones_found(client, project):
    path, _ = project
    first = client.post("/v1/drawings/analyze", files=upload(path)).json()
    measured = [e for e in first["elements"] if e["elementClass"] != "OTHER"]
    views = json.dumps(["DETAIL"] * len(first["views"]))
    body = client.post("/v1/drawings/analyze", files=upload(path), data={"views": views}).json()
    excluded = [e for e in body["elements"] if e["warning"] and "no se metra" in e["warning"]]

    assert measured and all(e["elementClass"] == "OTHER" for e in body["elements"])
    assert len(excluded) >= len(measured)
    assert all(e["reviewStatus"] == "OK" and e["alternatives"][0]["elementClass"] != "OTHER" for e in excluded)


def test_malformed_view_roles_are_rejected(client, project):
    path, _ = project
    response = client.post("/v1/drawings/analyze", files=upload(path), data={"views": "{}"})

    assert response.status_code == 422
    assert response.json()["code"] == "INVALID_VIEWS"


def layout_of(inspected):
    return [{"code": s["code"], "discipline": s["discipline"],
             "views": [{"title": v["title"], "role": v["role"], "discipline": v["discipline"], "outline": v["outline"]}
                       for v in s["views"]]}
            for s in inspected["sheets"]]


def test_with_the_confirmed_layout_elements_go_to_the_views_it_gives(client, project):
    path, _ = project
    inspected = client.post("/v1/drawings/inspect", files=upload(path)).json()
    detected = client.post("/v1/drawings/analyze", files=upload(path)).json()
    layout = layout_of(inspected)
    body = client.post("/v1/drawings/analyze", files=upload(path), data={"layout": json.dumps(layout)}).json()

    assert body["views"] == detected["views"]
    same = sum(a["viewIndex"] == b["viewIndex"] for a, b in zip(body["elements"], detected["elements"]))
    assert len(body["elements"]) == len(detected["elements"])
    assert same > 0.95 * len(body["elements"])


def test_a_view_removed_by_the_architect_takes_no_elements(client, project):
    path, _ = project
    inspected = client.post("/v1/drawings/inspect", files=upload(path)).json()
    layout = layout_of(inspected)
    removed = layout[0]["views"].pop(0)
    body = client.post("/v1/drawings/analyze", files=upload(path), data={"layout": json.dumps(layout)}).json()

    assert len(body["views"]) == sum(len(s["views"]) for s in layout)
    assert all(e["viewTitle"] != removed["title"] or e["sheetCode"] != layout[0]["code"]
               for e in body["elements"] if e["viewIndex"] is not None and removed["title"])


def test_a_view_drawn_by_the_architect_takes_what_is_inside(client, project):
    path, _ = project
    inspected = client.post("/v1/drawings/inspect", files=upload(path)).json()
    sheet = inspected["sheets"][0]
    xs = [p[0] for v in sheet["views"] for p in v["outline"]]
    ys = [p[1] for v in sheet["views"] for p in v["outline"]]
    whole = [[min(xs), min(ys)], [max(xs), min(ys)], [max(xs), max(ys)], [min(xs), max(ys)]]
    layout = [{"code": sheet["code"], "discipline": sheet["discipline"],
               "views": [{"title": "TODO", "role": "PLAN", "outline": whole}]}]
    body = client.post("/v1/drawings/analyze", files=upload(path), data={"layout": json.dumps(layout)}).json()

    placed = [e for e in body["elements"] if e["viewIndex"] == 0]
    assert body["views"] == [{"sheetCode": sheet["code"], "title": "TODO", "role": "PLAN"}]
    assert placed and all(e["viewTitle"] == "TODO" for e in placed)
    assert any(e["viewIndex"] is None for e in body["elements"])


def test_only_the_views_kept_are_returned_as_without_the_option(client, project):
    path, _ = project
    inspected = client.post("/v1/drawings/inspect", files=upload(path)).json()
    layout = layout_of(inspected)
    data = {"layout": json.dumps(layout)}
    whole = client.post("/v1/drawings/analyze", files=upload(path), data=data).json()
    only = client.post("/v1/drawings/analyze", files=upload(path), data={**data, "onlyKeptViews": "true"}).json()

    inside = [e for e in whole["elements"] if e["viewIndex"] is not None]
    assert whole["leftOutCount"] == 0
    assert only["views"] == whole["views"]
    assert all(e["viewIndex"] is not None for e in only["elements"])
    assert only["leftOutCount"] == len(whole["elements"]) - len(inside)
    assert [e["handles"] for e in only["elements"]] == [e["handles"] for e in inside]
    assert [e["elementClass"] for e in only["elements"]] == [e["elementClass"] for e in inside]
    assert [e["viewIndex"] for e in only["elements"]] == [e["viewIndex"] for e in inside]


def test_a_view_removed_with_the_option_leaves_its_elements_out(client, project):
    path, _ = project
    inspected = client.post("/v1/drawings/inspect", files=upload(path)).json()
    layout = layout_of(inspected)
    whole = client.post("/v1/drawings/analyze", files=upload(path), data={"layout": json.dumps(layout)}).json()
    removed = next(k for k, v in enumerate(layout[0]["views"])
                   if any(e["viewIndex"] == k for e in whole["elements"]))
    gone = {tuple(e["handles"]) for e in whole["elements"] if e["viewIndex"] == removed}
    layout[0]["views"].pop(removed)
    only = client.post("/v1/drawings/analyze", files=upload(path),
                       data={"layout": json.dumps(layout), "onlyKeptViews": "true"}).json()

    assert only["leftOutCount"] >= len(gone)
    assert not gone & {tuple(e["handles"]) for e in only["elements"]}


def test_nothing_inside_the_views_kept_gives_no_elements(client, project):
    path, _ = project
    far = [[9000.0, 9000.0], [9001.0, 9000.0], [9001.0, 9001.0], [9000.0, 9001.0]]
    layout = [{"code": "A-99", "discipline": "ARCHITECTURE", "views": [{"title": "NADA", "role": "PLAN", "outline": far}]}]
    body = client.post("/v1/drawings/analyze", files=upload(path),
                       data={"layout": json.dumps(layout), "onlyKeptViews": "true"})

    assert body.status_code == 200
    assert body.json()["elements"] == []
    assert body.json()["leftOutCount"] > 0


def test_without_a_layout_the_option_does_nothing(client, project):
    path, _ = project
    body = client.post("/v1/drawings/analyze", files=upload(path), data={"onlyKeptViews": "true"}).json()

    assert body["leftOutCount"] == 0
    assert any(e["viewIndex"] is None for e in body["elements"])


def test_a_malformed_layout_is_rejected(client, project):
    path, _ = project
    response = client.post("/v1/drawings/analyze", files=upload(path), data={"layout": '[{"views": [{"outline": 3}]}]'})

    assert response.status_code == 422
    assert response.json()["code"] == "INVALID_LAYOUT"


def test_a_rotated_drawing_keeps_its_title_block(tmp_path, view_model):
    rotated = []
    for seed in range(60000, 60040):
        path = generator.generate(seed, str(tmp_path))
        meta = json.loads(Path(path.replace(".dxf", ".labels.json")).read_text(encoding="utf-8"))
        doc = ezdxf.readfile(path)
        if meta["rotation"] % 90 > 5 and any(e.dxf.layer for e in doc.modelspace().query("TEXT")
                                             if "LAMINA" in e.dxf.text):
            rotated.append(doc)
        if len(rotated) == 3:
            break
    assert rotated, "the generator rotates some single sheets"
    for doc in rotated:
        df, meta = FeatureExtractor().extract(doc)
        sheets, view_of = detect(df, meta["texts"], view_model)
        assert len(sheets) == 1 and sheets[0]["code"]
        assert any(v["viewType"] in PLAN_TYPES for v in sheets[0]["views"])


def test_views_do_not_depend_on_the_drawing_unit(project, view_model):
    path, _ = project
    df, meta = FeatureExtractor().extract(ezdxf.readfile(str(path)))
    k = 100.0
    scaled = df.copy()
    scaled["outline"] = [[(x * k, y * k) for x, y in o] for o in df["outline"]]
    for column in ("cx", "cy", "length", "width"):
        scaled[column] = df[column] * k
    scaled["area"] = df["area"] * k * k
    texts = [dict(t, x=t["x"] * k, y=t["y"] * k) for t in meta["texts"]]

    _, metres = detect(df, meta["texts"])
    _, centimetres = detect(scaled, texts)
    assert list(metres) == list(centimetres)


def test_inspect_reads_the_heights_of_sections_schedules_and_details(client):
    path, labels = frozen("sheet_set_50004")
    truth = labels["heights"]
    body = client.post("/v1/drawings/inspect", files=upload(path)).json()
    read = {(s["elementClass"], s["parameter"], s["floorLevel"]): s for s in body["heightSuggestions"]}

    for floor in range(1, truth["floors"] + 1):
        assert read[("COLUMN", "HEIGHT", str(floor))]["value"] == pytest.approx(truth["floor_to_floor"])
    assert read[("WALL", "HEIGHT", None)]["value"] == pytest.approx(truth["floor_to_floor"] - truth["slab_thickness"])
    assert read[("DOOR", "HEIGHT", None)]["value"] == pytest.approx(truth["door_height"])
    assert read[("WINDOW", "HEIGHT", None)]["value"] == pytest.approx(truth["window_height"])
    assert read[("BEAM", "HEIGHT", None)]["value"] == pytest.approx(0.6)
    assert read[("BEAM", "THICKNESS", None)]["value"] == pytest.approx(0.3)
    assert "otras vistas dicen peralte 0.50" in read[("BEAM", "HEIGHT", None)]["evidence"]
    assert read[("COLUMN", "HEIGHT", "1")]["viewTitle"] == "CORTE A-A"


def test_walls_of_the_base_of_a_plumbing_sheet_are_measured_in_architecture(client):
    path, _ = frozen("sheet_set_50004")
    body = client.post("/v1/drawings/analyze", files=upload(path)).json()
    sheet_of = {i: v["sheetCode"] for i, v in enumerate(body["views"])}
    in_plumbing = [e for e in body["elements"] if (sheet_of.get(e["viewIndex"]) or "").startswith("IS")]
    in_architecture = [e for e in body["elements"] if (sheet_of.get(e["viewIndex"]) or "").startswith("A-")]

    moved = [e for e in in_plumbing if e["warning"] and "se metra en las láminas de arquitectura" in e["warning"]]
    assert moved and all(e["elementClass"] == "OTHER" and e["reviewStatus"] == "OK" for e in moved)
    assert {e["alternatives"][0]["elementClass"] for e in moved} <= {"WALL", "DOOR", "WINDOW", "FLOOR"}
    assert any(e["elementClass"] == "WALL" for e in in_architecture)
    assert any(e["elementClass"] in ("TOILET", "SINK", "DRAIN_PIPE", "COLD_WATER_PIPE") for e in in_plumbing)


def test_a_file_of_one_specialty_never_measures_its_base(client):
    path, _ = frozen("plumbing_50011")
    alone = client.post("/v1/drawings/analyze", files=upload(path)).json()
    in_set = client.post("/v1/drawings/analyze", files=upload(path),
                         data={"disciplines": json.dumps(["ARCHITECTURE", "PLUMBING"]),
                               "sheets": json.dumps(["PLUMBING"])}).json()

    walls_alone = sum(e["elementClass"] == "WALL" for e in alone["elements"])
    walls_in_set = sum(e["elementClass"] == "WALL" for e in in_set["elements"])
    assert walls_alone == 0 and walls_in_set == 0
    reasons = [e["warning"] for e in alone["elements"] if e["warning"] and "la IA lo vio como WALL" in e["warning"]]
    assert reasons and all("que este juego no trae" in r for r in reasons)


def test_a_view_without_a_title_starts_as_other_and_a_titled_one_inherits_its_sheet():
    views = [{"title": None, "viewType": "ARCHITECTURE_PLAN"},
             {"title": "PRIMER PISO", "viewType": "ARCHITECTURE_PLAN", "byTitle": True},
             {"title": "PLANTA DE CIMENTACION", "viewType": "FOUNDATION_PLAN", "byTitle": True},
             {"title": "ARQUITECTURA", "viewType": "ELECTRICAL_PLAN"},
             {"title": "CORTE A-A", "viewType": "SECTION", "byTitle": True}]
    assign_roles(views, "ARCHITECTURE")

    assert [v["role"] for v in views] == ["OTHER", "PLAN", "PLAN", "PLAN", "SECTION"]
    assert [v["discipline"] for v in views] == [None, None, "STRUCTURES", None, None]
    assert all("byTitle" not in v and v["role"] in ROLES for v in views)
    alone = [{"title": None, "viewType": "ELECTRICAL_PLAN"}]
    assign_roles(alone, "ELECTRICAL")
    assert alone[0]["role"] == "PLAN"


def test_gas_sheets_are_electrical():
    from core.sheets import code_discipline
    assert code_discipline("IG-01") == "ELECTRICAL"
    assert code_discipline("IS-01") == "PLUMBING"


def test_a_view_outlined_as_an_l_holds_only_what_is_inside_its_vertices(client, project):
    path, _ = project
    inspected = client.post("/v1/drawings/inspect", files=upload(path)).json()
    sheet = inspected["sheets"][0]
    xs = [p[0] for v in sheet["views"] for p in v["outline"]]
    ys = [p[1] for v in sheet["views"] for p in v["outline"]]
    x0, y0, x1, y1 = min(xs), min(ys), max(xs), max(ys)
    xm, ym = (x0 + x1) / 2, (y0 + y1) / 2
    ell = [[x0, y0], [x1, y0], [x1, ym], [xm, ym], [xm, y1], [x0, y1]]
    layout = [{"code": sheet["code"], "discipline": sheet["discipline"],
               "views": [{"title": "L", "role": "PLAN", "outline": ell}]}]
    body = client.post("/v1/drawings/analyze", files=upload(path), data={"layout": json.dumps(layout)}).json()

    def centre(e):
        return (sum(p[0] for p in e["outline"]) / len(e["outline"]), sum(p[1] for p in e["outline"]) / len(e["outline"]))
    placed = [centre(e) for e in body["elements"] if e["viewIndex"] == 0]
    assert placed
    assert not any(x > xm + 0.05 * (x1 - x0) and y > ym + 0.05 * (y1 - y0) for x, y in placed)


def test_alternatives_are_classes_of_the_view_specialty(client):
    from app.pipeline.analyze import OWNER
    path, _ = frozen("sheet_set_50004")
    body = client.post("/v1/drawings/analyze", files=upload(path)).json()
    sheet_of = {i: v["sheetCode"] for i, v in enumerate(body["views"])}
    plumbing = [e for e in body["elements"] if (sheet_of.get(e["viewIndex"]) or "").startswith("IS")
                and not (e["warning"] or "").startswith("Está en")]
    assert plumbing
    for e in plumbing:
        assert all(a["elementClass"] == "OTHER" or OWNER.get(a["elementClass"]) == "PLUMBING"
                   for a in e["alternatives"])


def _seen(element_class):
    return {"elementClass": element_class, "confidence": 0.97, "alternatives": [{"elementClass": "OTHER", "confidence": 0.02}],
            "reviewStatus": "OK", "baseQuantity": 1.0, "baseUnit": "m2", "mappingName": None, "warning": "",
            "sheetCode": "A-01"}


ARCHITECTURE_PLAN = {"discipline": "ARCHITECTURE", "ownDiscipline": False, "title": "PRIMER PISO", "sheetCode": "A-01"}


def test_a_footing_in_an_architecture_plan_is_never_measured_there():
    for present in ({"ARCHITECTURE"}, {"ARCHITECTURE", "STRUCTURES"}):
        e = _seen("FOOTING")
        other_specialty(e, ARCHITECTURE_PLAN, present)
        assert e["elementClass"] == "OTHER" and e["baseQuantity"] == 0.0 and e["reviewStatus"] == "OK"
        assert e["alternatives"][0]["elementClass"] == "FOOTING"
        assert "la IA lo vio como FOOTING" in e["warning"]
    assert "que este juego no trae" in e["warning"] or "se metra en las láminas de estructuras" in e["warning"]


def test_the_columns_and_beams_of_an_architecture_plan_stay_for_their_plaster():
    for element_class in ("COLUMN", "SHEAR_WALL", "BEAM"):
        e = _seen(element_class)
        other_specialty(e, ARCHITECTURE_PLAN, {"ARCHITECTURE"})
        assert e["elementClass"] == element_class and e["baseQuantity"] == 1.0
        assert "solo se metra su tarrajeo" in e["warning"]
    e = _seen("COLUMN")
    other_specialty(e, dict(ARCHITECTURE_PLAN, discipline="PLUMBING"), {"PLUMBING", "STRUCTURES"})
    assert e["elementClass"] == "OTHER"


def test_the_floor_of_a_plan_is_a_code_of_the_list():
    from core.sheets import floor_level
    assert [floor_level(t) for t in ("PLANTA PRIMER PISO", "SEGUNDO PISO", "SEGUNDO SOTANO", "SOTANO", "SEMISOTANO",
                                     "PLANTA AZOTEA", "SEPTIMO PISO", "PLANTA DE TECHOS")] == \
        ["1", "2", "S2", "S1", "SS", "AZ", "7", None]


def test_a_section_with_a_basement_numbers_the_floors_from_the_ground():
    from core.heights import floor_code, ground_index
    levels = [-2.8, 0.15, 2.95, 5.75]
    ground = ground_index(levels)
    assert [floor_code(k - ground) for k in range(len(levels) - 1)] == ["S1", "1", "2"]
    levels = [0.15, 2.95, 5.75]
    assert [floor_code(k - ground_index(levels)) for k in range(len(levels) - 1)] == ["1", "2"]
