import { create } from "zustand";

import { type Box, box } from "./geometry";

type FrameRequest = { box: Box | null; margin: number; minSide: number; nonce: number };

type CanvasCommands = {
  frame: FrameRequest | null;
  requestFrame: (box: Box | null, options?: { margin?: number; minSide?: number }) => void;
};

export const useCanvasCommands = create<CanvasCommands>()((set) => ({
  frame: null,
  requestFrame: (box, { margin = 0.12, minSide = 0 } = {}) =>
    set((s) => ({ frame: { box, margin, minSide, nonce: (s.frame?.nonce ?? 0) + 1 } })),
}));

export function frameElements(ws: { elementsById: Map<number, { outline: [number, number][] }> }, ids: Iterable<number>) {
  const points = [...ids].flatMap((id) => ws.elementsById.get(id)?.outline ?? []);
  if (points.length) useCanvasCommands.getState().requestFrame(box(points), { margin: 0.15, minSide: 10 });
}
