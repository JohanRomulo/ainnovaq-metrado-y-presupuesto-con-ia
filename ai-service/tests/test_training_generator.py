import json
from pathlib import Path

import ezdxf
import pytest

from core.features import FeatureExtractor
from training import generator
from training.build_dataset import label_drawing
from training.generator import PLAN_VIEW
from training.sheet_set import generate_sheet_set
from training.versions import element_changes, make_version_pair

PLAN_TYPES = set(PLAN_VIEW.values())


def meta_of(path):
    return json.loads(Path(path.replace(".dxf", ".labels.json")).read_text(encoding="utf-8"))


def test_every_entity_of_a_view_that_is_not_a_plan_is_labelled_other(tmp_path):
    for seed in range(20):
        meta = meta_of(generate_sheet_set(seed, str(tmp_path)))
        for handle, view in meta["entity_views"].items():
            if meta["views"][view]["view_type"] not in PLAN_TYPES:
                assert meta["labels"][handle] == "OTHER"


def test_sheet_sets_have_framed_sheets_with_code_scale_and_views(tmp_path):
    kinds = set()
    for seed in range(15):
        path = generate_sheet_set(seed, str(tmp_path))
        meta = meta_of(path)
        assert 2 <= len(meta["sheets"]) <= 7
        for sheet in meta["sheets"]:
            assert sheet["code"].split("-")[0] in ("A", "E", "IE", "IS", "IG")
            assert sheet["scale"] in ("1:50", "1:75", "1:100", "1:125")
            x0, y0, x1, y1 = sheet["frame"]
            for view in sheet["views"]:
                box = meta["views"][view].get("box")
                if box:
                    assert x0 - 1e-6 <= box[0] and box[2] <= x1 + 1e-6, (seed, sheet["code"], view)
            kinds.update(meta["views"][v]["view_type"] for v in sheet["views"])
        assert meta["heights"]["floor_to_floor"] > 2
        assert len(FeatureExtractor().extract(path)[0]) > 0
    assert {"ARCHITECTURE_PLAN", "SECTION", "DETAIL", "SCHEDULE_LEGEND"} <= kinds


def test_architecture_plans_have_floors(tmp_path):
    floors = 0
    for seed in range(30):
        meta = meta_of(generator.generate(seed, str(tmp_path), kind="ARCH"))
        floors += sum(1 for c in meta["labels"].values() if c == "FLOOR")
    assert floors > 0


@pytest.mark.parametrize("mode", ["single", "multi", "sheet_set"])
def test_the_dataset_rows_know_their_view(tmp_path, mode):
    df, views = label_drawing((7, str(tmp_path), {"mode": mode}))
    assert len(df) > 0
    assert df["file_kind"].eq(mode).all()
    assert df["view_type"].notna().mean() > 0.5
    assert not {"handles", "outline"} & set(df.columns)
    assert len(views) == df["view_index"].nunique()
    assert views["view_type"].isin(set(df["view_type"].dropna())).all()
    assert {"width", "kw_section", "frac_line_pair", "hint_structure"} <= set(views.columns)


def test_a_scaled_drawing_has_bigger_elements(tmp_path):
    normal, _ = label_drawing((5, str(tmp_path), {"mode": "single", "kind": "ARCH"}))
    scaled, _ = label_drawing((5, str(tmp_path), {"mode": "single", "kind": "ARCH", "scale": 1.5}))
    blocks = lambda df: df[(df["candidate_type"] == "BLOCK") & (df["label"] != "WINDOW")]
    assert len(blocks(normal)) == len(blocks(scaled))
    assert abs(blocks(scaled)["length"].sum() / blocks(normal)["length"].sum() - 1.5) < 0.01


@pytest.mark.parametrize("new_handles", [False, True])
def test_a_second_version_follows_its_truth(tmp_path, new_handles):
    v1, v2, truth_path = make_version_pair(11, str(tmp_path), new_handles=new_handles)
    truth = json.loads(Path(truth_path).read_text(encoding="utf-8"))
    old = {e.dxf.handle: e for e in ezdxf.readfile(v1).modelspace()}
    new = {e.dxf.handle: e for e in ezdxf.readfile(v2).modelspace()}
    states = [t["status"] for t in truth["entities"].values()]

    assert "REMOVED" in states and "MODIFIED" in states and truth["added"]
    for handle, t in truth["entities"].items():
        if t["status"] == "REMOVED":
            assert t["v2_handle"] is None
        else:
            assert new[t["v2_handle"]].dxftype() == old[handle].dxftype()
        if t["status"] == "UNCHANGED" and old[handle].dxftype() == "INSERT":
            assert new[t["v2_handle"]].dxf.insert.isclose(old[handle].dxf.insert)
    assert set(truth["labels_v2"]) == set(new)
    if new_handles:
        assert any(h != t["v2_handle"] for h, t in truth["entities"].items() if t["v2_handle"])
    changes = element_changes(truth, [h for h, t in truth["entities"].items()])
    assert set(changes.values()) >= {"UNCHANGED", "REMOVED", "MODIFIED"}


