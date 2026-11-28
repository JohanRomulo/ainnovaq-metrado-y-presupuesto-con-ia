import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.pipeline.compare import compare


def el(id, handles, geometry, cls="WALL", outline=None):
    e = {"id": id, "elementClass": cls, "handles": handles, "geometryHash": geometry}
    if outline is not None:
        e["outline"] = outline
    return e


def box(x, y, w=0.9, h=0.9):
    return [[x, y], [x + w, y], [x + w, y + h], [x, y + h]]


def by_current(result):
    return {p["currentId"]: p for p in result["pairs"]}


def test_same_handles_are_the_same_element_and_the_geometry_tells_whether_it_changed():
    previous = [el("p1", ["1A", "1B"], "g1"), el("p2", ["2A"], "g2")]
    current = [el("c1", ["1B", "1A"], "g1"), el("c2", ["2A"], "g2-moved")]
    pairs = by_current(compare(previous, current))
    assert pairs["c1"] == {"previousId": "p1", "currentId": "c1", "changeStatus": "UNCHANGED", "matchedBy": "HANDLES"}
    assert pairs["c2"]["changeStatus"] == "MODIFIED"


def test_a_copied_file_with_new_handles_is_matched_by_geometry():
    previous = [el("p1", ["1A"], "g1", "COLUMN"), el("p2", ["2A"], "g1", "WALL")]
    current = [el("c1", ["9F"], "g1", "WALL")]
    pairs = by_current(compare(previous, current))
    assert pairs["c1"]["previousId"] == "p2"
    assert pairs["c1"]["matchedBy"] == "GEOMETRY"


def test_an_edited_element_keeps_most_of_its_handles():
    previous = [el("p1", ["1", "2", "3"], "g1")]
    current = [el("c1", ["1", "2", "4"], "g9"), el("c2", ["7"], "g7")]
    result = compare(previous, current)
    pairs = by_current(result)
    assert pairs["c1"]["changeStatus"] == "MODIFIED" and pairs["c1"]["matchedBy"] == "HANDLES_PARTIAL"
    assert pairs["c2"] == {"previousId": None, "currentId": "c2", "changeStatus": "NEW", "matchedBy": None}
    assert result["removed"] == []


def test_elements_of_the_previous_version_not_paired_are_removed():
    result = compare([el("p1", ["1"], "g1"), el("p2", ["2"], "g2")], [el("c1", ["1"], "g1")])
    assert result["removed"] == ["p2"]


def test_equal_handles_of_a_renumbered_file_are_not_trusted():
    previous = [el("p1", ["1A"], "g1", outline=box(0, 0, 4, 0.15)), el("p2", ["2A"], "g2", outline=box(0, 5, 4, 0.15))]
    current = [el("c1", ["2A"], "g1", outline=box(0, 0, 4, 0.15)), el("c2", ["1A"], "g2", outline=box(0, 5, 4, 0.15))]
    pairs = by_current(compare(previous, current))
    assert (pairs["c1"]["previousId"], pairs["c1"]["matchedBy"]) == ("p1", "GEOMETRY")
    assert (pairs["c2"]["previousId"], pairs["c2"]["matchedBy"]) == ("p2", "GEOMETRY")


def test_a_symbol_moved_in_a_copied_file_is_found_by_its_outline():
    previous = [el("p1", ["1A"], "g1", "DOOR", box(2, 2)), el("p2", ["2A"], "g2", "DOOR", box(8, 2))]
    current = [el("c1", ["F1"], "g9", "DOOR", box(2.5, 2.4)), el("c2", ["F2"], "g2", "DOOR", box(8, 2)),
               el("c3", ["F3"], "g7", "DOOR", box(12, 6))]
    result = compare(previous, current)
    pairs = by_current(result)
    assert pairs["c1"] == {"previousId": "p1", "currentId": "c1", "changeStatus": "MODIFIED", "matchedBy": "OUTLINE"}
    assert pairs["c3"]["changeStatus"] == "NEW" and result["removed"] == []


def test_a_drawing_moved_as_a_whole_is_aligned_first():
    shapes = [("COLUMN", box(0, 0, 0.25, 0.5)), ("COLUMN", box(4, 0, 0.25, 0.5)), ("COLUMN", box(0, 6, 0.25, 0.5)),
              ("DOOR", box(2, 0)), ("WALL", box(0, 3, 4, 0.15))]
    previous = [el(f"p{k}", [f"{k}A"], f"g{k}", c, o) for k, (c, o) in enumerate(shapes)]
    current = [el(f"c{k}", [f"N{k}"], f"moved{k}", c, [[x + 25, y + 1] for x, y in o])
               for k, (c, o) in enumerate(shapes)]
    result = compare(previous, current)
    assert result["offset"] == [25.0, 1.0]
    assert all(p["changeStatus"] == "UNCHANGED" and p["previousId"] == "p" + p["currentId"][1:]
               for p in result["pairs"])


def test_generated_versions_in_a_new_file_are_paired(tmp_path):
    from training.evaluate_versions import evaluate_one
    row = evaluate_one((50003, False, True))
    assert row["paired_right"] >= 0.98 * row["elements"]
    assert row.get("added", 0) == row.get("added_new", 0)


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        yield c


def test_compare_endpoint_uses_the_outlines(client):
    body = {"previous": [el("10", ["1A"], "g1", "DOOR", box(2, 2))],
            "current": [el("20", ["F1"], "g9", "DOOR", box(2.5, 2.4))]}
    pairs = client.post("/v1/drawings/compare", json=body).json()["pairs"]
    assert pairs == [{"previousId": "10", "currentId": "20", "changeStatus": "MODIFIED", "matchedBy": "OUTLINE"}]


def test_compare_endpoint(client):
    body = {"previous": [el("10", ["1A"], "g1")], "current": [el("20", ["1A"], "g1"), el("21", ["3C"], "g3")]}
    response = client.post("/v1/drawings/compare", json=body)
    assert response.status_code == 200
    assert {p["currentId"]: p["changeStatus"] for p in response.json()["pairs"]} == {"20": "UNCHANGED", "21": "NEW"}
