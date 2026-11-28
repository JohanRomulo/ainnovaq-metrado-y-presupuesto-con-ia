import io
import json
import os
import time
import warnings

import joblib
import numpy as np
import pandas as pd
from sklearn.base import BaseEstimator, ClassifierMixin
from sklearn.metrics import (accuracy_score, classification_report, confusion_matrix, f1_score, log_loss,
                             precision_recall_fscore_support)

from core.features import to_matrix

SMOKE = os.environ.get("AINNOVAQ_SMOKE") == "1"
BASE = os.environ.get("AINNOVAQ_BASE", "/content/drive/MyDrive/AINNOVAQ_IA")
DATA = os.path.join(BASE, "data")
RESULTS = os.path.join(BASE, "results")
MODELS = os.path.join(BASE, "models", "v2")
SEED = 42
THREADS = int(os.environ.get("AINNOVAQ_THREADS", os.cpu_count() or 1))


def quick(real, smoke):
    return smoke if SMOKE else real


def load_elements(columns=None, drawings=None):
    filters = [("drawing", "in", list(drawings))] if drawings is not None else None
    df = pd.read_parquet(os.path.join(DATA, "elements_v2.parquet"), columns=columns, filters=filters)
    if SMOKE and drawings is None:
        keep = df.groupby("file_kind")["drawing"].unique().map(lambda d: list(d[:8])).sum()
        df = df[df["drawing"].isin(keep)].reset_index(drop=True)
    return df


def load_split():
    return pd.read_parquet(os.path.join(DATA, "split_v2.parquet"))


def comparison_drawings(split):
    return split.loc[(split["set"] == "train") & split["cv_sample"], "drawing"].tolist()


def load_features():
    with open(os.path.join(DATA, "features_v2.json"), encoding="utf-8") as fh:
        return json.load(fh)


def training_data(df, split, features, sample_only=True):
    train = split[split["set"] == "train"]
    if sample_only:
        train = train[train["cv_sample"]]
    part = df.merge(train[["drawing", "fold"]], on="drawing")
    X = to_matrix(part, features)
    y = part["label"].to_numpy()
    w = sample_weights(y, part["label_is_pure"].to_numpy())
    return X, y, w, part["drawing"].to_numpy(), part["fold"].to_numpy()


def test_data(df, split, features):
    test = df[df["drawing"].isin(split.loc[split["set"] == "test", "drawing"])]
    return to_matrix(test, features), test["label"].to_numpy(), test


def sample_weights(y, pure):
    counts = pd.Series(y).value_counts()
    w = pd.Series(y).map(lambda c: (counts.max() / counts[c]) ** 0.5).to_numpy()
    return w * np.where(pure == 1, 1.0, 0.5)


def metrics(y, pred, proba, classes):
    precision, recall, f1, support = precision_recall_fscore_support(y, pred, labels=classes, zero_division=0)
    return {
        "f1_macro": float(f1_score(y, pred, labels=classes, average="macro", zero_division=0)),
        "f1_weighted": float(f1_score(y, pred, labels=classes, average="weighted", zero_division=0)),
        "accuracy": float(accuracy_score(y, pred)),
        "log_loss": float(log_loss(y, np.clip(proba, 1e-7, 1), labels=classes)) if proba is not None else None,
        "per_class": {c: {"precision": float(p), "recall": float(r), "f1": float(f), "support": int(s)}
                      for c, p, r, f, s in zip(classes, precision, recall, f1, support)},
    }


def confidence_curve(confidence, correct):
    grid = np.round(np.arange(0.30, 1.00, 0.01), 2)
    return pd.DataFrame({"umbral": grid,
                         "cobertura": [(confidence >= t).mean() for t in grid],
                         "exactitud": [correct[confidence >= t].mean() if (confidence >= t).any() else np.nan
                                       for t in grid],
                         "exactitud_franja": [correct[(confidence >= t) & (confidence < t + 0.1)].mean()
                                              if ((confidence >= t) & (confidence < t + 0.1)).any() else np.nan
                                              for t in grid]})


def choose_thresholds(curve, ok_accuracy=0.99, doubtful_accuracy=0.5):
    band = curve.set_index("umbral")["exactitud_franja"]

    def lowest(limit, below):
        chosen = None
        for t in sorted(band.index[band.index < below], reverse=True):
            if pd.notna(band[t]) and band[t] < limit:
                break
            chosen = float(t)
        return chosen

    ok = lowest(ok_accuracy, np.inf)
    ok = 0.95 if ok is None else ok
    review = lowest(doubtful_accuracy, ok)
    return {"ok": ok, "review": ok if review is None else review}


def model_size_mb(model):
    buffer = io.BytesIO()
    joblib.dump(model, buffer, compress=3)
    return buffer.tell() / 1e6


