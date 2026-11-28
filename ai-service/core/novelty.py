import numpy as np
from scipy.spatial import cKDTree

from .features import to_matrix

NAME_PREFIXES = ("layer_hint_", "block_hint_", "layer_disc_", "txt_")


def shape_columns(columns):
    return [c for c in columns if not c.startswith(NAME_PREFIXES) and c != "layer_is_zero"]


class ShapeNovelty:
    def __init__(self, columns, per_class=1500, quantile=0.99, seed=42):
        self.columns = shape_columns(columns)
        self.per_class, self.quantile, self.seed = per_class, quantile, seed

    def _matrix(self, df):
        X = to_matrix(df, self.columns)
        return ((X - self.centre) / self.scale).astype(np.float32)

    def fit(self, df, y):
        y = np.asarray(y)
        X = to_matrix(df, self.columns)
        self.centre = np.median(X, axis=0)
        spread = np.percentile(X, 75, axis=0) - np.percentile(X, 25, axis=0)
        self.scale = np.where(spread > 1e-9, spread, np.where(X.std(axis=0) > 1e-9, X.std(axis=0), 1.0))
        Z = ((X - self.centre) / self.scale).astype(np.float32)
        rng = np.random.default_rng(self.seed)
        self.examples, self.limits = {}, {}
        for c in np.unique(y):
            idx = np.flatnonzero(y == c)
            if len(idx) > self.per_class:
                idx = rng.choice(idx, self.per_class, replace=False)
            sample = Z[idx]
            self.examples[c] = sample
            if len(sample) >= 3:
                d, _ = cKDTree(sample).query(sample, k=2)
                self.limits[c] = float(np.quantile(d[:, 1], self.quantile))
            else:
                self.limits[c] = np.inf
        self.trees = {}
        return self

    def distance(self, df, predicted):
        Z = self._matrix(df)
        predicted = np.asarray(predicted)
        dist, limit = np.full(len(Z), np.inf), np.full(len(Z), np.inf)
        for c in np.unique(predicted):
            rows = np.flatnonzero(predicted == c)
            if c not in self.examples:
                continue
            if c not in self.trees:
                self.trees[c] = cKDTree(self.examples[c])
            dist[rows] = self.trees[c].query(Z[rows], k=1)[0]
            limit[rows] = self.limits[c]
        return dist, limit

    def ratio(self, df, predicted):
        dist, limit = self.distance(df, predicted)
        return np.where(np.isfinite(limit) & (limit > 0), dist / np.where(limit > 0, limit, 1.0), 0.0)

    def is_new(self, df, predicted, threshold=1.0):
        return self.ratio(df, predicted) > threshold

    def __getstate__(self):
        state = dict(self.__dict__)
        state["trees"] = {}
        return state
