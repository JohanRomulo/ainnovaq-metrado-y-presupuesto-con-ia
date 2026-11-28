import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { toast } from "sonner";

import { api, ApiError, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { errorMessage } from "@/lib/messages";

import { budget, budgetKey, floorsKey, indexBudget } from "./data";
import { useBudgetStore } from "./store";
import type { Budget, BudgetChapter, BudgetExclusion, BudgetItem, BudgetOrigin, PendingSuggestion } from "./types";
import { aliases, follow, type UndoStep, useBudgetUndo } from "./undo-store";

type Answer = Promise<{ data?: components["schemas"]["BudgetView"]; error?: unknown; response: Response }>;

const send = async (request: Answer) => budget(await unwrap(request));
const at = (id: number) => ({ params: { path: { id } } });

const call = {
  percentages: (b: Budget, overheadPercentage: number, profitPercentage: number) =>
    send(api.PUT("/api/budgets/{id}/percentages", { ...at(b.id), body: { overheadPercentage, profitPercentage } })),
  quantity: (itemId: number, quantity: number) => send(api.PUT("/api/budget-items/{id}/quantity", { ...at(itemId), body: { quantity } })),
  split: (itemId: number) => send(api.POST("/api/budget-items/{id}/split", at(itemId))),
  merge: (b: Budget, itemIds: number[]) => send(api.POST("/api/budgets/{id}/merge", { ...at(b.id), body: { itemIds } })),
  move: (itemId: number, chapterId: number, position: number) =>
    send(api.PUT("/api/budget-items/{id}/position", { ...at(itemId), body: { chapterId, position } })),
  exclude: (itemId: number, reason: string) => send(api.POST("/api/budget-items/{id}/exclude", { ...at(itemId), body: { reason } })),
  restore: (exclusionId: number) => send(api.DELETE("/api/budget-exclusions/{id}", at(exclusionId))),
  addManual: (b: Budget, chapterId: number, workItemId: number, quantity: number, position?: number) =>
    send(api.POST("/api/budgets/{id}/items", { ...at(b.id), body: { chapterId, workItemId, quantity, position } })),
  removeManual: (itemId: number) => send(api.DELETE("/api/budget-items/{id}", at(itemId))),
  addChapter: (b: Budget, parentId: number | null, code: string, name: string) =>
    send(api.POST("/api/budgets/{id}/chapters", { ...at(b.id), body: { parentId: parentId ?? undefined, code, name } })),
  updateChapter: (chapterId: number, parentId: number | null, code: string, name: string, sortOrder?: number) =>
    send(api.PUT("/api/budget-chapters/{id}", { ...at(chapterId), body: { parentId: parentId ?? undefined, code, name, sortOrder } })),
  deleteChapter: (chapterId: number) => send(api.DELETE("/api/budget-chapters/{id}", at(chapterId))),
  discard: (b: Budget, ruleId: number, reason: string) =>
    send(api.POST("/api/budgets/{id}/pending-suggestions/{ruleId}/discard", { params: { path: { id: b.id, ruleId } }, body: { reason } })),
};

const allItems = (b: Budget) => [...indexBudget(b).items.values()];
const shares = (i: BudgetItem, ids: number[]) => i.takeoffItemIds.some((id) => ids.includes(id));
const chapterNow = (id: number) => follow(aliases.chapter, id);
const parentNow = (id: number | null) => (id == null ? null : chapterNow(id));

type ItemRef = { id: number; origin: BudgetOrigin; takeoffItemIds: number[]; suggestionRuleId: number | null };
const refOf = (i: BudgetItem): ItemRef => ({ id: i.id, origin: i.origin, takeoffItemIds: i.takeoffItemIds, suggestionRuleId: i.suggestionRuleId });

function find(b: Budget, ref: ItemRef): BudgetItem {
  const items = allItems(b);
  const found =
    ref.origin === "TAKEOFF"
      ? items.find((x) => shares(x, ref.takeoffItemIds))
      : ref.origin === "SUGGESTED"
        ? items.find((x) => x.suggestionRuleId === ref.suggestionRuleId)
        : items.find((x) => x.id === follow(aliases.item, ref.id));
  if (!found) throw new Error("La fila ya no está en el presupuesto: no se puede deshacer");
  return found;
}

function placeOf(b: Budget, itemId: number): { chapterId: number; position: number } {
  const chapter = indexBudget(b).chapterOfItem.get(itemId)!;
  return { chapterId: chapter.id, position: chapter.items.findIndex((i) => i.id === itemId) };
}

async function moveBack(b: Budget, rows: { itemId: number; chapterId: number; position: number }[]): Promise<Budget> {
  let current = b;
  for (const r of [...rows].sort((x, y) => x.position - y.position)) current = await call.move(r.itemId, chapterNow(r.chapterId), r.position);
  return current;
}

function newCode(parent: BudgetChapter | null, siblings: BudgetChapter[]): string {
  const prefix = parent?.code ? `${parent.code}.` : "";
  const used = siblings.map((c) => Number((c.code ?? "").slice(prefix.length).split(".")[0])).filter(Number.isFinite);
  return `${prefix}${Math.max(0, ...used) + 1}`;
}

const newChapterId = (before: Budget, after: Budget) => {
  const old = indexBudget(before).chapters;
  return [...indexBudget(after).chapters.keys()].find((id) => !old.has(id)) ?? null;
};

export function useBudgetActions(b: Budget, readOnly = false) {
  const queryClient = useQueryClient();
  const [busy, setBusy] = useState(false);

  const run = async (request: () => Promise<Budget>, done: string | null, undo?: (after: Budget) => UndoStep | null): Promise<Budget | null> => {
    if (readOnly) {
      toast.info("El presupuesto está entregado: es de solo lectura");
      return null;
    }
    setBusy(true);
    try {
      const after = await request();
      queryClient.setQueryData(budgetKey(b.id), after);
      void queryClient.invalidateQueries({ queryKey: floorsKey(b.id) });
      const step = undo?.(after);
      if (step) useBudgetUndo.getState().push(step);
      if (done) toast.success(done);
      return after;
    } catch (e) {
      const existing = e instanceof ApiError && e.code === "WORK_ITEM_ALREADY_IN_BUDGET" ? Number(e.details.budgetItemId) : NaN;
      if (Number.isFinite(existing)) {
        useBudgetStore.getState().setDuplicate(existing);
        return null;
      }
      toast.error(e instanceof ApiError ? e.message : e instanceof Error && e.message.startsWith("La ") ? e.message : errorMessage("NETWORK"));
      await queryClient.invalidateQueries({ queryKey: budgetKey(b.id) });
      return null;
    } finally {
      setBusy(false);
    }
  };

  return {
    busy,
    undo: () => {
      const step = useBudgetUndo.getState().pop();
      if (!step) {
        toast.info("No hay nada que deshacer");
        return Promise.resolve(null);
      }
      const current = queryClient.getQueryData<Budget>(budgetKey(b.id)) ?? b;
      return run(() => step.inverse(current), `Deshecho: ${step.label}`);
    },

    percentages: (overhead: number, profit: number) => {
      const before = { overhead: b.overheadPercentage, profit: b.profitPercentage };
      return run(() => call.percentages(b, overhead, profit), null, () => ({
        label: "porcentajes",
        inverse: (cur) => call.percentages(cur, before.overhead, before.profit),
      }));
    },

    quantity: (i: BudgetItem, quantity: number) => {
      const before = i.quantity;
      const ref = refOf(i);
      return run(() => call.quantity(i.id, quantity), null, () => ({
        label: "cantidad",
        inverse: (cur) => call.quantity(find(cur, ref).id, before),
      }));
    },

    split: (i: BudgetItem) =>
      run(() => call.split(i.id), `Separada en ${i.takeoffItemIds.length} filas, una por partida del metrado`, () => ({
        label: "separar",
        inverse: (cur) =>
          call.merge(
            cur,
            allItems(cur)
              .filter((x) => shares(x, i.takeoffItemIds))
              .map((x) => x.id),
          ),
      })),

    merge: (rows: BudgetItem[]) => {
      const places = rows.map((r) => ({ ids: r.takeoffItemIds, ...placeOf(b, r.id) }));
      return run(() => call.merge(b, rows.map((r) => r.id)), `${rows.length} filas juntadas en una`, () =>
        places.some((p) => p.ids.length !== 1)
          ? null
          : {
              label: "juntar",
              inverse: async (cur) => {
                const split = await call.split(find(cur, { id: 0, origin: "TAKEOFF", takeoffItemIds: places[0].ids, suggestionRuleId: null }).id);
                const items = allItems(split);
                return moveBack(
                  split,
                  places.map((p) => ({ itemId: items.find((x) => shares(x, p.ids))!.id, chapterId: p.chapterId, position: p.position })),
                );
              },
            },
      );
    },

    exclude: (i: BudgetItem, reason: string) => {
      const place = placeOf(b, i.id);
      const ref = refOf(i);
      const isMine = (x: BudgetExclusion) =>
        i.origin === "TAKEOFF" ? x.takeoffItemId != null && i.takeoffItemIds.includes(x.takeoffItemId) : x.suggestionRuleId === i.suggestionRuleId;
      return run(() => call.exclude(i.id, reason), `Excluida: ${reason.toLowerCase()}`, () => ({
        label: "excluir",
        inverse: async (cur) => {
          let current = cur;
          for (const x of cur.exclusions.filter(isMine)) current = await call.restore(x.id);
          const back = allItems(current).filter((x) => (i.origin === "TAKEOFF" ? shares(x, i.takeoffItemIds) : x.suggestionRuleId === i.suggestionRuleId));
          if (back.length > 1) current = await call.merge(current, back.map((x) => x.id));
          return moveBack(current, [{ itemId: find(current, ref).id, ...place }]);
        },
      }));
    },

    restore: (x: BudgetExclusion) =>
      run(() => call.restore(x.id), "Devuelta al presupuesto", (after) => {
        const ref: ItemRef =
          x.takeoffItemId != null
            ? { id: 0, origin: "TAKEOFF", takeoffItemIds: [x.takeoffItemId], suggestionRuleId: null }
            : { id: 0, origin: "SUGGESTED", takeoffItemIds: [], suggestionRuleId: x.suggestionRuleId };
        const inBudget = allItems(after).some((i) => (x.takeoffItemId != null ? i.takeoffItemIds.includes(x.takeoffItemId) : i.suggestionRuleId === x.suggestionRuleId));
        if (inBudget) return { label: "devolver", inverse: (cur) => call.exclude(find(cur, ref).id, x.reason) };
        if (x.suggestionRuleId != null) return { label: "devolver", inverse: (cur) => call.discard(cur, x.suggestionRuleId!, x.reason) };
        return null;
      }),

    remove: (i: BudgetItem) => {
      const place = placeOf(b, i.id);
      return run(() => call.removeManual(i.id), "Partida quitada", () => ({
        label: "quitar",
        inverse: async (cur) => {
          const chapterId = chapterNow(place.chapterId);
          const added = await call.addManual(cur, chapterId, i.workItemId, i.quantity, place.position);
          const row = indexBudget(added).chapters.get(chapterId)?.items.find((x) => x.origin === "MANUAL" && x.workItemId === i.workItemId);
          if (row) aliases.item.set(follow(aliases.item, i.id), row.id);
          return added;
        },
      }));
    },

    discard: (s: PendingSuggestion, reason: string) =>
      run(() => call.discard(b, s.suggestionRuleId, reason), "Sugerencia descartada", () => ({
        label: "descartar sugerencia",
        inverse: (cur) => {
          const x = cur.exclusions.find((e) => e.suggestionRuleId === s.suggestionRuleId);
          if (!x) throw new Error("La sugerencia ya no está descartada: no se puede deshacer");
          return call.restore(x.id);
        },
      })),

    addChapter: async (parent: BudgetChapter | null): Promise<number | null> => {
      const code = newCode(parent, parent ? parent.chapters : b.chapters);
      const name = parent ? "NUEVO SUBCAPÍTULO" : "NUEVO CAPÍTULO";
      const after = await run(() => call.addChapter(b, parent?.id ?? null, code, name), null, (after) => {
        const created = newChapterId(b, after);
        return created == null ? null : { label: parent ? "subcapítulo" : "capítulo", inverse: () => call.deleteChapter(chapterNow(created)) };
      });
      return after ? newChapterId(b, after) : null;
    },

    renameChapter: (c: BudgetChapter, code: string, name: string) => {
      const parentId = indexBudget(b).parentOf.get(c.id)?.id ?? null;
      const before = { code: c.code ?? "", name: c.name };
      return run(() => call.updateChapter(c.id, parentId, code, name), null, () => ({
        label: "renombrar",
        inverse: () => call.updateChapter(chapterNow(c.id), parentNow(parentId), before.code, before.name),
      }));
    },

    addWorkItem: async (workItemId: number, chapterId: number, position: number, quantity: number): Promise<number | null> => {
      const before = new Set(indexBudget(b).items.keys());
      const created = (after: Budget) => allItems(after).find((x) => !before.has(x.id) && x.workItemId === workItemId)?.id ?? null;
      const after = await run(() => call.addManual(b, chapterId, workItemId, quantity, position), null, (after) => {
        const id = created(after);
        return id == null ? null : { label: "agregar partida", inverse: () => call.removeManual(follow(aliases.item, id)) };
      });
      return after ? created(after) : null;
    },

    replacePending: async (s: PendingSuggestion, workItemId: number, catalogCode: string, chapterId: number, position: number): Promise<number | null> => {
      const before = new Set(indexBudget(b).items.keys());
      const created = (after: Budget) => allItems(after).find((x) => !before.has(x.id) && x.workItemId === workItemId)?.id ?? null;
      const reason = `Se usó la partida ${catalogCode}`;
      const after = await run(
        async () => {
          const added = await call.addManual(b, chapterId, workItemId, s.quantity, position);
          return call.discard(added, s.suggestionRuleId, reason);
        },
        `Sugerencia resuelta con ${catalogCode}`,
        (after) => {
          const id = created(after);
          return id == null
            ? null
            : {
                label: "elegir partida",
                inverse: async (cur) => {
                  const x = cur.exclusions.find((e) => e.suggestionRuleId === s.suggestionRuleId);
                  const restored = x ? await call.restore(x.id) : cur;
                  return allItems(restored).some((i) => i.id === follow(aliases.item, id)) ? call.removeManual(follow(aliases.item, id)) : restored;
                },
              };
        },
      );
      return after ? created(after) : null;
    },

    moveItem: (i: BudgetItem, chapterId: number, position: number) => {
      const place = placeOf(b, i.id);
      const ref = refOf(i);
      return run(
        () => call.move(i.id, chapterId, position),
        null,
        () => ({ label: "mover partida", inverse: (cur) => call.move(find(cur, ref).id, chapterNow(place.chapterId), place.position) }),
      );
    },

    moveChapter: (c: BudgetChapter, parentId: number | null, position: number) => {
      const index = indexBudget(b);
      const oldParent = index.parentOf.get(c.id) ?? null;
      const oldPosition = (oldParent?.chapters ?? b.chapters).findIndex((x) => x.id === c.id);
      return run(
        () => call.updateChapter(c.id, parentId, c.code ?? "", c.name, position),
        null,
        () => ({
          label: "mover capítulo",
          inverse: (cur) => {
            const now = indexBudget(cur).chapters.get(chapterNow(c.id));
            return call.updateChapter(chapterNow(c.id), parentNow(oldParent?.id ?? null), now?.code ?? c.code ?? "", now?.name ?? c.name, oldPosition);
          },
        }),
      );
    },

    deleteChapter: (c: BudgetChapter) => {
      const parentId = indexBudget(b).parentOf.get(c.id)?.id ?? null;
      return run(() => call.deleteChapter(c.id), "Capítulo borrado", () => ({
        label: "borrar capítulo",
        inverse: async (cur) => {
          const parent = parentNow(parentId);
          const added = await call.addChapter(cur, parent, c.code ?? "", c.name);
          const created = newChapterId(cur, added);
          if (created == null) return added;
          aliases.chapter.set(chapterNow(c.id), created);
          return call.updateChapter(created, parent, c.code ?? "", c.name, c.sortOrder);
        },
      }));
    },
  };
}

export type BudgetActions = ReturnType<typeof useBudgetActions>;