def cross_validate(make_model, X, y, w, folds, uses_weights=True, return_oof=False):
    classes = sorted(set(y))
    per_fold = []
    oof = np.zeros((len(y), len(classes))) if return_oof else None
    for k in sorted(set(folds)):
        train, valid = folds != k, folds == k
        model = make_model()
        t0 = time.time()
        if uses_weights:
            model.fit(X[train], y[train], **fit_weights(model, w[train]))
        else:
            model.fit(X[train], y[train])
        fit_seconds = time.time() - t0
        t0 = time.time()
        proba = aligned_proba(model, X[valid], classes)
        predict_seconds = time.time() - t0
        if return_oof:
            oof[valid] = proba
        pred = np.array(classes)[proba.argmax(1)]
        m = metrics(y[valid], pred, proba, classes)
        m.update({"fold": int(k), "fit_seconds": fit_seconds,
                  "predict_ms_per_1000": 1000 * predict_seconds / max(valid.sum(), 1) * 1000,
                  "rows_train": int(train.sum()), "rows_valid": int(valid.sum())})
        per_fold.append(m)
        print(f"  fold {k}: F1 macro {m['f1_macro']:.4f}  accuracy {m['accuracy']:.4f}  "
              f"({fit_seconds:.0f} s)", flush=True)
    summary = {key: {"mean": float(np.mean([f[key] for f in per_fold])), "std": float(np.std([f[key] for f in per_fold]))}
               for key in ("f1_macro", "f1_weighted", "accuracy", "log_loss", "fit_seconds", "predict_ms_per_1000")}
    summary["per_class_f1"] = {c: float(np.mean([f["per_class"][c]["f1"] for f in per_fold])) for c in classes}
    summary["model_size_mb"] = model_size_mb(model)
    result = {"folds": per_fold, "summary": summary}
    if return_oof:
        result["oof"] = (oof, classes)
    return result


def fit_weights(model, w):
    if hasattr(model, "steps"):
        return {f"{model.steps[-1][0]}__sample_weight": w}
    return {"sample_weight": w}


def aligned_proba(model, X, classes):
    proba = model.predict_proba(X)
    out = np.zeros((len(X), len(classes)))
    index = {c: i for i, c in enumerate(classes)}
    for j, c in enumerate(model.classes_):
        out[:, index[c]] = proba[:, j]
    return out


def save_results(family, name, params, result):
    folder = os.path.join(RESULTS, family)
    os.makedirs(folder, exist_ok=True)
    payload = {"family": family, "name": name, "params": params, "smoke": SMOKE, **result}
    with open(os.path.join(folder, f"{name}.json"), "w", encoding="utf-8") as fh:
        json.dump(payload, fh, indent=2, ensure_ascii=False)
    s = result["summary"]
    print(f"{name}: F1 macro {s['f1_macro']['mean']:.4f} ± {s['f1_macro']['std']:.4f}, "
          f"accuracy {s['accuracy']['mean']:.4f}, {s['fit_seconds']['mean']:.0f} s per fold, "
          f"{s['model_size_mb']:.1f} MB", flush=True)


def load_results():
    rows = []
    if not os.path.isdir(RESULTS):
        return rows
    for family in sorted(os.listdir(RESULTS)):
        folder = os.path.join(RESULTS, family)
        if not os.path.isdir(folder):
            continue
        for name in sorted(os.listdir(folder)):
            if name.endswith(".json") and name != "winner.json":
                with open(os.path.join(folder, name), encoding="utf-8") as fh:
                    rows.append(json.load(fh))
    return rows


def report(y, pred, classes):
    return classification_report(y, pred, labels=classes, zero_division=0, digits=3)


def confusion(y, pred, classes):
    return pd.DataFrame(confusion_matrix(y, pred, labels=classes), index=classes, columns=classes)


class EarlyStoppedLGBM(ClassifierMixin, BaseEstimator):

    def __init__(self, patience=20, final=False, params=None):
        self.patience = patience
        self.final = final
        self.params = params

    def fit(self, X, y, sample_weight=None):
        import lightgbm
        from lightgbm import LGBMClassifier
        from sklearn.model_selection import train_test_split
        index = np.arange(len(y))
        try:
            fit_rows, stop_rows = train_test_split(index, test_size=0.1, random_state=SEED, stratify=y)
        except ValueError:
            fit_rows, stop_rows = train_test_split(index, test_size=0.1, random_state=SEED)
        w = np.ones(len(y)) if sample_weight is None else np.asarray(sample_weight)
        params = dict(self.params or {})
        model = LGBMClassifier(random_state=SEED, n_jobs=THREADS, verbose=-1, **params)
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", category=FutureWarning)
            warnings.filterwarnings("ignore", message=".*eval_set.*")
            model.fit(X[fit_rows], y[fit_rows], sample_weight=w[fit_rows],
                      eval_set=[(X[stop_rows], y[stop_rows])], eval_sample_weight=[w[stop_rows]],
                      callbacks=[lightgbm.early_stopping(self.patience, verbose=False)])
        self.best_iteration_ = int(model.best_iteration_ or params.get("n_estimators", 100))
        if self.final:
            params["n_estimators"] = self.best_iteration_
            model = LGBMClassifier(random_state=SEED, n_jobs=THREADS, verbose=-1, **params)
            model.fit(X, y, sample_weight=w)
        self.model_ = model
        self.classes_ = model.classes_
        return self

    def predict_proba(self, X):
        return self.model_.predict_proba(X)

    def predict(self, X):
        return self.classes_[self.predict_proba(X).argmax(1)]


