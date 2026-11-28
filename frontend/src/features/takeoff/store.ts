import { create } from "zustand";

import type { ReviewStatus } from "./types";

export type ColorMode = "class" | "status" | "line" | "height" | "wall" | "sides" | "change";
export type Tool = "select" | "area" | "pan" | "add" | "edit" | "measure";
export type BottomTab = "sheet" | "alerts" | "missing" | "review" | "setAside" | "changes";

export type Focus = {
  label: string;
  tone: "danger" | "warning" | "info";
  ids: number[];
  index: number | null;
  pick?: boolean;
  key?: string;
};

export type CorrectionKind = "correct" | "change" | "add" | "corrections" | "remove";
export type CorrectionSession = { kind: CorrectionKind; line: string | null };

type State = {
  selection: Set<number>;
  line: string | null;
  pendingRule: number | null;
  mode: ColorMode;
  withoutLine: boolean;
  hiddenClasses: Set<string>;
  states: Set<ReviewStatus>;
  showSetAside: boolean;
  veilOutside: boolean;
  view: number | null;
  drawingId: number | null;
  search: string;
  tool: Tool;
  tab: BottomTab;
  openLines: Set<string>;
  focus: Focus | null;
  panelsHidden: boolean;
  legendFolded: boolean;
  missingDrafts: Map<string, string>;
  correction: CorrectionSession | null;
  sides: { element: number | null; sides: number[] };
};

type Actions = {
  select: (ids: number[], options?: { add?: boolean; fromPlan?: boolean }) => void;
  clearSelection: () => void;
  chooseLine: (key: string | null) => void;
  showPending: (ruleId: number | null) => void;
  setMode: (mode: ColorMode) => void;
  toggleWithoutLine: () => void;
  toggleClass: (code: string) => void;
  showAllClasses: () => void;
  showEverything: () => void;
  hideAllClasses: (codes: string[]) => void;
  hideEverything: (codes: string[]) => void;
  toggleState: (state: ReviewStatus) => void;
  setShowSetAside: (show: boolean) => void;
  toggleVeilOutside: () => void;
  setView: (id: number | null) => void;
  setDrawing: (id: number | null) => void;
  setSearch: (text: string) => void;
  setTool: (tool: Tool) => void;
  setTab: (tab: BottomTab) => void;
  toggleOpenLine: (key: string) => void;
  setFocus: (focus: Omit<Focus, "index">) => void;
  stepFocus: (delta: -1 | 0 | 1) => void;
  clearFocus: () => void;
  togglePanels: () => void;
  toggleLegend: () => void;
  setMissingDraft: (key: string, value: string) => void;
  openCorrection: (kind: CorrectionKind, line: string | null, elements?: number[]) => void;
  closeCorrection: () => void;
  setSides: (element: number | null, sides: number[]) => void;
  toggleSide: (element: number, side: number) => void;
  reset: () => void;
};

const initial: State = {
  selection: new Set(),
  line: null,
  pendingRule: null,
  mode: "class",
  withoutLine: false,
  hiddenClasses: new Set(),
  states: new Set(["OK", "REVIEW", "DOUBTFUL", "UNKNOWN"]),
  showSetAside: false,
  veilOutside: true,
  view: null,
  drawingId: null,
  search: "",
  tool: "select",
  tab: "sheet",
  openLines: new Set(),
  focus: null,
  panelsHidden: false,
  legendFolded: false,
  missingDrafts: new Map(),
  correction: null,
  sides: { element: null, sides: [] },
};

