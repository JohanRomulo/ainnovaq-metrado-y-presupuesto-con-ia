import json
from pathlib import Path

from core.taxonomy import CLASSES, MODEL_CLASSES, MODEL_OUTPUT

REFERENCE = Path(__file__).resolve().parents[2] / "docs" / "clases.json"


def test_the_classes_are_the_reference_list():
    reference = json.loads(REFERENCE.read_text(encoding="utf-8"))["classes"]
    assert {c["code"]: (c["discipline"], c["name"]) for c in reference} == CLASSES


def test_every_output_of_the_model_is_a_class_of_the_system():
    assert {MODEL_OUTPUT.get(c, c) for c in MODEL_CLASSES} <= set(CLASSES)
