export type Point = [number, number];

export type Box = [number, number, number, number];

export function box(points: Point[]): Box {
  let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
  for (const [x, y] of points) {
    x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
  }
  return [x0, y0, x1, y1];
}

export function pointsAttr(points: Point[]): string {
  return points.map(([x, y]) => `${x.toFixed(3)},${y.toFixed(3)}`).join(" ");
}

export function polylineLength(points: Point[]): number {
  let length = 0;
  for (let i = 1; i < points.length; i++) {
    length += Math.hypot(points[i][0] - points[i - 1][0], points[i][1] - points[i - 1][1]);
  }
  return length;
}

export function area(points: Point[]): number {
  let s = 0;
  for (let i = 0; i < points.length; i++) {
    const [x0, y0] = points[i];
    const [x1, y1] = points[(i + 1) % points.length];
    s += x0 * y1 - x1 * y0;
  }
  return Math.abs(s) / 2;
}

export function insidePolygon([x, y]: Point, polygon: Point[]): boolean {
  let inside = false;
  for (let i = 0, j = polygon.length - 1; i < polygon.length; j = i++) {
    const [xi, yi] = polygon[i];
    const [xj, yj] = polygon[j];
    if (yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi) inside = !inside;
  }
  return inside;
}

export const STEP = 0.01;
export const snap = (v: number) => Math.round(v / STEP) * STEP;
export const snapPoint = ([x, y]: Point): Point => [snap(x), snap(y)];

export function isRectangle(o: Point[]): boolean {
  if (o.length !== 4) return false;
  for (let i = 0; i < 4; i++) {
    const [a, b, c] = [o[i], o[(i + 1) % 4], o[(i + 2) % 4]];
    const u = [b[0] - a[0], b[1] - a[1]], v = [c[0] - b[0], c[1] - b[1]];
    const n = Math.hypot(u[0], u[1]) * Math.hypot(v[0], v[1]);
    if (!n || Math.abs(u[0] * v[0] + u[1] * v[1]) / n > 0.02) return false;
  }
  return true;
}

export function axes(o: Point[]) {
  const u = [o[1][0] - o[0][0], o[1][1] - o[0][1]], v = [o[3][0] - o[0][0], o[3][1] - o[0][1]];
  const a = Math.hypot(u[0], u[1]) || 1, b = Math.hypot(v[0], v[1]) || 1;
  return { u: [u[0] / a, u[1] / a] as Point, v: [v[0] / b, v[1] / b] as Point, a, b };
}

export const rectangleFrom = ([x0, y0]: Point, [x1, y1]: Point): Point[] => [[x0, y0], [x1, y0], [x1, y1], [x0, y1]];

export function moveVertex(before: Point[], i: number, p: Point): Point[] {
  if (!isRectangle(before)) return before.map((q, j) => (j === i ? p : q));
  const { u, v } = axes(before);
  const base = before[0];
  const local = (q: Point) => [(q[0] - base[0]) * u[0] + (q[1] - base[1]) * u[1], (q[0] - base[0]) * v[0] + (q[1] - base[1]) * v[1]];
  const [si, ti] = local(before[i]);
  const [sn, tn] = local(p);
  return before.map((q) => {
    let [sj, tj] = local(q);
    if (Math.abs(sj - si) < 1e-6) sj = sn;
    if (Math.abs(tj - ti) < 1e-6) tj = tn;
    return snapPoint([base[0] + sj * u[0] + tj * v[0], base[1] + sj * u[1] + tj * v[1]]);
  });
}

export const translate = (o: Point[], dx: number, dy: number): Point[] => o.map(([x, y]) => snapPoint([x + dx, y + dy]));

export function resizeRectangle(o: Point[], length: number, width: number): Point[] {
  const { u, v, a, b } = axes(o);
  const [na, nb] = a >= b ? [length, width] : [width, length];
  const cx = o.reduce((s, p) => s + p[0], 0) / 4, cy = o.reduce((s, p) => s + p[1], 0) / 4;
  const corner = (su: number, sv: number): Point =>
    snapPoint([cx + (su * u[0] * na) / 2 + (sv * v[0] * nb) / 2, cy + (su * u[1] * na) / 2 + (sv * v[1] * nb) / 2]);
  return [corner(-1, -1), corner(1, -1), corner(1, 1), corner(-1, 1)];
}

export function sides(o: Point[]): [number, number] {
  if (isRectangle(o)) {
    const { a, b } = axes(o);
    return [Math.max(a, b), Math.min(a, b)];
  }
  const [x0, y0, x1, y1] = box(o);
  return [Math.max(x1 - x0, y1 - y0), Math.min(x1 - x0, y1 - y0)];
}
