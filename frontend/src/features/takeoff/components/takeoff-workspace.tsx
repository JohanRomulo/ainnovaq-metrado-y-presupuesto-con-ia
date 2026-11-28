"use client";

import { useEffect, useRef, useState } from "react";
import { Group, Panel, Separator, useDefaultLayout, usePanelRef } from "react-resizable-panels";

import { Notice } from "@/components/notice";
import { errorMessage } from "@/lib/messages";
import { useMediaQuery } from "@/lib/use-media-query";
import { cn } from "@/lib/utils";

import { useWorkspace } from "../data";
import { frameElements } from "../canvas-commands";
import { useTakeoffStore } from "../store";
import { useUndoStore } from "../undo-store";
import { BottomPanel } from "./bottom-panel";
import { Inspector } from "./inspector";
import { LeftPanel } from "./left-panel";
import { ReviewKeys } from "./review-keys";
import { TakeoffCanvas } from "./takeoff-canvas";
import { type PanelSide, WorkspaceBar } from "./workspace-bar";

import "../workspace.css";

const separator = "bg-border transition-colors hover:bg-ring data-[separator=active]:bg-ring";

export function TakeoffWorkspace({ drawingSetId }: { drawingSetId: number }) {
  const workspace = useWorkspace(drawingSetId);
  const { drawingId, setDrawing, reset } = useTakeoffStore();
  const narrow = useMediaQuery("(max-width: 1150px)");
  const [floating, setFloating] = useState<"left" | "right" | null>(null);

  const left = usePanelRef();
  const right = usePanelRef();
  const bottom = usePanelRef();
  const outer = useDefaultLayout({ id: "takeoff-outer", panelIds: narrow ? ["main"] : ["left", "main"] });
  const inner = useDefaultLayout({ id: "takeoff-inner", panelIds: ["top", "bottom"] });
  const top = useDefaultLayout({ id: "takeoff-top", panelIds: narrow ? ["canvas"] : ["canvas", "right"] });

  useEffect(() => {
    reset();
    useUndoStore.getState().clear();
  }, [drawingSetId, reset]);
  const ws = workspace.data;

  const correcting = useTakeoffStore((s) => s.correction != null);
  useEffect(() => {
    if (correcting && !narrow && right.current?.isCollapsed()) right.current.expand();
  }, [correcting, narrow, right]);
  const floats = narrow && correcting ? "right" : floating;

  const linked = useRef(false);
  useEffect(() => {
    if (!ws || linked.current) return;
    linked.current = true;
    const id = Number(window.location.hash.match(/linea=(\d+)/)?.[1]);
    const line = ws.lines.find((l) => l.id === id);
    if (!line) return;
    const store = useTakeoffStore.getState();
    store.setTab("sheet");
    if (!store.openLines.has(line.key)) store.toggleOpenLine(line.key);
    store.chooseLine(line.key);
    window.setTimeout(() => frameElements(ws, line.elementIds), 300);
  }, [ws]);
  useEffect(() => {
    if (ws && (drawingId == null || !ws.drawings.some((d) => d.id === drawingId))) setDrawing(ws.drawings[0]?.id ?? null);
  }, [ws, drawingId, setDrawing]);

  const toggle = (side: PanelSide) => {
    if (narrow && side !== "bottom") {
      setFloating((f) => (f === side ? null : side));
      return;
    }
    const panel = { left, right, bottom }[side].current;
    if (!panel) return;
    if (panel.isCollapsed()) panel.expand();
    else panel.collapse();
  };

  if (workspace.isError) {
    return (
      <div className="grid h-screen place-items-center p-6">
        <Notice tone="error">{workspace.error instanceof Error ? workspace.error.message : errorMessage(undefined)}</Notice>
      </div>
    );
  }
  if (!ws || drawingId == null) {
    return <div className="grid h-screen place-items-center text-muted-foreground">Cargando el metrado…</div>;
  }

  const leftPanel = <LeftPanel ws={ws} drawingId={drawingId} />;
  const rightPanel = <Inspector ws={ws} />;

  return (
    <div className="grid h-screen grid-cols-[minmax(0,1fr)] grid-rows-[52px_minmax(0,1fr)] overflow-hidden">
      <WorkspaceBar ws={ws} onTogglePanel={toggle} />
      <ReviewKeys ws={ws} />
      <div className="relative min-h-0">
        <Group orientation="horizontal" id="takeoff-outer" defaultLayout={outer.defaultLayout} onLayoutChanged={outer.onLayoutChanged}>
          {!narrow && (
            <>
              <Panel id="left" panelRef={left} defaultSize={272} minSize={200} maxSize={520} collapsible groupResizeBehavior="preserve-pixel-size">
                {leftPanel}
              </Panel>
              <Separator className={cn("w-[5px]", separator)} />
            </>
          )}
          <Panel id="main" minSize={300}>
            <Group orientation="vertical" id="takeoff-inner" defaultLayout={inner.defaultLayout} onLayoutChanged={inner.onLayoutChanged}>
              <Panel id="top" minSize={160}>
                <Group orientation="horizontal" id="takeoff-top" defaultLayout={top.defaultLayout} onLayoutChanged={top.onLayoutChanged}>
                  <Panel id="canvas" minSize={240}>
                    <TakeoffCanvas ws={ws} drawingId={drawingId} />
                  </Panel>
                  {!narrow && (
                    <>
                      <Separator className={cn("w-[5px]", separator)} />
                      <Panel id="right" panelRef={right} defaultSize={320} minSize={200} maxSize={520} collapsible groupResizeBehavior="preserve-pixel-size">
                        {rightPanel}
                      </Panel>
                    </>
                  )}
                </Group>
              </Panel>
              <Separator className={cn("h-[5px]", separator)} />
              <Panel id="bottom" panelRef={bottom} defaultSize={300} minSize={120} maxSize={640} collapsible groupResizeBehavior="preserve-pixel-size">
                <BottomPanel ws={ws} />
              </Panel>
            </Group>
          </Panel>
        </Group>
        {narrow && floats && (
          <div
            className={cn(
              "absolute top-0 bottom-0 z-25 w-[min(330px,86vw)] shadow-overlay",
              floats === "left" ? "left-0 border-r" : "right-0 border-l",
            )}
          >
            {floats === "left" ? leftPanel : rightPanel}
          </div>
        )}
      </div>
    </div>
  );
}
