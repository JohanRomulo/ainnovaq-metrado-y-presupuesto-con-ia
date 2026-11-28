import { create } from "zustand";

import { area, type Point, polylineLength, sides } from "./geometry";
import { LINEAR_CLASSES } from "./labels";
import type { Workspace } from "./types";

export type Shape = "rect" | "polygon" | "line" | "point";

export const POINT_CLASSES = new Set([
  "OUTLET", "SWITCH", "LIGHT_POINT", "PANEL_BOARD", "SPECIAL_OUTLET", "COMMUNICATIONS", "DOORBELL", "GROUNDING", "GAS_POINT",
  "TOILET", "BIDET", "SINK", "KITCHEN_SINK", "SHOWER", "URINAL", "FLOOR_DRAIN", "CLEANOUT_BOX", "THREADED_CLEANOUT", "VALVE",
  "WATER_HEATER", "VENT_PIPE",
]);

export const SHAPES: Record<Shape, { name: string; hint: string }> = {
  rect: { name: "Rectángulo", hint: "Arrastra de una esquina a la opuesta." },
  polygon: { name: "Polígono", hint: "Clic en cada vértice; doble clic o Enter para cerrar. Retroceso borra el último." },
  line: { name: "Línea", hint: "Clic en cada punto del recorrido; doble clic o Enter para terminar." },
  point: { name: "Punto", hint: "Un clic donde va el elemento." },
};

export const POINT_SIZE = 0.3;

export function shapeOf(code: string): Shape {
  return LINEAR_CLASSES.has(code) ? "line" : POINT_CLASSES.has(code) ? "point" : code === "FLOOR" ? "polygon" : "rect";
}

export function shapesFor(code: string): Shape[] {
  return LINEAR_CLASSES.has(code) ? ["line"] : POINT_CLASSES.has(code) ? ["point", "rect"] : ["rect", "polygon"];
}

export function unitOf(ws: Workspace, code: string): string {
  const other = ws.elements.find((e) => e.elementClass === code && e.baseUnit && e.handles.length);
  if (other?.baseUnit) return other.baseUnit;
  return LINEAR_CLASSES.has(code) ? "m" : POINT_CLASSES.has(code) ? "und" : code === "FLOOR" ? "m2" : "m";
}

export function baseQuantityOf(code: string, unit: string, outline: Point[]): number {
  if (unit === "m") return LINEAR_CLASSES.has(code) ? polylineLength(outline) : sides(outline)[0];
  if (unit === "m2") return area(outline);
  return 1;
}

type EditState = {
  addClass: string | null;
  addShape: Shape;
  points: Point[];
  rectStart: Point | null;
  draft: { id: number; outline: Point[] } | null;
  measureStart: Point | null;
  measure: [Point, Point] | null;
};

type EditActions = {
  chooseClass: (code: string | null) => void;
  setShape: (shape: Shape) => void;
  setPoints: (points: Point[]) => void;
  setRectStart: (p: Point | null) => void;
  setDraft: (draft: EditState["draft"]) => void;
  setMeasureStart: (p: Point | null) => void;
  setMeasure: (m: EditState["measure"]) => void;
  clearDrawing: () => void;
};

export const useEditStore = create<EditState & EditActions>()((set) => ({
  addClass: null,
  addShape: "rect",
  points: [],
  rectStart: null,
  draft: null,
  measureStart: null,
  measure: null,
  chooseClass: (code) => set({ addClass: code, addShape: code ? shapeOf(code) : "rect", points: [], rectStart: null }),
  setShape: (addShape) => set({ addShape, points: [], rectStart: null }),
  setPoints: (points) => set({ points }),
  setRectStart: (rectStart) => set({ rectStart }),
  setDraft: (draft) => set({ draft }),
  setMeasureStart: (measureStart) => set({ measureStart }),
  setMeasure: (measure) => set({ measure }),
  clearDrawing: () => set({ points: [], rectStart: null }),
}));
