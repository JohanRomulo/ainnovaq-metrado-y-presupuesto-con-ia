import type { Budget, BudgetChapter, BudgetIndex } from "./types";

export type Dragged = { kind: "item"; id: number } | { kind: "chapter"; id: number } | { kind: "catalog"; workItemId: number };

export type Target = { kind: "item"; id: number } | { kind: "chapter"; id: number };

export type Zone = "before" | "after" | "inside";

export type Destination = { kind: "item"; chapterId: number; position: number } | { kind: "chapter"; parentId: number | null; position: number };

export const targetKey = (t: Target) => `${t.kind}:${t.id}`;

export function zoneOf(dragged: Dragged, target: Target, y: number): Zone {
  if (target.kind === "chapter") {
    if (dragged.kind === "chapter") return y < 0.3 ? "before" : y > 0.7 ? "after" : "inside";
    return y < 0.4 ? "before" : "inside";
  }
  return y < 0.5 ? "before" : "after";
}

const siblingsOf = (b: Budget, index: BudgetIndex, c: BudgetChapter) => index.parentOf.get(c.id)?.chapters ?? b.chapters;

export function destinationOf(b: Budget, index: BudgetIndex, dragged: Dragged, target: Target, zone: Zone): Destination | null {
  if (dragged.kind === "chapter") {
    if (target.kind !== "chapter") return null;
    const moved = index.chapters.get(dragged.id);
    const c = index.chapters.get(target.id);
    if (!moved || !c) return null;
    for (let x: BudgetChapter | undefined = c; x; x = index.parentOf.get(x.id)) if (x.id === moved.id) return null;
    let parentId: number | null;
    let position: number;
    let list: BudgetChapter[];
    if (zone === "inside") {
      parentId = c.id;
      list = c.chapters;
      position = c.chapters.length;
    } else {
      parentId = index.parentOf.get(c.id)?.id ?? null;
      list = siblingsOf(b, index, c);
      position = list.indexOf(c) + (zone === "after" ? 1 : 0);
    }
    const from = list.indexOf(moved);
    if (from >= 0 && from < position) position--;
    if (from === position && (index.parentOf.get(moved.id)?.id ?? null) === parentId) return null;
    return { kind: "chapter", parentId, position };
  }

  let chapterId: number;
  let position: number;
  if (target.kind === "item") {
    const c = index.chapterOfItem.get(target.id);
    if (!c) return null;
    chapterId = c.id;
    position = c.items.findIndex((i) => i.id === target.id) + (zone === "after" ? 1 : 0);
  } else {
    const c = index.chapters.get(target.id);
    if (!c) return null;
    if (zone === "inside") {
      chapterId = c.id;
      position = 0;
    } else {
      const list = siblingsOf(b, index, c);
      const k = list.indexOf(c);
      const previous = k > 0 ? list[k - 1] : null;
      chapterId = previous ? previous.id : c.id;
      position = previous ? previous.items.length : 0;
    }
  }
  if (dragged.kind === "item") {
    const from = index.chapterOfItem.get(dragged.id);
    if (!from) return null;
    const k = from.items.findIndex((i) => i.id === dragged.id);
    if (from.id === chapterId) {
      if (k < position) position--;
      if (k === position) return null;
    }
  }
  return { kind: "item", chapterId, position };
}

export function stepOf(b: Budget, index: BudgetIndex, dragged: { kind: "item" | "chapter"; id: number }, delta: -1 | 1): Destination | null {
  if (dragged.kind === "item") {
    const c = index.chapterOfItem.get(dragged.id);
    if (!c) return null;
    const position = c.items.findIndex((i) => i.id === dragged.id) + delta;
    return position < 0 || position >= c.items.length ? null : { kind: "item", chapterId: c.id, position };
  }
  const c = index.chapters.get(dragged.id);
  if (!c) return null;
  const list = siblingsOf(b, index, c);
  const position = list.indexOf(c) + delta;
  return position < 0 || position >= list.length ? null : { kind: "chapter", parentId: index.parentOf.get(c.id)?.id ?? null, position };
}
