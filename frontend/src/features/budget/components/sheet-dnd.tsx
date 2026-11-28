"use client";

import {
  type DragEndEvent,
  type DragMoveEvent,
  DndContext,
  DragOverlay,
  MeasuringStrategy,
  PointerSensor,
  pointerWithin,
  useDraggable,
  useDroppable,
  useSensor,
  useSensors,
} from "@dnd-kit/core";
import { GripVertical } from "lucide-react";
import { useCallback } from "react";
import { toast } from "sonner";
import { create } from "zustand";

import { type BudgetActions, useBudgetActions } from "../actions";
import { indexBudget } from "../data";
import { type Destination, type Dragged, destinationOf, stepOf, type Target, targetKey, type Zone, zoneOf } from "../move";
import { useBudgetStore } from "../store";
import type { CatalogItem } from "../sources";
import type { Budget, BudgetIndex } from "../types";
import { useAddFromCatalog } from "../use-add";

type DragState = { dragged: Dragged | null; label: string; drop: { key: string; zone: Zone } | null };

const useDragStore = create<DragState>()(() => ({ dragged: null, label: "", drop: null }));

export const useDropZone = (target: Target) => useDragStore((s) => (s.drop?.key === targetKey(target) ? s.drop.zone : null));

function show(after: Budget, moved: { kind: "item" | "chapter"; id: number }) {
  const index = indexBudget(after);
  const store = useBudgetStore.getState();
  const parents: number[] = [];
  let c = moved.kind === "item" ? index.chapterOfItem.get(moved.id) : index.parentOf.get(moved.id);
  for (; c; c = index.parentOf.get(c.id)) parents.push(c.id);
  store.open(parents);
  if (moved.kind === "item") store.chooseItem(moved.id);
  else store.chooseChapter(moved.id);
  const number = moved.kind === "item" ? index.items.get(moved.id)?.number : index.chapters.get(moved.id)?.number;
  toast.success(moved.kind === "item" ? `Movida: ahora es el ítem ${number}` : `Capítulo movido: ahora es el ${number}`);
  window.setTimeout(() => {
    const row = document.querySelector(`tr[data-key="${moved.kind}:${moved.id}"]`);
    row?.scrollIntoView({ block: "nearest", behavior: "smooth" });
    row?.classList.add("flash");
    window.setTimeout(() => row?.classList.remove("flash"), 1400);
  }, 60);
}

async function apply(actions: BudgetActions, index: BudgetIndex, dragged: Dragged, d: Destination) {
  if (dragged.kind === "item" && d.kind === "item") {
    const i = index.items.get(dragged.id);
    const after = i && (await actions.moveItem(i, d.chapterId, d.position));
    if (after) show(after, dragged);
  } else if (dragged.kind === "chapter" && d.kind === "chapter") {
    const c = index.chapters.get(dragged.id);
    const after = c && (await actions.moveChapter(c, d.parentId, d.position));
    if (after) show(after, dragged);
  }
}

export function useStep(b: Budget, index: BudgetIndex) {
  const actions = useBudgetActions(b, useBudgetStore((s) => s.readOnly));
  return useCallback(
    (moved: { kind: "item" | "chapter"; id: number }, delta: -1 | 1) => {
      const d = stepOf(b, index, moved, delta);
      if (!d) {
        const first = delta < 0;
        toast.info(moved.kind === "item" ? (first ? "Ya es la primera del capítulo" : "Ya es la última del capítulo") : first ? "Ya es el primero" : "Ya es el último");
        return;
      }
      void apply(actions, index, moved, d);
    },
    [actions, b, index],
  );
}

let pointer = { y: 0 };
const follow = (ev: PointerEvent) => {
  pointer = { y: ev.clientY };
};

function landing(b: Budget, index: BudgetIndex, event: DragMoveEvent | DragEndEvent): Destination | null {
  const dragged = event.active.data.current?.dragged as Dragged | undefined;
  const target = event.over?.data.current?.target as Target | undefined;
  if (!dragged || !target || !event.over) {
    useDragStore.setState({ drop: null });
    return null;
  }
  const rect = document.querySelector(`tr[data-key="${targetKey(target)}"]`)?.getBoundingClientRect() ?? event.over.rect;
  const zone = zoneOf(dragged, target, (pointer.y - rect.top) / Math.max(rect.height, 1));
  const d = destinationOf(b, index, dragged, target, zone);
  useDragStore.setState({ drop: d ? { key: targetKey(target), zone } : null });
  return d;
}

export function SheetDnd({ b, index, children }: { b: Budget; index: BudgetIndex; children: React.ReactNode }) {
  const actions = useBudgetActions(b, useBudgetStore((s) => s.readOnly));
  const add = useAddFromCatalog(b, index);
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 4 } }));
  const label = useDragStore((s) => s.label);
  const dragging = useDragStore((s) => s.dragged != null);

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={pointerWithin}
      measuring={{ droppable: { strategy: MeasuringStrategy.Always } }}
      autoScroll={{ threshold: { x: 0, y: 0.12 } }}
      onDragStart={(event) => {
        pointer = { y: (event.activatorEvent as PointerEvent).clientY ?? 0 };
        window.addEventListener("pointermove", follow);
        const data = event.active.data.current as { dragged: Dragged; label: string } | undefined;
        useDragStore.setState({ dragged: data?.dragged ?? null, label: data?.label ?? "", drop: null });
      }}
      onDragMove={(event) => void landing(b, index, event)}
      onDragEnd={(event) => {
        window.removeEventListener("pointermove", follow);
        const d = landing(b, index, event);
        const dragged = useDragStore.getState().dragged;
        useDragStore.setState({ dragged: null, drop: null });
        if (!d || !dragged) return;
        const work = event.active.data.current?.item as CatalogItem | undefined;
        if (dragged.kind === "catalog" && work && d.kind === "item") void add(work, { chapterId: d.chapterId, position: d.position });
        else void apply(actions, index, dragged, d);
      }}
      onDragCancel={() => {
        window.removeEventListener("pointermove", follow);
        useDragStore.setState({ dragged: null, drop: null });
      }}
    >
      {children}
      <DragOverlay dropAnimation={null}>
        {dragging && (
          <div className="max-w-[360px] truncate rounded-md border bg-panel px-2.5 py-1.5 text-[12.5px] shadow-overlay">{label}</div>
        )}
      </DragOverlay>
    </DndContext>
  );
}

export function useSheetRow(target: Target, label: string, disabled: boolean) {
  const key = targetKey(target);
  const dragged: Dragged = target.kind === "item" ? { kind: "item", id: target.id } : { kind: "chapter", id: target.id };
  const drag = useDraggable({ id: `drag:${key}`, data: { dragged, label }, disabled });
  const drop = useDroppable({ id: `drop:${key}`, data: { target } });
  const zone = useDropZone(target);
  const { setNodeRef: setDragRef } = drag;
  const { setNodeRef: setDropRef } = drop;
  const ref = useCallback(
    (node: HTMLTableRowElement | null) => {
      setDragRef(node);
      setDropRef(node);
    },
    [setDragRef, setDropRef],
  );
  const handle = disabled ? null : (
    <span
      {...drag.listeners}
      {...drag.attributes}
      className="grip"
      title={target.kind === "item" ? "Arrastra para mover la partida" : "Arrastra para mover el capítulo"}
      onClick={(ev) => ev.stopPropagation()}
    >
      <GripVertical />
    </span>
  );
  return { ref, handle, zone, dragging: drag.isDragging };
}