export const useTakeoffStore = create<State & Actions>()((set) => ({
  ...initial,
  select: (ids, { add = false, fromPlan = true } = {}) =>
    set((s) => {
      const selection = new Set(add ? s.selection : []);
      for (const id of ids) {
        if (add && s.selection.has(id) && ids.length === 1) selection.delete(id);
        else selection.add(id);
      }
      const focus = s.focus && [...selection].every((id) => s.focus!.ids.includes(id)) ? s.focus : null;
      return { selection, line: fromPlan && !s.correction ? null : s.line, focus };
    }),
  clearSelection: () => set((s) => ({ selection: new Set(), line: s.correction ? s.line : null, focus: null })),
  chooseLine: (key) => set((s) => ({ line: s.line === key ? null : key, selection: new Set(), focus: null, correction: null })),
  showPending: (pendingRule) => set({ pendingRule, tab: "sheet" }),
  setMode: (mode) => set({ mode, withoutLine: false }),
  toggleWithoutLine: () => set((s) => ({ withoutLine: !s.withoutLine })),
  toggleClass: (code) =>
    set((s) => {
      const hiddenClasses = new Set(s.hiddenClasses);
      if (hiddenClasses.has(code)) hiddenClasses.delete(code);
      else hiddenClasses.add(code);
      return { hiddenClasses };
    }),
  showAllClasses: () => set({ hiddenClasses: new Set() }),
  showEverything: () => set({ hiddenClasses: new Set(), states: new Set(initial.states), search: "" }),
  hideAllClasses: (codes) => set({ hiddenClasses: new Set(codes) }),
  hideEverything: (codes) => set({ hiddenClasses: new Set(codes), showSetAside: false }),
  toggleState: (state) =>
    set((s) => {
      const states = new Set(s.states);
      if (states.has(state)) states.delete(state);
      else states.add(state);
      return { states };
    }),
  setShowSetAside: (showSetAside) => set({ showSetAside }),
  toggleVeilOutside: () => set((s) => ({ veilOutside: !s.veilOutside })),
  setView: (view) => set({ view }),
  setDrawing: (drawingId) => set({ drawingId }),
  setSearch: (search) => set({ search }),
  setTool: (tool) => set({ tool }),
  setTab: (tab) => set({ tab }),
  toggleOpenLine: (key) =>
    set((s) => {
      const openLines = new Set(s.openLines);
      if (openLines.has(key)) openLines.delete(key);
      else openLines.add(key);
      return { openLines };
    }),
  setFocus: (focus) =>
    set({ focus: { ...focus, index: focus.ids.length === 1 && !focus.pick ? 0 : null }, selection: new Set(focus.pick ? [] : focus.ids), line: null }),
  stepFocus: (delta) =>
    set((s) => {
      if (!s.focus) return {};
      const n = s.focus.ids.length;
      const index = delta === 0 ? null : s.focus.index == null ? (delta > 0 ? 0 : n - 1) : (s.focus.index + delta + n) % n;
      return { focus: { ...s.focus, index }, selection: new Set(index == null ? s.focus.ids : [s.focus.ids[index]]) };
    }),
  clearFocus: () => set({ focus: null, selection: new Set() }),
  togglePanels: () => set((s) => ({ panelsHidden: !s.panelsHidden })),
  toggleLegend: () => set((s) => ({ legendFolded: !s.legendFolded })),
  setMissingDraft: (key, value) =>
    set((s) => {
      const missingDrafts = new Map(s.missingDrafts);
      missingDrafts.set(key, value);
      return { missingDrafts };
    }),
  openCorrection: (kind, line, elements) =>
    set((s) => ({
      correction: { kind, line },
      line,
      selection: elements ? new Set(elements) : kind === "add" ? s.selection : new Set(),
      focus: null,
      tool: "select",
      sides: { element: null, sides: [] },
    })),
  closeCorrection: () => set((s) => ({ correction: null, line: s.correction ? null : s.line, sides: { element: null, sides: [] } })),
  setSides: (element, sides) => set({ sides: { element, sides: [...sides].sort((a, b) => a - b) } }),
  toggleSide: (element, side) =>
    set((s) => {
      const current = s.sides.element === element ? s.sides.sides : [];
      const sides = current.includes(side) ? current.filter((x) => x !== side) : [...current, side].sort((a, b) => a - b);
      return { sides: { element, sides } };
    }),
  reset: () =>
    set({ ...initial, selection: new Set(), hiddenClasses: new Set(), openLines: new Set(), states: new Set(initial.states), missingDrafts: new Map(), sides: { element: null, sides: [] } }),
}));
