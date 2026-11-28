import { box, type Box } from "./geometry";
import type { DetectedElement } from "./types";

export type RenderWindow = { x0: number; y0: number; x1: number; y1: number; minSize: number };

const MIN_PIXELS = 1.5;
const MARGIN = 0.5;
const ZOOM_STEP = 1.5;

const boxes = new WeakMap<DetectedElement, Box>();

function boxOf(e: DetectedElement): Box {
  let b = boxes.get(e);
  if (!b) {
    b = box(e.outline);
    boxes.set(e, b);
  }
  return b;
}

export function renderWindow([x0, y0, x1, y1]: Box, pixels: number): RenderWindow {
  const mx = (x1 - x0) * MARGIN;
  const my = (y1 - y0) * MARGIN;
  return { x0: x0 - mx, y0: y0 - my, x1: x1 + mx, y1: y1 + my, minSize: ((x1 - x0) / Math.max(pixels, 1)) * MIN_PIXELS };
}

export function stillFits(w: RenderWindow, view: Box, pixels: number): boolean {
  const [x0, y0, x1, y1] = view;
  const size = ((x1 - x0) / Math.max(pixels, 1)) * MIN_PIXELS;
  return x0 >= w.x0 && y0 >= w.y0 && x1 <= w.x1 && y1 <= w.y1 && size < w.minSize * ZOOM_STEP && size > w.minSize / ZOOM_STEP;
}

export function touches(w: RenderWindow, e: DetectedElement): boolean {
  const [x0, y0, x1, y1] = boxOf(e);
  return x1 >= w.x0 && x0 <= w.x1 && y1 >= w.y0 && y0 <= w.y1;
}

export function bigEnough(w: RenderWindow, e: DetectedElement): boolean {
  const [x0, y0, x1, y1] = boxOf(e);
  return Math.max(x1 - x0, y1 - y0) >= w.minSize;
}
