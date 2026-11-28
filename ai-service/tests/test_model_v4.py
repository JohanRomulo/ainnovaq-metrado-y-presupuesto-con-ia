from pathlib import Path

import pytest

from app.main import VIEW_MODEL_PATH
from app.pipeline.analyze import analyze_document
from app.pipeline.drawing_file import read_document
from core.inference import UNKNOWN, load_model
from core.taxonomy import CLASSES

import joblib

SERVICE = Path(__file__).resolve().parent.parent
V4 = SERVICE / "models" / "v4"
DATA = Path(__file__).resolve().parent / "data"


@pytest.fixture(scope="module")
def models():
    return load_model(V4), joblib.load(VIEW_MODEL_PATH)


def test_the_folder_of_v4_loads_one_model_per_specialty(models):
    model, _ = models
    assert set(model["by_specialty"]) == {"STRUCTURES", "ARCHITECTURE", "PLUMBING", "ELECTRICAL"}
    assert model["version"].startswith("v4")
    for package in model["by_specialty"].values():
        assert {"ok", "review", "unknown", "novelty"} <= set(package["thresholds"])


@pytest.fixture(scope="module")
def analysis(models):
    model, view_model = models
    return analyze_document(read_document(DATA / "sheet_set_50004.dxf"), model, view_model=view_model)


def test_each_element_has_a_class_of_its_view_specialty_or_other(analysis):
    elements = analysis["elements"]
    assert elements and analysis["modelVersion"].startswith("v4")
    for e in elements:
        assert e["elementClass"] in CLASSES or e["elementClass"] == UNKNOWN
        assert e["reviewStatus"] in ("OK", "REVIEW", "DOUBTFUL", UNKNOWN)


def test_an_unknown_element_is_not_measured_and_says_what_the_ai_thought(analysis):
    unknown = [e for e in analysis["elements"] if e["elementClass"] == UNKNOWN]
    for e in unknown:
        assert e["reviewStatus"] == UNKNOWN and e["unknownGroup"]
        assert e["baseQuantity"] == 0.0 and e["baseUnit"] is None
        assert e["alternatives"][0]["elementClass"] in CLASSES
        assert "clasifícalo" in e["warning"]
    known = [e for e in analysis["elements"] if e["elementClass"] != UNKNOWN]
    assert all(e["unknownGroup"] is None for e in known)


def test_the_base_of_a_plumbing_sheet_is_never_measured_there(models):
    model, view_model = models
    doc = read_document(DATA / "plumbing_50011.dxf")
    alone = analyze_document(doc, model, view_model=view_model)
    in_set = analyze_document(read_document(DATA / "plumbing_50011.dxf"), model, view_model=view_model,
                              disciplines=["ARCHITECTURE", "PLUMBING"])
    walls_alone = sum(e["elementClass"] == "WALL" for e in alone["elements"])
    walls_in_set = sum(e["elementClass"] == "WALL" for e in in_set["elements"])
    assert walls_alone == 0 and walls_in_set == 0
    seen = [e for e in alone["elements"] if e["warning"] and "la IA lo vio como WALL" in e["warning"]]
    assert seen and all(e["elementClass"] == "OTHER" and e["baseQuantity"] == 0 for e in seen)