from core.taxonomy import CLASSES
from training.build_dataset import by_specialty


def test_every_class_of_annex_b_is_drawn(tmp_path):
    drawn = set()
    for kind in generator.SHEET_KINDS:
        for seed in range(4):
            for profile in ("ainnovaq", "general"):
                meta = meta_of(generator.generate(seed, str(tmp_path), kind=kind, profile=profile, boost=True))
                drawn.update(meta["labels"].values())
    assert drawn == set(CLASSES)


def test_the_ainnovaq_profile_draws_as_the_firm(tmp_path):
    for seed in range(15):
        dw = generator.Drawing(seed, kind="ARCH", profile="ainnovaq")
        bld = generator.Building(dw.r, dw.profile)
        assert dw.s == 1.0 and dw.ang == 0.0 and dw.plot_scale == 50
        assert 0.06 <= dw.text_height <= 0.18
        assert {t for _, _, t, _ in bld.walls} <= {0.10, 0.15, 0.20, 0.25}
        assert bld.W <= 12 + 6.0
        assert all((min(w, h), max(w, h)) in generator.AINNOVAQ_COLUMNS or k in bld.shear_wall_ids
                   for k, (_, _, w, h) in bld.columns.items())


def test_ainnovaq_block_names_look_typed_at_random(tmp_path):
    dw = generator.Drawing(1, kind="ELEC", profile="ainnovaq", block_style="gibberish")
    names = [dw.block_name("OUTLET", 0) for _ in range(30)]
    assert not any("TOMA" in n.upper() for n in names)


def test_the_symbol_library_replaces_the_own_symbols_except_the_excluded_project(tmp_path, monkeypatch):
    library = tmp_path / "simbolos.json"
    circle = {"type": "CIRCLE", "c": [0, 0], "r": 0.123}
    library.write_text(json.dumps({"symbols": [{"project": "p1", "elementClass": "OUTLET", "entities": [circle]}]}))
    monkeypatch.setenv(generator.SYMBOLS_ENV, str(library))

    def outlet_radii(exclude):
        monkeypatch.setenv(generator.EXCLUDE_ENV, exclude)
        monkeypatch.setattr(generator, "_library", None)
        dw = generator.Drawing(3, kind="ELEC", profile="ainnovaq")
        dw.symbols = generator.symbol_library()
        name = dw.block("OUTLET", 0, generator.outlet_symbol(0))
        return {round(e.dxf.radius, 3) for e in dw.doc.blocks[name] if e.dxftype() == "CIRCLE"}

    assert outlet_radii("") == {0.123}
    assert 0.123 not in outlet_radii("p1")
    monkeypatch.setattr(generator, "_library", None)


def test_a_cut_view_loses_what_is_beyond_its_edge(tmp_path):
    dw = generator.Drawing(8, kind="ARCH", profile="ainnovaq")
    bld = generator.Building(dw.r, dw.profile)
    generator.draw_plan(dw, bld, "ARCH")
    before = len(dw.labels)
    generator.clip_view(dw, bld)
    handles = {e.dxf.handle for e in dw.msp}
    assert len(dw.labels) < before
    assert set(dw.labels) <= handles


def test_each_specialty_keeps_its_classes_and_the_rest_is_other(tmp_path):
    df, _ = label_drawing((5, str(tmp_path), {"mode": "sheet_set"}))
    data = by_specialty(df)
    assert set(data["specialty"]) <= {"STRUCTURES", "ARCHITECTURE", "PLUMBING", "ELECTRICAL"}
    for specialty, label in zip(data["specialty"], data["label"]):
        assert label == "OTHER" or CLASSES[label][0] == specialty
    installations = data[data["specialty"].isin(["PLUMBING", "ELECTRICAL"])]
    assert not installations["label"].eq("WALL").any()