def make_model(family, params, final=False):
    from sklearn.ensemble import HistGradientBoostingClassifier, RandomForestClassifier
    from sklearn.linear_model import LogisticRegression
    from sklearn.neural_network import MLPClassifier
    from sklearn.pipeline import make_pipeline
    from sklearn.preprocessing import StandardScaler
    from sklearn.tree import DecisionTreeClassifier
    params = dict(params)
    if family == "01_logistic_regression":
        return make_pipeline(StandardScaler(), LogisticRegression(max_iter=quick(500, 30), random_state=SEED,
                                                                  **params))
    if family == "02_decision_tree":
        return DecisionTreeClassifier(random_state=SEED, **params)
    if family == "03_random_forest":
        params["n_estimators"] = quick(params.get("n_estimators", 200), 10)
        return RandomForestClassifier(max_features=params.pop("max_features", "sqrt"), n_jobs=THREADS,
                                      random_state=SEED, **params)
    if family == "04_gradient_boosting" and params.pop("implementation", "lgbm") == "hgb":
        params["max_iter"] = quick(params.get("max_iter", 300), 20)
        return HistGradientBoostingClassifier(random_state=SEED, **params)
    if family == "04_gradient_boosting":
        params["n_estimators"] = quick(params.get("n_estimators", 600), 20)
        return EarlyStoppedLGBM(patience=params.pop("patience", 20), final=final, params=params)
    if family == "05_neural_network":
        params["hidden_layer_sizes"] = tuple(params["hidden_layer_sizes"])
        return make_pipeline(StandardScaler(), MLPClassifier(activation="relu", solver="adam",
                                                             max_iter=quick(60, 3), early_stopping=True,
                                                             validation_fraction=0.1, n_iter_no_change=5,
                                                             random_state=SEED, **params))
    raise ValueError(family)


def search_space(family, params):
    base = dict(params)
    spaces = {
        "01_logistic_regression": {"C": [0.03, 0.1, 0.3, 1.0, 3.0]},
        "02_decision_tree": {"max_depth": [8, 12, 16, 24, None], "min_samples_leaf": [1, 5, 10, 20, 50]},
        "03_random_forest": {"max_depth": [None, 20, 30, 40], "min_samples_leaf": [1, 2, 3, 5],
                             "max_features": ["sqrt", 0.3]},
        "05_neural_network": {"alpha": [1e-5, 1e-4, 1e-3], "learning_rate_init": [5e-4, 1e-3, 2e-3]},
    }
    if family == "04_gradient_boosting" and base.get("implementation") == "hgb":
        space = {"learning_rate": [0.05, 0.1, 0.2], "max_leaf_nodes": [31, 48, 63, 127],
                 "min_samples_leaf": [10, 20, 40], "l2_regularization": [0.0, 1.0, 3.0]}
    elif family == "04_gradient_boosting":
        space = {"learning_rate": [0.03, 0.05, 0.1], "num_leaves": [31, 63, 127], "min_child_samples": [10, 20, 40],
                 "colsample_bytree": [0.6, 0.8, 1.0]}
    else:
        space = spaces[family]
    return base, space


def exportable(model):
    return model.model_ if isinstance(model, EarlyStoppedLGBM) else model


def classifier_of(model):
    return model.steps[-1][1] if hasattr(model, "steps") else model


def export_onnx(model, n_features, path):
    import numpy as np
    from onnx import save_model
    if isinstance(model, EarlyStoppedLGBM):
        model = model.model_
    estimator = classifier_of(model)
    if type(estimator).__name__ == "LGBMClassifier" and not hasattr(model, "steps"):
        from onnxmltools import convert_lightgbm
        from onnxmltools.convert.common.data_types import FloatTensorType
        onnx_model = convert_lightgbm(model, initial_types=[("input", FloatTensorType([None, n_features]))],
                                      zipmap=False, target_opset=15)
    else:
        from skl2onnx import to_onnx
        onnx_model = to_onnx(model, np.zeros((1, n_features), dtype=np.float32),
                             options={id(estimator): {"zipmap": False}}, target_opset=15)
    save_model(onnx_model, path)
    return path


def onnx_probabilities(path, X):
    import numpy as np
    import onnxruntime as ort
    session = ort.InferenceSession(path, providers=["CPUExecutionProvider"])
    outputs = session.run(None, {session.get_inputs()[0].name: X.astype(np.float32)})
    return outputs[1]
