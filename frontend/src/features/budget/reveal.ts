import { indexBudget } from "./data";
import { useBudgetStore } from "./store";
import type { Budget } from "./types";

export function reveal(b: Budget, target: { kind: "item" | "chapter"; id: number }) {
  const index = indexBudget(b);
  const store = useBudgetStore.getState();
  const parents: number[] = [];
  let c = target.kind === "item" ? index.chapterOfItem.get(target.id) : index.parentOf.get(target.id);
  for (; c; c = index.parentOf.get(c.id)) parents.push(c.id);
  store.open(parents);
  if (store.view !== "all") store.setView("all");
  if (store.search) store.setSearch("");
  if (target.kind === "item") store.chooseItem(target.id);
  else store.chooseChapter(target.id);
  window.setTimeout(() => {
    const row = document.querySelector(`tr[data-key="${target.kind}:${target.id}"]`);
    row?.scrollIntoView({ block: "center", behavior: "smooth" });
    row?.classList.remove("flash");
    window.requestAnimationFrame(() => row?.classList.add("flash"));
    window.setTimeout(() => row?.classList.remove("flash"), 1500);
  }, 60);
}

export function numberIn(b: Budget, target: { kind: "item" | "chapter"; id: number }): string {
  const index = indexBudget(b);
  return (target.kind === "item" ? index.items.get(target.id)?.number : index.chapters.get(target.id)?.number) ?? "";
}
