"use client";

import { useQuery } from "@tanstack/react-query";
import { Eye, EyeOff, Hand, PanelTopClose, PanelTopOpen, Minus, MousePointer2, PenTool, Plus, Ruler, Scan, SquareDashedMousePointer, SquarePlus } from "lucide-react";
import { useTheme } from "next-themes";
import { memo, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { api, unwrap } from "@/lib/api/client";
import { cn } from "@/lib/utils";

import { useCanvasCommands } from "../canvas-commands";
import { useDrawing } from "../data";
import { DrawingModeSwitch, drawingStyle, markTheme, useDrawingMode } from "../drawing-mode";
import { useEditStore } from "../edit-store";
import { area, box, type Box, type Point, pointsAttr, snapPoint } from "../geometry";
import { LINEAR_CLASSES, isPlan, viewKind } from "../labels";
import { isSetAside } from "../rules";
import { useCorrections } from "../corrections";
import { elementClasses, elementColor, type ElementCorrection, type Filters, isVisible, type PaintState, type Theme } from "../paint";
import { type Tool, useTakeoffStore } from "../store";
import type { ViewBox } from "../drawing";
import type { DetectedElement, View, Workspace } from "../types";
import { bigEnough, renderWindow, type RenderWindow, stillFits, touches } from "../viewport";
import { AddPanel, EditLayer, useCanvasEditing } from "./canvas-editing";
import { sidesOf } from "./correction-dialogs";
import { ColorBar, FocusBar, Legend, Minimap, type MinimapHandle, SelectionIndicator, Tooltip, type TooltipHandle } from "./canvas-overlays";

function firstView(views: View[], elements: DetectedElement[]): View | undefined {
  const count = new Map<number, number>();
  for (const e of elements) count.set(e.viewId, (count.get(e.viewId) ?? 0) + 1);
  const plans = views.filter((v) => isPlan(v) && v.outline.length);
  return plans.reduce<View | undefined>((best, v) => (!best || (count.get(v.id) ?? 0) > (count.get(best.id) ?? 0) ? v : best), undefined);
}

const ElementShape = memo(function ElementShape({ id, outline, linear, className, color }: { id: number; outline: Point[]; linear: boolean; className: string; color: string }) {
  const props = { "data-id": id, points: pointsAttr(outline), className, style: { stroke: color, fill: linear ? "none" : color } };
  return linear ? <polyline {...props} /> : <polygon {...props} />;
});

const ElementLayer = memo(function ElementLayer({
  ws,
  elements,
  paint,
  theme,
  corrected,
}: {
  ws: Workspace;
  elements: DetectedElement[];
  paint: PaintState;
  theme: Theme;
  corrected?: Map<number, ElementCorrection>;
}) {
  return (
    <g transform="scale(1,-1)">
      {elements.map((e) => {
        const linear = LINEAR_CLASSES.has(e.elementClass) || e.outline.length < 3;
        return (
          <ElementShape
            key={e.id}
            id={e.id}
            outline={e.outline}
            linear={linear}
            className={cn("el", linear ? "lin" : "pol", elementClasses(ws, e, paint))}
            color={elementColor(ws, e, paint.mode, theme, corrected)}
          />
        );
      })}
    </g>
  );
});

type ToolDef = { tool: Tool; icon: typeof Hand; title: string };

const VIEW_TOOLS: ToolDef[] = [
  { tool: "select", icon: MousePointer2, title: "Seleccionar (V) · clic, Shift + clic suma" },
  { tool: "area", icon: SquareDashedMousePointer, title: "Seleccionar por área (R) · también Shift + arrastrar" },
  { tool: "pan", icon: Hand, title: "Solo mirar (H): mueve el plano sin tocar nada · también arrastrar en vacío o la rueda" },
];
const EDIT_TOOLS: ToolDef[] = [
  { tool: "add", icon: SquarePlus, title: "Agregar un elemento que la IA no vio (A): eliges el tipo y lo dibujas" },
  { tool: "edit", icon: PenTool, title: "Editar la forma (E): arrastra los vértices o el elemento; medidas en el inspector" },
];
const MEASURE_TOOLS: ToolDef[] = [{ tool: "measure", icon: Ruler, title: "Regla (M): clic en dos puntos" }];

export function TakeoffCanvas({ ws, drawingId }: { ws: Workspace; drawingId: number }) {
  const { resolvedTheme } = useTheme();
  const { mode: drawingMode } = useDrawingMode();
  const theme: Theme = markTheme(drawingMode, resolvedTheme === "light" ? "light" : "dark");
  const svgQuery = useDrawing(drawingId);
  const drawing = svgQuery.data ?? null;

  const store = useTakeoffStore();
  const { selection, line, mode, withoutLine, hiddenClasses, states, showSetAside, veilOutside, search, view, tool, focus, correction } = store;
  const sidesPick = useTakeoffStore((s) => s.sides);
  const focused = useMemo(() => (focus ? new Set(focus.ids) : null), [focus]);

  const containerRef = useRef<HTMLDivElement>(null);
  const svgRef = useRef<SVGSVGElement>(null);
  const viewBox = useRef<ViewBox | null>(null);
  const startWidth = useRef<number | null>(null);
  const minimap = useRef<MinimapHandle>(null);
  const tooltip = useRef<TooltipHandle>(null);
  const [zoom, setZoom] = useState(100);
  const [viewWidth, setViewWidth] = useState(1);
  const [drawnWindow, setDrawnWindow] = useState<RenderWindow | null>(null);

  const views = useMemo(() => [...ws.views.values()].filter((v) => v.sheet.drawingId === drawingId), [ws.views, drawingId]);
  const elements = useMemo(
    () => ws.elements.filter((e) => ws.views.get(e.viewId)?.sheet.drawingId === drawingId),
    [ws.elements, ws.views, drawingId],
  );
  const filters: Filters = useMemo(() => ({ hiddenClasses, states, showSetAside, search }), [hiddenClasses, states, showSetAside, search]);
  const draft = useEditStore((s) => s.draft);
  const visible = useMemo(
    () => elements.filter((e) => isVisible(e, filters) || !!focused?.has(e.id)).map((e) => (draft?.id === e.id ? { ...e, outline: draft.outline } : e)),
    [elements, filters, draft, focused],
  );
  const corrections = useCorrections(ws, mode === "sides");
  const corrected = useMemo(() => {
    if (mode !== "sides") return undefined;
    const map = new Map<number, ElementCorrection>();
    for (const a of corrections.data?.adjustments ?? []) {
      const partial = a.sides != null || a.faces != null || a.ratio != null;
      if (partial) map.set(a.elementId!, "PARTIAL");
      else if (a.excluded && !map.has(a.elementId!)) map.set(a.elementId!, "EXCLUDED");
    }
    return map;
  }, [mode, corrections.data]);
  const exposedSides = useMemo(() => {
    if (mode !== "sides") return [];
    const byId = new Map(elements.map((e) => [e.id, e]));
    return (corrections.data?.adjustments ?? []).flatMap((a) => {
      const e = byId.get(a.elementId!);
      if (!e || !a.sides?.length || ws.rules.get(a.takeoffRuleId!)?.formula !== "PERIMETER_X_HEIGHT") return [];
      const sides = sidesOf(e);
      return a.sides.filter((i) => i < sides.length).map((i) => ({ key: `${e.id}:${a.takeoffRuleId}:${i}`, side: sides[i] }));
    });
  }, [mode, corrections.data, elements, ws.rules]);
  const paint: PaintState = useMemo(
    () => ({
      mode,
      withoutLine,
      selection,
      highlighted: focused ?? (line != null ? new Set(ws.lines.find((l) => l.key === line)?.elementIds ?? []) : null),
      focusing: focused != null,
      onlyHighlighted: correction != null && line != null,
      changes: new Map((ws.changes?.elements ?? []).map((c) => [c.id, c.change])),
    }),
    [mode, withoutLine, selection, line, ws.lines, ws.changes, focused, correction],
  );

  const previousId = ws.changes?.previousDrawingSetId ?? null;
  const previous = useQuery({
    queryKey: ["drawing-set-elements", previousId],
    enabled: mode === "change" && previousId != null,
    staleTime: Infinity,
    queryFn: () => unwrap(api.GET("/api/drawing-sets/{id}/elements", { params: { path: { id: previousId! } } })),
  });
  const pickSides = useMemo(() => {
    if (correction?.kind !== "correct" || sidesPick.element == null) return [];
    const e = ws.elementsById.get(sidesPick.element);
    return e ? sidesOf(e).map((side, i) => ({ i, side, on: sidesPick.sides.includes(i) })) : [];
  }, [correction, sidesPick, ws.elementsById]);
  const ghosts = useMemo(() => {
    if (mode !== "change" || !previous.data) return [];
    const removed = new Set((ws.changes?.elements ?? []).filter((c) => c.change === "REMOVED").map((c) => c.id));
    return previous.data.filter((e) => e.id != null && removed.has(e.id)).map((e) => ({ id: e.id!, outline: (e.outline ?? []) as [number, number][] }));
  }, [mode, previous.data, ws.changes]);
  const drawn = useMemo(() => {
    if (!drawnWindow) return [];
    const { selection: chosen, highlighted } = paint;
    const shown = visible.filter(
      (e) => draft?.id === e.id || (touches(drawnWindow, e) && (chosen.has(e.id) || !!highlighted?.has(e.id) || bigEnough(drawnWindow, e))),
    );
    const size = (e: DetectedElement) => (LINEAR_CLASSES.has(e.elementClass) || e.outline.length < 3 ? 0 : Math.abs(area(e.outline)));
    return shown
      .map((e) => ({ e, aside: isSetAside(e) ? 1 : 0, size: size(e) }))
      .sort((a, b) => b.aside - a.aside || b.size - a.size)
      .map((x) => x.e);
  }, [visible, drawnWindow, paint, draft]);
  const marked = useMemo(
    () => (mode === "change" ? [] : drawn.filter((e) => (ws.alertsOfElement.get(e.id) ?? []).some((a) => a.code === "VALIDATION_RULE"))),
    [mode, drawn, ws.alertsOfElement],
  );

  const apply = useCallback(() => {
    const vb = viewBox.current;
    if (!vb || !svgRef.current || !drawing) return;
    svgRef.current.setAttribute("viewBox", vb.map((v) => v.toFixed(3)).join(" "));
    minimap.current?.setViewBox(vb);
    setZoom(Math.round(((startWidth.current ?? drawing.total[2]) / vb[2]) * 100));
    setViewWidth(vb[2]);
    const view: Box = [vb[0], -vb[1] - vb[3], vb[0] + vb[2], -vb[1]];
    const pixels = svgRef.current.clientWidth;
    setDrawnWindow((current) => (current && stillFits(current, view, pixels) ? current : renderWindow(view, pixels)));
  }, [drawing]);

  const frame = useCallback(
    (target: Box | null, margin = 0.12, minSide = 0) => {
      const container = containerRef.current;
      if (!container || !drawing) return;
      const [tx, ty, tw, th] = drawing.total;
      let [x0, y0, x1, y1] = target ?? [tx, -ty - th, tx + tw, -ty];
      if (minSide) {
        const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        const hw = Math.max(x1 - x0, minSide) / 2, hh = Math.max(y1 - y0, minSide) / 2;
        [x0, y0, x1, y1] = [cx - hw, cy - hh, cx + hw, cy + hh];
      }
      const rect = container.getBoundingClientRect();
      const ratio = rect.width / Math.max(rect.height, 1);
      let w = Math.max(x1 - x0, 2) * (1 + 2 * margin);
      let h = Math.max(y1 - y0, 2) * (1 + 2 * margin);
      if (w / h < ratio) w = h * ratio;
      else h = w / ratio;
      const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
      viewBox.current = [cx - w / 2, -cy - h / 2, w, h];
      apply();
    },
    [drawing, apply],
  );

  const currentBox = useCallback((): Box | null => {
    const vb = viewBox.current;
    return vb ? [vb[0], -vb[1] - vb[3], vb[0] + vb[2], -vb[1]] : null;
  }, []);

  useEffect(() => {
    if (!drawing) return;
    const kept = ws.onlyKeptViews ? views.flatMap((v) => v.outline) : [];
    const start = firstView(views, elements)?.outline ?? (kept.length ? kept : null);
    startWidth.current = null;
    frame(start ? box(start) : null, start ? 0.06 : 0.02);
    startWidth.current = viewBox.current?.[2] ?? null;
    apply();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [drawing]);

  const frameRequest = useCanvasCommands((s) => s.frame);
  useEffect(() => {
    if (frameRequest) frame(frameRequest.box, frameRequest.margin, frameRequest.minSide);
  }, [frameRequest, frame]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;
    const observer = new ResizeObserver(() => frame(currentBox(), 0));
    observer.observe(container);
    return () => observer.disconnect();
  }, [frame, currentBox]);

  const toSvg = useCallback((clientX: number, clientY: number): [number, number] => {
    const vb = viewBox.current!;
    const r = svgRef.current!.getBoundingClientRect();
    return [vb[0] + ((clientX - r.left) / r.width) * vb[2], vb[1] + ((clientY - r.top) / r.height) * vb[3]];
  }, []);

  const world = useCallback(
    (clientX: number, clientY: number): Point => {
      const [x, y] = toSvg(clientX, clientY);
      return snapPoint([x, -y]);
    },
    [toSvg],
  );
  const editing = useCanvasEditing(ws, drawingId, world);

  const zoomBy = useCallback(
    (factor: number, at?: [number, number]) => {
      const vb = viewBox.current;
      if (!vb || !drawing) return;
      const [x, y, w, h] = vb;
      const [cx, cy] = at ?? [x + w / 2, y + h / 2];
      const nw = Math.min(Math.max(w * factor, 0.5), drawing.total[2] * 1.5);
      const nh = h * (nw / w);
      viewBox.current = [cx - (cx - x) * (nw / w), cy - (cy - y) * (nh / h), nw, nh];
      apply();
    },
    [drawing, apply],
  );

  useEffect(() => {
    const svg = svgRef.current;
    if (!svg) return;
    const onWheel = (ev: WheelEvent) => {
      ev.preventDefault();
      zoomBy(ev.deltaY > 0 ? 1.15 : 1 / 1.15, toSvg(ev.clientX, ev.clientY));
    };
    svg.addEventListener("wheel", onWheel, { passive: false });
    return () => svg.removeEventListener("wheel", onWheel);
  }, [zoomBy, toSvg, drawing]);

  const drag = useRef<{ x: number; y: number; cx: number; cy: number; vb: ViewBox; area: boolean; moved: boolean } | null>(null);
  const [areaRect, setAreaRect] = useState<[number, number, number, number] | null>(null);

  const onPointerDown = (ev: React.PointerEvent<SVGSVGElement>) => {
    if (!viewBox.current || ev.button > 1) return;
    if (editing.onPointerDown(ev)) return;
    const onElement = (ev.target as SVGElement).dataset?.id != null || (ev.target as SVGElement).dataset?.side != null;
    if (onElement && tool === "select" && ev.button === 0) return;
    const [x, y] = toSvg(ev.clientX, ev.clientY);
    const area = ev.button === 0 && (ev.shiftKey || tool === "area");
    drag.current = { x, y, cx: ev.clientX, cy: ev.clientY, vb: [...viewBox.current], area, moved: false };
    ev.currentTarget.setPointerCapture(ev.pointerId);
  };

  const onPointerMove = (ev: React.PointerEvent<SVGSVGElement>) => {
    if (editing.onPointerMove(ev)) return;
    const d = drag.current;
    if (!d) {
      const id = (ev.target as SVGElement).dataset?.id;
      tooltip.current?.show(id != null ? (ws.elementsById.get(Number(id)) ?? null) : null, ev.clientX, ev.clientY);
      return;
    }
    if (Math.hypot(ev.clientX - d.cx, ev.clientY - d.cy) > 3) d.moved = true;
    if (d.area) {
      const [x, y] = toSvg(ev.clientX, ev.clientY);
      setAreaRect([Math.min(x, d.x), Math.min(y, d.y), Math.abs(x - d.x), Math.abs(y - d.y)]);
      return;
    }
    const r = ev.currentTarget.getBoundingClientRect();
    ev.currentTarget.classList.add("panning");
    viewBox.current = [
      d.vb[0] - ((ev.clientX - d.cx) / r.width) * d.vb[2],
      d.vb[1] - ((ev.clientY - d.cy) / r.height) * d.vb[3],
      d.vb[2],
      d.vb[3],
    ];
    apply();
  };

  const onPointerUp = (ev: React.PointerEvent<SVGSVGElement>) => {
    ev.currentTarget.classList.remove("panning");
    if (editing.onPointerUp(ev)) return;
    const d = drag.current;
    drag.current = null;
    if (!d) return;
    if (d.area && areaRect) {
      const [rx, ry, rw, rh] = areaRect;
      const [x0, x1, y0, y1] = [rx, rx + rw, -(ry + rh), -ry];
      const ids = visible
        .filter((e) => (!focused || focused.has(e.id)) && e.outline.every(([px, py]) => px >= x0 && px <= x1 && py >= y0 && py <= y1))
        .map((e) => e.id);
      setAreaRect(null);
      if (ids.length) store.select(ids, { add: (ev.shiftKey && tool !== "area") || !!focus?.pick });
    } else if (!d.moved && !d.area && tool !== "pan") {
      if (focus?.pick) store.select([], { fromPlan: false });
      else store.clearSelection();
    }
  };

  const stack = useRef<{ x: number; y: number; ids: number[]; index: number } | null>(null);
  const onClick = (ev: React.MouseEvent<SVGSVGElement>) => {
    const target = ev.target as SVGElement;
    if (target.dataset?.side != null && sidesPick.element != null) {
      store.toggleSide(sidesPick.element, Number(target.dataset.side));
      return;
    }
    const id = target.dataset?.id;
    if (id == null || (tool !== "select" && tool !== "edit")) return;
    const here = [
      ...new Set(
        document
          .elementsFromPoint(ev.clientX, ev.clientY)
          .map((n) => (n as SVGElement).dataset?.id)
          .filter((x): x is string => x != null)
          .map(Number),
      ),
    ];
    let chosen = Number(id);
    const s = stack.current;
    const again = s && Math.hypot(ev.clientX - s.x, ev.clientY - s.y) < 4 && here.length > 1 && here.every((x) => s.ids.includes(x));
    if (again && !ev.shiftKey && !correction) {
      const index = (s.index + 1) % s.ids.length;
      stack.current = { ...s, index };
      chosen = s.ids[index];
    } else {
      stack.current = { x: ev.clientX, y: ev.clientY, ids: here.length ? here : [chosen], index: 0 };
      if (here.length > 1 && !correction) toast.info(`Hay ${here.length} elementos en este punto: vuelve a hacer clic para pasar al de abajo`, { id: "stacked" });
    }
    store.select([chosen], { add: ev.shiftKey || correction != null || !!focus?.pick });
  };

  const onDoubleClick = (ev: React.MouseEvent<SVGSVGElement>) => {
    if (editing.onDoubleClick()) return;
    const id = (ev.target as SVGElement).dataset?.id;
    const e = id != null ? ws.elementsById.get(Number(id)) : undefined;
    if (e) frame(box(e.outline), 0.15, 10);
  };

  const frameSelection = useCallback(() => {
    const ids = selection.size ? [...selection] : line != null ? ws.lines.find((l) => l.key === line)?.elementIds ?? [] : [];
    const pts = ids.flatMap((id) => ws.elementsById.get(id)?.outline ?? []);
    if (pts.length) frame(box(pts), 0.15, 10);
  }, [selection, line, ws, frame]);

  useEffect(() => {
    const onKey = (ev: KeyboardEvent) => {
      if ((ev.target as HTMLElement).matches("input, select, textarea") || ev.ctrlKey || ev.metaKey || ev.altKey) return;
      if (editing.onKey(ev)) return;
      const key = ev.key.toLowerCase();
      const editTool = (t: Tool) => (ws.approved ? toast.info("El metrado está aprobado: es de solo lectura") : store.setTool(t));
      if (key === "escape") {
        store.clearSelection();
        useEditStore.getState().setMeasure(null);
      } else if (key === "f") frameSelection();
      else if (key === "v") store.setTool("select");
      else if (key === "r") store.setTool("area");
      else if (key === "h") store.setTool("pan");
      else if (key === "m") store.setTool("measure");
      else if (key === "a") editTool("add");
      else if (key === "e") editTool("edit");
      else if (key === "o") store.togglePanels();
    };
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, [store, frameSelection, editing, ws.approved]);

  return (
    <div ref={containerRef} className={cn("relative h-full min-h-0 w-full overflow-hidden", `mode-${drawingMode}`)} style={drawingStyle(drawingMode)}>
      {svgQuery.isError && <p className="p-6 text-danger">No se pudo cargar el dibujo del plano.</p>}
      {svgQuery.isLoading && <p className="absolute top-1/2 left-1/2 -translate-1/2 text-subtle">Cargando el dibujo del plano…</p>}
      <svg
        ref={svgRef}
        className={cn("takeoff-canvas", focus?.index != null && "focusing", tool === "pan" && "cursor-grab", (tool === "add" || tool === "measure") && "cursor-crosshair")}
        xmlns="http://www.w3.org/2000/svg"
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={onPointerUp}
        onClick={onClick}
        onDoubleClick={onDoubleClick}
        onPointerLeave={() => tooltip.current?.show(null, 0, 0)}
      >
        {drawing && (
          <>
            <g id={`takeoff-drawing-${drawingId}`} className="drawing" transform="scale(1,-1)" fill="none" dangerouslySetInnerHTML={{ __html: drawing.markup }} />
            {ws.onlyKeptViews && veilOutside && <OutsideVeil views={views} total={drawing.total} color={drawingStyle(drawingMode).background as string} />}
            <ViewFrames views={views} active={view} />
            <ElementLayer ws={ws} elements={drawn} paint={paint} theme={theme} corrected={corrected} />
            {exposedSides.length > 0 && (
              <g transform="scale(1,-1)" pointerEvents="none">
                {exposedSides.map(({ key, side: [x1, y1, x2, y2] }) => (
                  <line key={key} x1={x1} y1={y1} x2={x2} y2={y2} stroke="#f59e0b" strokeWidth={4} strokeLinecap="round" vectorEffect="non-scaling-stroke" />
                ))}
              </g>
            )}
            {pickSides.length > 0 && (
              <g transform="scale(1,-1)">
                {pickSides.map(({ i, side: [x1, y1, x2, y2], on }) => (
                  <line
                    key={i}
                    data-side={i}
                    className="side-pick"
                    x1={x1}
                    y1={y1}
                    x2={x2}
                    y2={y2}
                    stroke={on ? "#f59e0b" : "#a1a1aa"}
                    strokeOpacity={on ? 1 : 0.8}
                    strokeWidth={on ? 7 : 5}
                    strokeLinecap="round"
                    vectorEffect="non-scaling-stroke"
                  >
                    <title>{`Lado ${i + 1}: ${on ? "expuesto, lleva la partida" : "no lleva la partida"} · clic para cambiar`}</title>
                  </line>
                ))}
              </g>
            )}
            <g transform="scale(1,-1)">
              {ghosts.map((g) => (
                <polygon key={g.id} className="ghost" points={pointsAttr(g.outline)} />
              ))}
            </g>
            <g className="pointer-events-none">
              {marked.map((e) => {
                const [x0, , x1, y1] = box(e.outline);
                return <circle key={e.id} cx={(x0 + x1) / 2} cy={-y1 - 0.25} r={0.15} fill="#f59e0b" />;
              })}
            </g>
            {areaRect && <rect className="selection-rect" x={areaRect[0]} y={areaRect[1]} width={areaRect[2]} height={areaRect[3]} />}
            <EditLayer viewWidth={viewWidth} cursor={editing.cursor} editable={editing.editable} />
          </>
        )}
      </svg>

      <div className="canvas-float absolute top-3 left-3 flex max-h-[calc(100%-24px)] flex-col gap-1 overflow-y-auto p-1 [scrollbar-width:thin]">
        <ToolGroup title="Ver" hint="Navegar: no cambia nada del metrado" tools={VIEW_TOOLS} current={tool} onChoose={store.setTool} />
        {!ws.approved && (
          <>
            <hr className="mx-1 my-0.5 border-border" />
            <ToolGroup title="Editar" tools={EDIT_TOOLS} current={tool} onChoose={store.setTool} />
          </>
        )}
        <hr className="mx-1 my-0.5 border-border" />
        <ToolGroup title="Medir" tools={MEASURE_TOOLS} current={tool} onChoose={store.setTool} />
        <Button variant="ghost" size="icon" title="Encuadrar la selección (F)" onClick={frameSelection}>
          <Scan />
        </Button>
        <hr className="mx-1 my-0.5 border-border" />
        <DrawingModeSwitch />
        {ws.onlyKeptViews && (
          <Button
            variant="ghost"
            size="icon"
            title={veilOutside ? "Ver normal lo que no se procesó" : "Atenuar lo que no se procesó"}
            aria-label="Atenuar lo que no se procesó"
            aria-pressed={veilOutside}
            onClick={store.toggleVeilOutside}
            className={cn(veilOutside && "border-border-strong bg-elevated")}
          >
            {veilOutside ? <EyeOff /> : <Eye />}
          </Button>
        )}
      </div>
      {tool === "add" && !ws.approved && <AddPanel ws={ws} />}

      {!store.panelsHidden && <ColorBar ws={ws} />}
      {focus ? <FocusBar ws={ws} /> : !store.panelsHidden && <SelectionIndicator ws={ws} />}
      {!store.panelsHidden && <Legend ws={ws} visible={visible} theme={theme} />}
      {drawing && (
        <Minimap
          ref={minimap}
          total={drawing.total}
          markup={drawing.markup}
          hidden={store.panelsHidden}
          onMove={(cx, cy) => {
            const vb = viewBox.current;
            if (!vb) return;
            viewBox.current = [cx - vb[2] / 2, cy - vb[3] / 2, vb[2], vb[3]];
            apply();
          }}
        />
      )}
      <Tooltip ref={tooltip} ws={ws} theme={theme} />
      <div className="canvas-float absolute right-3 bottom-3 flex items-center gap-0.5 p-[3px]">
        <Button variant="ghost" size="icon-sm" title="Alejar" onClick={() => zoomBy(1.3)}>
          <Minus />
        </Button>
        <span className="w-[46px] text-center text-[11.5px] text-muted-foreground">{zoom} %</span>
        <Button variant="ghost" size="icon-sm" title="Acercar" onClick={() => zoomBy(1 / 1.3)}>
          <Plus />
        </Button>
        <span className="mx-0.5 h-4 w-px bg-border" />
        <Button
          variant="ghost"
          size="icon-sm"
          title={store.panelsHidden ? "Mostrar los paneles del plano (O)" : "Ocultar los paneles del plano: colores, leyenda, minimapa e indicador (O)"}
          aria-label="Ocultar los paneles del plano"
          aria-pressed={store.panelsHidden}
          onClick={store.togglePanels}
          className={cn(store.panelsHidden && "bg-elevated text-foreground")}
        >
          {store.panelsHidden ? <PanelTopOpen /> : <PanelTopClose />}
        </Button>
      </div>
    </div>
  );
}

const OutsideVeil = memo(function OutsideVeil({ views, total, color }: { views: View[]; total: ViewBox; color: string }) {
  const [x, y, w, h] = total;
  const margin = 2 * Math.max(w, h);
  const area = { x: x - margin, y: y - margin, width: w + 2 * margin, height: h + 2 * margin };
  return (
    <>
      <mask id="outside-veil-mask" maskUnits="userSpaceOnUse" {...area}>
        <rect {...area} fill="white" />
        <g transform="scale(1,-1)">
          {views
            .filter((v) => v.outline.length)
            .map((v) => (
              <polygon key={v.id} points={pointsAttr(v.outline)} fill="black" />
            ))}
        </g>
      </mask>
      <rect {...area} className="outside-veil" style={{ fill: color }} mask="url(#outside-veil-mask)" />
    </>
  );
});

function ViewFrames({ views, active }: { views: View[]; active: number | null }) {
  return (
    <>
      <g transform="scale(1,-1)">
        {views
          .filter((v) => v.outline.length)
          .map((v) => (
            <polygon key={v.id} className={cn("view-frame", active === v.id && "active")} points={pointsAttr(v.outline)} />
          ))}
      </g>
      <g>
        {views
          .filter((v) => v.outline.length)
          .map((v) => {
            const [x0, , x1, y1] = box(v.outline);
            return (
              <text key={v.id} className="view-title" x={x0} y={-y1 - 0.9} fontSize={Math.max(0.55, Math.min(1.1, (x1 - x0) / 22))}>
                {`${v.sheet.code ?? ""} · ${v.title ?? viewKind(v)}`}
              </text>
            );
          })}
      </g>
    </>
  );
}

function ToolGroup({ title, hint, tools, current, onChoose }: { title: string; hint?: string; tools: ToolDef[]; current: Tool; onChoose: (t: Tool) => void }) {
  return (
    <>
      <span className="pt-0.5 text-center text-[9.5px] font-semibold tracking-[.06em] text-subtle uppercase" title={hint}>
        {title}
      </span>
      {tools.map(({ tool: t, icon: Icon, title: label }) => (
        <Button key={t} variant="ghost" size="icon" title={label} aria-pressed={current === t} onClick={() => onChoose(t)} className={cn(current === t && "border-border-strong bg-elevated")}>
          <Icon />
        </Button>
      ))}
    </>
  );
}
