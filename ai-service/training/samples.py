import argparse
import colorsys
import json
import os
import tempfile

import ezdxf
import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
from ezdxf.addons.drawing import Frontend, RenderContext
from ezdxf.addons.drawing.config import BackgroundPolicy, ColorPolicy, Configuration
from ezdxf.addons.drawing.matplotlib import MatplotlibBackend

from core.taxonomy import CLASSES
from training import generator

NAMES = {"ARCH": "arquitectura", "STRUCT_FORMWORK": "encofrado", "STRUCT_FOUNDATION": "cimentacion",
         "ELEC": "electricas", "PLUMB": "sanitarias"}


def class_colors(classes):
    out, present = {"OTHER": "#c8c8c8"}, sorted(c for c in classes if c != "OTHER")
    for k, c in enumerate(present):
        r, g, b = colorsys.hsv_to_rgb(k / max(1, len(present)), 0.85, 0.8)
        out[c] = "#%02x%02x%02x" % (int(r * 255), int(g * 255), int(b * 255))
    return out


def render(doc, path, title, legend=None):
    fig = plt.figure(figsize=(16, 11), dpi=110)
    ax = fig.add_axes([0, 0, 1, 0.96] if legend is None else [0, 0, 0.82, 0.96])
    config = Configuration(background_policy=BackgroundPolicy.WHITE, color_policy=ColorPolicy.COLOR_SWAP_BW
                           if legend is None else ColorPolicy.COLOR)
    Frontend(RenderContext(doc), MatplotlibBackend(ax), config=config).draw_layout(doc.modelspace())
    ax.set_title(title, fontsize=11)
    if legend:
        side = fig.add_axes([0.83, 0.05, 0.16, 0.9])
        side.axis("off")
        for k, (name, color) in enumerate(legend.items()):
            side.add_patch(plt.Rectangle((0, 1 - 0.035 * (k + 1)), 0.08, 0.025, color=color))
            side.text(0.12, 1 - 0.035 * (k + 1) + 0.004, name, fontsize=8)
    fig.savefig(path, facecolor="white")
    plt.close(fig)


def colour_by_class(doc, labels):
    colors = class_colors(set(labels.values()))
    for e in doc.modelspace():
        c = labels.get(e.dxf.handle)
        if c is None:
            continue
        e.rgb = tuple(int(colors[c][i:i + 2], 16) for i in (1, 3, 5))
        if e.dxftype() == "INSERT":
            for inner in doc.blocks[e.dxf.name]:
                inner.dxf.color = 0
    return {f"{CLASSES[c][1]}": colors[c] for c in sorted(colors) if c in CLASSES}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("output_dir")
    ap.add_argument("--per-kind", type=int, default=2)
    ap.add_argument("--profile", default="ainnovaq")
    ap.add_argument("--first-seed", type=int, default=300000)
    a = ap.parse_args()
    os.makedirs(a.output_dir, exist_ok=True)
    seed = a.first_seed
    with tempfile.TemporaryDirectory() as folder:
        for kind in generator.SHEET_KINDS:
            for n in range(a.per_kind):
                path = generator.generate(seed, folder, kind=kind, profile=a.profile, with_texts=True)
                with open(path.replace(".dxf", ".labels.json"), encoding="utf-8") as fh:
                    meta = json.load(fh)
                name = f"{NAMES[kind]}_{n + 1}"
                title = f"{NAMES[kind]} · semilla {seed} · perfil {a.profile} · capas {meta['layer_style']}"
                render(ezdxf.readfile(path), os.path.join(a.output_dir, name + ".png"), title)
                doc = ezdxf.readfile(path)
                legend = colour_by_class(doc, meta["labels"])
                render(doc, os.path.join(a.output_dir, name + "_clases.png"), title + " · coloreado por clase", legend)
                print(name, flush=True)
                seed += 1


if __name__ == "__main__":
    main()
