import { create } from "zustand";

import type { PendingSuggestion, Specialty } from "./types";

type State = {
  item: number | null;
  chapter: number | null;
  marked: Set<number>;
  closed: Set<number>;
  view: "all" | Specialty;
  search: string;
  readOnly: boolean;
  renaming: number | null;
  catalogSearch: string;
  replacing: PendingSuggestion | null;
  editing: number | null;
  duplicate: number | null;
  center: "sheet" | "floors";
  summaryTab: "general" | "floors";
};

type Actions = {
  chooseItem: (id: number | null) => void;
  chooseChapter: (id: number | null) => void;
  toggleMarked: (id: number) => void;
  toggleClosed: (id: number) => void;
  setClosed: (ids: number[]) => void;
  open: (ids: number[]) => void;
  setView: (view: State["view"]) => void;
  setSearch: (text: string) => void;
  setReadOnly: (readOnly: boolean) => void;
  rename: (id: number | null) => void;
  setCatalogSearch: (text: string) => void;
  setReplacing: (s: PendingSuggestion | null) => void;
  setEditing: (id: number | null) => void;
  setDuplicate: (id: number | null) => void;
  setCenter: (center: State["center"]) => void;
  setSummaryTab: (tab: State["summaryTab"]) => void;
  clear: () => void;
  reset: () => void;
};

const initial: State = {
  item: null,
  chapter: null,
  marked: new Set(),
  closed: new Set(),
  view: "all",
  search: "",
  readOnly: false,
  renaming: null,
  catalogSearch: "",
  replacing: null,
  editing: null,
  duplicate: null,
  center: "sheet",
  summaryTab: "general",
};

export const useBudgetStore = create<State & Actions>()((set) => ({
  ...initial,
  chooseItem: (id) => set({ item: id, chapter: null, renaming: null }),
  chooseChapter: (id) => set({ chapter: id, item: null, renaming: null }),
  toggleMarked: (id) =>
    set((s) => {
      const marked = new Set(s.marked);
      if (!marked.delete(id)) marked.add(id);
      return { marked };
    }),
  toggleClosed: (id) =>
    set((s) => {
      const closed = new Set(s.closed);
      if (!closed.delete(id)) closed.add(id);
      return { closed };
    }),
  setClosed: (ids) => set({ closed: new Set(ids) }),
  open: (ids) =>
    set((s) => {
      const closed = new Set(s.closed);
      for (const id of ids) closed.delete(id);
      return { closed };
    }),
  setView: (view) => set({ view }),
  setSearch: (search) => set({ search }),
  setReadOnly: (readOnly) => set({ readOnly }),
  rename: (id) => set(id == null ? { renaming: null } : { renaming: id, chapter: id, item: null }),
  setCatalogSearch: (catalogSearch) => set({ catalogSearch }),
  setReplacing: (replacing) => set({ replacing }),
  setEditing: (editing) => set({ editing }),
  setDuplicate: (duplicate) => set({ duplicate }),
  setCenter: (center) => set({ center }),
  setSummaryTab: (summaryTab) => set({ summaryTab }),
  clear: () => set({ item: null, chapter: null, marked: new Set(), renaming: null, replacing: null }),
  reset: () => set({ ...initial, marked: new Set(), closed: new Set() }),
}));
