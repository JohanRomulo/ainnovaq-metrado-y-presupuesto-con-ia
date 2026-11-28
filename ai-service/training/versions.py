import json
import os
import random

import ezdxf
from ezdxf.addons import Importer

from training.generator import generate
from training.sheet_set import generate_sheet_set


def make_version_pair(seed, folder, sheet_set=False, new_handles=None, **options):
    v1_path = (generate_sheet_set if sheet_set else generate)(seed, folder, **options)
    with open(v1_path.replace(".dxf", ".labels.json"), encoding="utf-8") as fh:
        meta = json.load(fh)
    labels = meta["labels"]
    doc = ezdxf.readfile(v1_path)
    r = random.Random(f"version-{seed}")
    new_handles = r.random() < 0.4 if new_handles is None else new_handles
    unit = meta["unit_scale"]
    msp = doc.modelspace()

    measured = [e for e in msp if labels.get(e.dxf.handle, "OTHER") != "OTHER"]
    inserts = [e for e in measured if e.dxftype() == "INSERT"]
    wall_lines = [e for e in measured if e.dxftype() == "LINE" and labels[e.dxf.handle] == "WALL"]
    columns = [e for e in measured if e.dxftype() == "LWPOLYLINE" and labels[e.dxf.handle] == "COLUMN"]
    r.shuffle(inserts)
    status = {e.dxf.handle: "UNCHANGED" for e in msp}

    removed = inserts[: r.randint(1, 3)]
    moved = inserts[len(removed): len(removed) + r.randint(1, 3)]
    for e in removed:
        status[e.dxf.handle] = "REMOVED"
        msp.delete_entity(e)
    for e in moved:
        dx, dy = r.choice([-1, 1]) * r.uniform(0.3, 1.0) * unit, r.choice([-1, 1]) * r.uniform(0.3, 1.0) * unit
        e.translate(dx, dy, 0)
        status[e.dxf.handle] = "MODIFIED"
    for e in r.sample(wall_lines, k=min(len(wall_lines), r.randint(0, 2))):
        start, end = e.dxf.start, e.dxf.end
        direction = (end - start).normalize()
        e.dxf.end = end + direction * r.uniform(-0.5, 0.5) * unit
        status[e.dxf.handle] = "MODIFIED"
    added_labels = {}
    unchanged_inserts = inserts[len(removed) + len(moved):]
    sources = r.sample(unchanged_inserts, k=min(1, len(unchanged_inserts)))
    sources += r.sample(columns, k=min(len(columns), r.randint(0, 1)))
    for source in sources:
        copy = source.copy()
        copy.translate(r.uniform(2, 4) * unit, r.uniform(2, 4) * unit, 0)
        msp.add_entity(copy)
        added_labels[copy.dxf.handle] = labels[source.dxf.handle]

    if new_handles:
        doc, handle_map = copy_to_new_file(doc)
    else:
        handle_map = {h: h for h in list(status) + list(added_labels) if status.get(h) != "REMOVED"}

    v2_path = v1_path.replace(".dxf", "_v2.dxf")
    doc.saveas(v2_path)
    truth = {"new_handles": new_handles,
             "entities": {h: {"status": s, "v2_handle": handle_map.get(h)} for h, s in status.items()},
             "added": [handle_map[h] for h in added_labels],
             "labels_v2": {handle_map[h]: labels.get(h, "OTHER") for h in status if status[h] != "REMOVED"}}
    truth["labels_v2"].update({handle_map[h]: c for h, c in added_labels.items()})
    truth_path = v1_path.replace(".dxf", ".versions.json")
    with open(truth_path, "w", encoding="utf-8") as fh:
        json.dump(truth, fh)
    return v1_path, v2_path, truth_path


def copy_to_new_file(doc):
    source = list(doc.modelspace())
    target = ezdxf.new(doc.dxfversion, setup=True)
    target.header["$INSUNITS"] = doc.header.get("$INSUNITS", 0)
    importer = Importer(doc, target)
    importer.import_modelspace()
    importer.finalize()
    copied = list(target.modelspace())
    if len(copied) != len(source) or any(a.dxftype() != b.dxftype() for a, b in zip(source, copied)):
        raise RuntimeError("The importer did not copy the model space one to one")
    return target, {a.dxf.handle: b.dxf.handle for a, b in zip(source, copied)}


def element_changes(truth, v1_candidates):
    result = {}
    for handles in v1_candidates:
        states = {truth["entities"].get(h, {}).get("status", "UNCHANGED") for h in handles.split(";")}
        if states == {"REMOVED"}:
            result[handles] = "REMOVED"
        elif states - {"UNCHANGED"}:
            result[handles] = "MODIFIED"
        else:
            result[handles] = "UNCHANGED"
    return result


if __name__ == "__main__":
    import sys
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    print(make_version_pair(int(sys.argv[2]) if len(sys.argv) > 2 else 0, out))
