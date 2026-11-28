import json
import os
import re

import joblib
import numpy as np
import pandas as pd

from core.features import to_matrix
from training import nb


def main():
    package_path = os.path.join(nb.MODELS, "element_model.joblib")
    package = joblib.load(package_path)
    curve = pd.read_csv(os.path.join(nb.MODELS, "thresholds_curve.csv"))
    old, thresholds = package["thresholds"], nb.choose_thresholds(curve)
    print("Umbrales:", old, "->", thresholds)
    model, classes, features = package["model"], package["classes"], package["columns"]

    def status_share(proba):
        confidence = proba.max(1)
        status = np.where(confidence >= thresholds["ok"], "OK",
                          np.where(confidence >= thresholds["review"], "REVISAR", "DUDOSO"))
        return {s: 100 * float((status == s).mean()) for s in ("OK", "REVISAR", "DUDOSO")}

    df = nb.load_elements()
    X_test, y_test, _ = nb.test_data(df, nb.load_split(), features)
    proba = nb.aligned_proba(model, X_test, classes)
    correct = np.array(classes)[proba.argmax(1)] == y_test
    confidence = proba.max(1)
    test_status = {}
    for name, rows in (("OK", confidence >= thresholds["ok"]),
                       ("REVISAR", (confidence >= thresholds["review"]) & (confidence < thresholds["ok"])),
                       ("DUDOSO", confidence < thresholds["review"])):
        test_status[name] = {"elementos %": 100 * float(rows.mean()),
                             "exactitud %": 100 * float(correct[rows].mean()) if rows.any() else None}
    print("Prueba 20 %:", test_status)
    del df, X_test

    with open(os.path.join(nb.MODELS, "metrics.json"), encoding="utf-8") as fh:
        metrics = json.load(fh)
    extra = pd.read_parquet(os.path.join(nb.DATA, "extra_tests_v2.parquet"))
    by_name = {name: part for name, part in extra.groupby("test_set")}
    for row in metrics["extra_tests"]:
        share = status_share(nb.aligned_proba(model, to_matrix(by_name[row["prueba"]], features), classes))
        row.update({"OK %": share["OK"], "REVISAR %": share["REVISAR"], "DUDOSO %": share["DUDOSO"]})
        print(row["prueba"], {k: round(v, 2) for k, v in share.items()})
    metrics["thresholds"] = thresholds
    metrics["thresholds_revised"] = {"previous": old, "test_status": test_status,
                                     "reason": "OK por debajo de DUDOSO: se eligen por franja (nb.choose_thresholds)"}
    with open(os.path.join(nb.MODELS, "metrics.json"), "w", encoding="utf-8") as fh:
        json.dump(metrics, fh, indent=2, ensure_ascii=False)

    package["thresholds"] = thresholds
    joblib.dump(package, package_path, compress=3)

    card_path = os.path.join(nb.MODELS, "MODEL_CARD.md")
    with open(card_path, encoding="utf-8") as fh:
        card = fh.read()
    card = re.sub(r"## Umbrales de confianza\n.*?\n\n",
                  f"## Umbrales de confianza\nOK desde {thresholds['ok']:.2f}; DUDOSO por debajo de "
                  f"{thresholds['review']:.2f}; REVISAR entre ambos. En la prueba del 20 %: "
                  + ", ".join(f"{k} {v['elementos %']:.2f} % de los elementos"
                              + (f" (acierta el {v['exactitud %']:.2f} %)" if v["exactitud %"] is not None else "")
                              for k, v in test_status.items())
                  + f".\n\nRecalculados con `training/revise_thresholds.py` a partir de `thresholds_curve.csv`, sin "
                  f"reentrenar: el cuaderno había fijado OK desde {old['ok']:.2f} y DUDOSO por debajo de "
                  f"{old['review']:.2f}, con lo que nada iba a revisión.\n\n", card, flags=re.S)
    with open(card_path, "w", encoding="utf-8") as fh:
        fh.write(card)
    print("Actualizados", package_path, "metrics.json y MODEL_CARD.md")


if __name__ == "__main__":
    main()
