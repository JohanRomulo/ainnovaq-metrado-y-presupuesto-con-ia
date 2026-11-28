"use client";

import { useEffect, useMemo, useState } from "react";
import { Group, Panel, Separator, useDefaultLayout, usePanelRef } from "react-resizable-panels";

import { X } from "lucide-react";

import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/messages";
import { useMediaQuery } from "@/lib/use-media-query";
import { cn } from "@/lib/utils";

import { useBudgetActions } from "../actions";
import { indexBudget, useBudget, useBudgetContext } from "../data";
import { useBudgetStore } from "../store";
import type { Budget, BudgetIndex } from "../types";
import { useBudgetUndo } from "../undo-store";
import { BudgetBar, type Side } from "./budget-bar";
import { BudgetDetail } from "./budget-detail";
import { BudgetSheet } from "./budget-sheet";
import { BudgetTotals } from "./budget-totals";
import { CatalogPanel } from "./catalog-panel";
import { FloorSheet } from "./floor-summary";
import { MiniPlan } from "./mini-plan";
import { DuplicateDialog } from "./row-menus";
import { SheetDnd, useStep } from "./sheet-dnd";

import "../budget.css";

const separator = "bg-border transition-colors hover:bg-ring data-[separator=active]:bg-ring";

export function BudgetWorkspace({ budgetId }: { budgetId: number }) {
  const query = useBudget(budgetId);
  const b = query.data;
  const context = useBudgetContext(b?.takeoffId);
  const index = useMemo(() => (b ? indexBudget(b) : null), [b]);
  const narrow = useMediaQuery("(max-width: 1150px)");
  const [floating, setFloating] = useState<Side | null>(null);
  const reset = useBudgetStore((s) => s.reset);
  const center = useBudgetStore((s) => s.center);

  const left = usePanelRef();
  const right = usePanelRef();
  const layout = useDefaultLayout({ id: "budget-main", panelIds: narrow ? ["sheet"] : ["left", "sheet", "right"] });

  useEffect(() => {
    reset();
    useBudgetUndo.getState().clear();
  }, [budgetId, reset]);
  const delivered = context.data?.delivered ?? false;
  useEffect(() => useBudgetStore.getState().setReadOnly(delivered), [delivered]);

  useEffect(() => {
    if (!index) return;
    const { item, chapter, chooseItem, chooseChapter } = useBudgetStore.getState();
    if (item != null && !index.items.has(item)) chooseItem(null);
    if (chapter != null && !index.chapters.has(chapter)) chooseChapter(null);
  }, [index]);

  useEffect(() => {
    const onKey = (ev: KeyboardEvent) => {
      if (ev.key !== "Escape" || (ev.target as Element).closest("input, textarea, select, [role=dialog], [role=menu]")) return;
      useBudgetStore.getState().clear();
      setFloating(null);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);

  useEffect(() => {
    const onOpen = () => {
      if (narrow) setFloating("left");
      else left.current?.expand();
      window.setTimeout(() => document.querySelector<HTMLInputElement>("[data-catalog-search]")?.focus(), 50);
    };
    window.addEventListener("budget:open-catalog", onOpen);
    return () => window.removeEventListener("budget:open-catalog", onOpen);
  }, [narrow, left]);

  useEffect(() => {
    if (!narrow) return;
    return useBudgetStore.subscribe((s, prev) => {
      const chosen = s.item ?? s.chapter;
      if (chosen != null && chosen !== (prev.item ?? prev.chapter)) setFloating((f) => (f === "left" ? f : "right"));
    });
  }, [narrow]);

  const toggle = (side: Side) => {
    if (narrow) {
      setFloating((f) => (f === side ? null : side));
      return;
    }
    const panel = (side === "left" ? left : right).current;
    if (!panel) return;
    if (panel.isCollapsed()) panel.expand();
    else panel.collapse();
  };

  const error = query.error ?? context.error;
  if (error) {
    return (
      <div className="grid h-screen place-items-center p-6">
        <Notice tone="error">{error instanceof Error ? error.message : errorMessage(undefined)}</Notice>
      </div>
    );
  }
  if (!b || !index || !context.data) {
    return <div className="grid h-screen place-items-center text-muted-foreground">Cargando el presupuesto…</div>;
  }

  const readOnly = context.data.delivered;
  const detail = <BudgetDetail b={b} index={index} context={context.data} />;
  const catalog = (
    <div className="flex h-full min-h-0 flex-col bg-panel">
      <CatalogPanel b={b} index={index} />
      <MiniPlan index={index} context={context.data} />
    </div>
  );

  return (
    <div className="grid h-screen grid-cols-[minmax(0,1fr)] grid-rows-[52px_minmax(0,1fr)_auto] overflow-hidden">
      <BudgetBar b={b} context={context.data} onToggle={toggle} />
      {!readOnly && <UndoKey b={b} />}
      {!readOnly && <MoveKeys b={b} index={index} />}
      <DuplicateDialog b={b} index={index} />
      <SheetDnd b={b} index={index}>
        <div className="relative min-h-0">
          <Group orientation="horizontal" id="budget-main" defaultLayout={layout.defaultLayout} onLayoutChanged={layout.onLayoutChanged}>
            {!narrow && (
              <>
                <Panel id="left" panelRef={left} defaultSize={280} minSize={220} maxSize={520} collapsible groupResizeBehavior="preserve-pixel-size">
                  {catalog}
                </Panel>
                <Separator className={cn("w-[5px]", separator)} />
              </>
            )}
            <Panel id="sheet" minSize={360}>
              {center === "floors" ? <FloorSheet b={b} /> : <BudgetSheet b={b} index={index} context={context.data} />}
            </Panel>
            {!narrow && (
              <>
                <Separator className={cn("w-[5px]", separator)} />
                <Panel id="right" panelRef={right} defaultSize={320} minSize={220} maxSize={520} collapsible groupResizeBehavior="preserve-pixel-size">
                  {detail}
                </Panel>
              </>
            )}
          </Group>
          {narrow && floating && (
            <div
              className={cn(
                "absolute top-0 bottom-0 z-25 w-[min(340px,86vw)] shadow-overlay",
                floating === "left" ? "left-0 border-r" : "right-0 border-l",
              )}
            >
              <Button
                variant="ghost"
                size="icon-xs"
                title="Cerrar"
                className="absolute top-1.5 right-1.5 z-10"
                onClick={() => setFloating(null)}
              >
                <X />
              </Button>
              {floating === "left" ? catalog : detail}
            </div>
          )}
        </div>
      </SheetDnd>
      <BudgetTotals b={b} index={index} readOnly={readOnly} />
    </div>
  );
}

function UndoKey({ b }: { b: Budget }) {
  const actions = useBudgetActions(b);
  useEffect(() => {
    const onKey = (ev: KeyboardEvent) => {
      if (!(ev.ctrlKey || ev.metaKey) || ev.key.toLowerCase() !== "z" || ev.shiftKey) return;
      if ((ev.target as Element).closest("input, textarea, select")) return;
      ev.preventDefault();
      void actions.undo();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [actions]);
  return null;
}

function MoveKeys({ b, index }: { b: Budget; index: BudgetIndex }) {
  const step = useStep(b, index);
  useEffect(() => {
    const onKey = (ev: KeyboardEvent) => {
      if (!ev.altKey || (ev.key !== "ArrowUp" && ev.key !== "ArrowDown")) return;
      if ((ev.target as Element).closest("input, textarea, select")) return;
      const { item, chapter } = useBudgetStore.getState();
      const moved = item != null ? { kind: "item" as const, id: item } : chapter != null ? { kind: "chapter" as const, id: chapter } : null;
      if (!moved) return;
      ev.preventDefault();
      step(moved, ev.key === "ArrowUp" ? -1 : 1);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [step]);
  return null;
}
