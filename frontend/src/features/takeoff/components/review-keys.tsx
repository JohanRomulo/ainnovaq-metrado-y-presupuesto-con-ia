"use client";

import { useEffect } from "react";
import { toast } from "sonner";

import { useElementActions } from "../actions";
import { useCanvasCommands } from "../canvas-commands";
import { box } from "../geometry";
import { isSetAside, pendingQueue } from "../rules";
import { useTakeoffStore } from "../store";
import type { Workspace } from "../types";
import { alternativesOf } from "./inspector";

export function ReviewKeys({ ws }: { ws: Workspace }) {
  const actions = useElementActions(ws);
  const requestFrame = useCanvasCommands((s) => s.requestFrame);

  useEffect(() => {
    const onKey = (ev: KeyboardEvent) => {
      if ((ev.target as HTMLElement).matches("input, select, textarea")) return;
      if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === "z") {
        ev.preventDefault();
        void actions.undo();
        return;
      }
      if (ev.ctrlKey || ev.metaKey || ev.altKey) return;
      const { selection, select, tool, correction, closeCorrection } = useTakeoffStore.getState();
      if (tool === "add") return;
      if (correction) {
        if (ev.key === "Escape" && selection.size === 0) closeCorrection();
        return;
      }
      const ids = [...selection];
      const key = ev.key.toLowerCase();
      if (key === "n") {
        const queue = pendingQueue(ws);
        if (!queue.length) {
          toast.success("No queda nada pendiente de revisión");
          return;
        }
        const at = queue.findIndex((e) => e.id === ids[0]);
        const next = queue[(at + 1) % queue.length];
        select([next.id]);
        requestFrame(box(next.outline), { margin: 0.15, minSide: 10 });
      } else if (["1", "2", "3"].includes(key) && ids.length === 1) {
        const e = ws.elementsById.get(ids[0]);
        const choice = e && alternativesOf(e)[Number(key) - 1];
        if (choice) void actions.correct(ids, choice.elementClass);
      } else if (key === "c" && ids.length) {
        const unknown = ids.filter((id) => ws.elementsById.get(id)?.elementClass === "UNKNOWN");
        if (unknown.length) toast.info("La IA no reconoce este elemento: dale una clase con 1, 2 o 3, o en «Otra clase…»");
        void actions.confirm(ids.filter((id) => !unknown.includes(id) && !isSetAside(ws.elementsById.get(id)!)));
      } else if ((key === "delete" || key === "backspace") && ids.length) {
        ev.preventDefault();
        void actions.exclude(ids);
      }
    };
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, [ws, actions, requestFrame]);

  return null;
}
