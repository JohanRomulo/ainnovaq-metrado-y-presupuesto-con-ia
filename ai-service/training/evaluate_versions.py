import json
import os
import sys
import tempfile
from collections import Counter
from multiprocessing import Pool

import ezdxf
import joblib

from app.pipeline.analyze import analyze_document
from app.pipeline.compare import compare
from training.evaluate_views import FIRST_SEED, HERE, VIEW_MODEL
from training.versions import element_changes, make_version_pair

ELEMENT_MODEL = os.path.join(HERE, "models", "v2", "element_model.joblib")
_state = {}


def kept(elements):
    return [{"id": e["id"], "elementClass": e["elementClass"], "handles": e["handles"],
             "geometryHash": e["geometryHash"], "outline": e["outline"]}
            for e in elements if e["elementClass"] != "OTHER" or e["reviewStatus"] != "OK"]


def outline_key(e):
    return tuple(sorted((round(x, 2), round(y, 2)) for x, y in e["outline"]))


def evaluate_one(args):
    seed, sheet_set, new_handles = args
    if not _state:
        _state["model"] = joblib.load(ELEMENT_MODEL)
        _state["view_model"] = joblib.load(VIEW_MODEL)
    with tempfile.TemporaryDirectory() as folder:
        v1, v2, truth_path = make_version_pair(seed, folder, sheet_set=sheet_set, new_handles=new_handles)
        with open(truth_path, encoding="utf-8") as fh:
            truth = json.load(fh)
        previous = kept(analyze_document(ezdxf.readfile(v1), _state["model"], view_model=_state["view_model"])
                        ["elements"])
        current = kept(analyze_document(ezdxf.readfile(v2), _state["model"], view_model=_state["view_model"])
                       ["elements"])
    result = compare(previous, current)
    pair_of = {p["previousId"]: p for p in result["pairs"] if p["previousId"]}
    removed = set(result["removed"])
    v2_owner = {}
    for e in current:
        for h in e["handles"]:
            v2_owner[h] = e["id"]
    expected = element_changes(truth, [";".join(e["handles"]) for e in previous])
    by_id = {e["id"]: e for e in current}
    rows = Counter()
    for e in previous:
        status = expected[";".join(e["handles"])]
        mapped = [truth["entities"].get(h, {}).get("v2_handle") for h in e["handles"]]
        owners = Counter(v2_owner[h] for h in mapped if h in v2_owner)
        true_pair = owners.most_common(1)[0][0] if owners else None
        if status == "REMOVED" or true_pair is None:
            got_right = e["id"] in removed
            got_status = "REMOVED" if e["id"] in removed else pair_of[e["id"]]["changeStatus"]
            status = "REMOVED"
        else:
            got = pair_of.get(e["id"])
            got_right = got is not None and (got["currentId"] == true_pair
                                             or outline_key(by_id[got["currentId"]]) == outline_key(by_id[true_pair]))
            got_status = got["changeStatus"] if got else "REMOVED"
            if status == "MODIFIED" and got_status == "UNCHANGED" and outline_key(e) == outline_key(by_id[true_pair]):
                status = "UNCHANGED"
        rows["elements"] += 1
        rows["paired_right"] += got_right
        rows["status_right"] += got_status == status
        rows[f"expected_{status}"] += 1
        rows[f"right_{status}"] += got_right and got_status == status
    added = set(truth["added"])
    for e in current:
        if set(e["handles"]) & added and not set(e["handles"]) - added:
            rows["added"] += 1
            rows["added_new"] += any(p["currentId"] == e["id"] and p["changeStatus"] == "NEW"
                                     for p in result["pairs"])
    rows.update(Counter(f"matched_by_{p['matchedBy']}" for p in result["pairs"]))
    return {"kind": "sheet_set" if sheet_set else "single", "new_handles": new_handles, **rows}


def summarize(rows):
    out = {}
    for new_handles in (False, True):
        part = [r for r in rows if r["new_handles"] == new_handles]
        total = Counter()
        for r in part:
            total.update({k: v for k, v in r.items() if isinstance(v, int) and not isinstance(v, bool)})
        s = {"pairs": len(part), "elements": total["elements"],
             "paired_right": total["paired_right"] / max(1, total["elements"]),
             "status_right": total["status_right"] / max(1, total["elements"]),
             "added_marked_new": total["added_new"] / max(1, total["added"]) if total["added"] else None}
        for status in ("UNCHANGED", "MODIFIED", "REMOVED"):
            if total[f"expected_{status}"]:
                s[status] = {"elements": total[f"expected_{status}"],
                             "right": total[f"right_{status}"] / total[f"expected_{status}"]}
        s["matched_by"] = {k.replace("matched_by_", ""): v for k, v in total.items() if k.startswith("matched_by_")}
        out["new_handles" if new_handles else "same_handles"] = s
    return out


def main():
    pairs = int(sys.argv[1]) if len(sys.argv) > 1 else 20
    processes = int(sys.argv[2]) if len(sys.argv) > 2 else 2
    jobs = [(FIRST_SEED + k, k % 2 == 1, k % 4 >= 2) for k in range(pairs)]
    with Pool(processes) as pool:
        rows = pool.map(evaluate_one, jobs)
    summary = summarize(rows)
    os.makedirs(os.path.join(HERE, "results"), exist_ok=True)
    with open(os.path.join(HERE, "results", "versions_comparison.json"), "w", encoding="utf-8") as fh:
        json.dump(summary, fh, indent=2)
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
