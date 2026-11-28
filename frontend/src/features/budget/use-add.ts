import { useQueryClient } from "@tanstack/react-query";
import { useCallback } from "react";
import { toast } from "sonner";

import { useBudgetActions } from "./actions";
import { budgetKey } from "./data";
import { numberIn, reveal } from "./reveal";
import type { CatalogItem } from "./sources";
import { useBudgetStore } from "./store";
import type { Budget, BudgetIndex } from "./types";

export type Place = { chapterId: number; position: number };

function chosenPlace(index: BudgetIndex): Place | null {
  const { item, chapter } = useBudgetStore.getState();
  if (chapter != null && index.chapters.has(chapter)) return { chapterId: chapter, position: 0 };
  const c = item != null ? index.chapterOfItem.get(item) : undefined;
  if (c) return { chapterId: c.id, position: c.items.findIndex((i) => i.id === item) + 1 };
  return null;
}

export function useAddFromCatalog(b: Budget, index: BudgetIndex) {
  const queryClient = useQueryClient();
  const actions = useBudgetActions(b, useBudgetStore((s) => s.readOnly));
  return useCallback(
    async (w: CatalogItem, place: Place | null) => {
      const store = useBudgetStore.getState();
      const existing = [...index.items.values()].find((i) => i.workItemId === w.id);
      if (existing) {
        store.setDuplicate(existing.id);
        return;
      }
      if (w.cost == null) {
        toast.info("Esta partida no tiene costo unitario: agrégalo en el catálogo antes de usarla");
        return;
      }
      const pending = store.replacing;
      let target = place;
      if (pending && !target) {
        const ofNorma = [...index.chapters.values()].find((c) => c.code === pending.chapterCode);
        target = ofNorma ? { chapterId: ofNorma.id, position: ofNorma.items.length } : null;
      }
      target ??= chosenPlace(index);
      if (!target) {
        toast.info(pending ? "Arrastra la partida a la hoja, al lugar donde va" : "Elige primero un capítulo de la hoja, o arrastra la partida a la hoja");
        return;
      }
      const id = pending
        ? await actions.replacePending(pending, w.id, w.catalogCode, target.chapterId, target.position)
        : await actions.addWorkItem(w.id, target.chapterId, target.position, 1);
      const after = queryClient.getQueryData<Budget>(budgetKey(b.id));
      if (id == null || !after) return;
      reveal(after, { kind: "item", id });
      if (pending) {
        store.setReplacing(null);
      } else {
        toast.success(`Agregada como ítem ${numberIn(after, { kind: "item", id })} con cantidad 1: ponle la cantidad`);
        store.setEditing(id);
      }
    },
    [actions, b.id, index, queryClient],
  );
}
