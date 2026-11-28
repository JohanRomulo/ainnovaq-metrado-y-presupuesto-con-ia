import argparse
import tempfile
from collections import Counter

import pandas as pd

from training.build_dataset import label_drawing
from training.generator import SHEET_KINDS

REAL = {"WALL": "0.15 (dominante), 0.25, 0.10, 0.20", "BEAM": "0.25, 0.20, 0.15",
        "COLUMN": "0.25x0.50, 0.30x0.50, 0.25x0.25, 0.15x0.25, 0.25x0.40", "DOOR": "0.94, 0.74, 0.64, 0.84",
        "FOOTING": "0.80-1.00 x 1.60-2.30"}


def measures(df):
    out = {}
    for element in ("WALL", "BEAM"):
        values = df.loc[(df["label"] == element) & (df["candidate_type"] == "LINE_PAIR"), "pair_gap"]
        out[element] = Counter(values[(values >= 0.05) & (values <= 0.6)].round(2))
    radii = df.loc[(df["label"] == "DOOR") & (df["candidate_type"] == "ARC"), "radius"]
    out["DOOR"] = Counter(radii[(radii >= 0.5) & (radii <= 1.6)].round(2))
    for element in ("COLUMN", "FOOTING"):
        shapes = df[(df["label"] == element) & df["candidate_type"].isin(["CLOSED_POLYLINE", "HATCH"])]
        out[element] = Counter(f"{min(w, l):.2f}x{max(w, l):.2f}" for w, l in zip(shapes["width"], shapes["length"]))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--drawings", type=int, default=60)
    ap.add_argument("--profile", default="ainnovaq")
    a = ap.parse_args()
    parts = []
    with tempfile.TemporaryDirectory() as folder:
        for k in range(a.drawings):
            kind = SHEET_KINDS[k % len(SHEET_KINDS)]
            df, _ = label_drawing((400000 + k, folder, {"mode": "single", "kind": kind, "profile": a.profile,
                                                        "layer_style": "descriptive"}))
            parts.append(df)
    found = measures(pd.concat(parts, ignore_index=True))
    print("| Elemento | Planos reales (§5.5) | Sintético, lo más frecuente (veces) |")
    print("|---|---|---|")
    for element, counts in found.items():
        top = ", ".join(f"{v} ({n})" for v, n in counts.most_common(5))
        print(f"| {element} | {REAL[element]} | {top} |")


if __name__ == "__main__":
    main()
