"use client";

import { X } from "lucide-react";
import { useTheme } from "next-themes";
import { useEffect, useRef, useState } from "react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { classColor, className, DISCIPLINE_ORDER, DISCIPLINES, ELEMENT_CLASSES } from "@/lib/classes";
import { n2 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useElementActions } from "../actions";
import { baseQuantityOf, POINT_SIZE, SHAPES, shapeOf, shapesFor, unitOf, useEditStore } from "../edit-store";
import { area, box, insidePolygon, isRectangle, moveVertex, type Point, rectangleFrom, snapPoint, translate } from "../geometry";
import { LINEAR_CLASSES, isPlan, viewKind } from "../labels";
import { isSetAside } from "../rules";
import { useTakeoffStore } from "../store";
import type { DetectedElement, Workspace } from "../types";

export function editableElement(ws: Workspace, tool: string, selection: Set<number>): DetectedElement | null {
  if (tool !== "edit" || ws.approved || selection.size !== 1) return null;
  const e = ws.elementsById.get([...selection][0]);
  return e && !isSetAside(e) ? e : null;
}

type Drag = { kind: "vertex"; index: number; before: Point[]; moved: boolean } | { kind: "move"; from: Point; before: Point[]; moved: boolean } | { kind: "rect" };

export function useCanvasEditing(ws: Workspace, drawingId: number, world: (clientX: number, clientY: number) => Point) {
  const { tool, selection, select, setTool } = useTakeoffStore();
  const edit = useEditStore();
  const actions = useElementActions(ws);
  const [cursor, setCursor] = useState<Point | null>(null);
  const drag = useRef<Drag | null>(null);
  const arrowTimer = useRef<number | null>(null);
  const editable = editableElement(ws, tool, selection);

  useEffect(() => {
    if (tool !== "add") useEditStore.getState().clearDrawing();
    if (tool !== "measure") {
      useEditStore.getState().setMeasureStart(null);
      useEditStore.getState().setMeasure(null);
    }
  }, [tool]);

  const create = async (outline: Point[]) => {
    const code = edit.addClass;
    edit.clearDrawing();
    setCursor(null);
    if (!code) return;
    const [x0, y0, x1, y1] = box(outline);
    const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
    const view = [...ws.views.values()]
      .filter((v) => v.sheet.drawingId === drawingId && v.outline.length >= 3 && insidePolygon([cx, cy], v.outline))
      .sort((p, q) => area(p.outline) - area(q.outline))[0];
    if (!view) {
      toast.info("Dibuja el elemento dentro de una vista del plano");
      return;
    }
    if (!isPlan(view)) {
      toast.info(`Solo se agregan elementos en una planta: «${view.title ?? viewKind(view)}» es ${viewKind(view).toLowerCase()}`);
      return;
    }
    const unit = unitOf(ws, code);
    const where = [view.sheet.code, view.title || viewKind(view)].filter(Boolean).join(" · ");
    const added = await actions.add(view.id, code, outline, baseQuantityOf(code, unit, outline), unit, where);
    if (added?.id != null) select([added.id]);
  };

  const finishDrawing = () => {
    const points = edit.points.filter((p, i, all) => !i || Math.hypot(p[0] - all[i - 1][0], p[1] - all[i - 1][1]) > 0.005);
    const minimum = edit.addShape === "line" ? 2 : 3;
    if (points.length < minimum) {
      toast.info(edit.addShape === "line" ? "Faltan puntos: una línea pide 2" : "Faltan puntos: un polígono pide 3");
      return;
    }
    void create(points);
  };

  const saveDraft = async (id: number, outline: Point[], done?: string) => {
    await actions.changeOutline(id, outline, done);
    useEditStore.getState().setDraft(null);
  };

  const onPointerDown = (ev: React.PointerEvent<SVGSVGElement>): boolean => {
    if (ev.button !== 0) return false;
    const p = world(ev.clientX, ev.clientY);
    if (tool === "measure") {
      if (!edit.measureStart) {
        edit.setMeasureStart(p);
        edit.setMeasure(null);
      } else {
        edit.setMeasure([edit.measureStart, p]);
        edit.setMeasureStart(null);
      }
      return true;
    }
    if (tool === "add") {
      if (ws.approved) return true;
      if (!edit.addClass) {
        toast.info("Elige primero el tipo de elemento");
        return true;
      }
      if (edit.addShape === "point") {
        const h = POINT_SIZE / 2;
        void create([[p[0] - h, p[1] - h], [p[0] + h, p[1] - h], [p[0] + h, p[1] + h], [p[0] - h, p[1] + h]]);
      } else if (edit.addShape === "rect") {
        edit.setRectStart(p);
        drag.current = { kind: "rect" };
        ev.currentTarget.setPointerCapture(ev.pointerId);
      } else {
        edit.setPoints([...edit.points, p]);
      }
      return true;
    }
    if (!editable) return false;
    const target = ev.target as SVGElement;
    const outline = edit.draft?.id === editable.id ? edit.draft.outline : editable.outline;
    if (target.dataset.vertex != null) {
      drag.current = { kind: "vertex", index: Number(target.dataset.vertex), before: outline, moved: false };
    } else if (Number(target.dataset.id) === editable.id) {
      drag.current = { kind: "move", from: p, before: outline, moved: false };
    } else {
      return false;
    }
    ev.currentTarget.setPointerCapture(ev.pointerId);
    return true;
  };

  const onPointerMove = (ev: React.PointerEvent<SVGSVGElement>): boolean => {
    if (tool === "add" && edit.addClass) {
      setCursor(world(ev.clientX, ev.clientY));
      return drag.current != null;
    }
    if (tool === "measure" && edit.measureStart) setCursor(world(ev.clientX, ev.clientY));
    const d = drag.current;
    if (!d || d.kind === "rect" || !editable) return false;
    const p = world(ev.clientX, ev.clientY);
    d.moved = true;
    const outline = d.kind === "vertex" ? moveVertex(d.before, d.index, p) : translate(d.before, p[0] - d.from[0], p[1] - d.from[1]);
    edit.setDraft({ id: editable.id, outline });
    return true;
  };

  const onPointerUp = (ev: React.PointerEvent<SVGSVGElement>): boolean => {
    const d = drag.current;
    if (!d) return false;
    drag.current = null;
    if (d.kind === "rect") {
      const start = edit.rectStart;
      edit.setRectStart(null);
      if (!start) return true;
      const outline = rectangleFrom(start, world(ev.clientX, ev.clientY));
      const [x0, y0, x1, y1] = box(outline);
      if (x1 - x0 < 0.03 || y1 - y0 < 0.03) toast.info("Arrastra de una esquina a la opuesta para dibujar el rectángulo");
      else void create(outline);
      return true;
    }
    if (d.moved && editable && edit.draft) void saveDraft(editable.id, edit.draft.outline);
    return true;
  };

  const onDoubleClick = (): boolean => {
    if (tool !== "add") return false;
    if (edit.addShape === "polygon" || edit.addShape === "line") finishDrawing();
    return true;
  };

  const onKey = (ev: KeyboardEvent): boolean => {
    if (tool === "add") {
      if (ev.key === "Enter") finishDrawing();
      else if (ev.key === "Backspace" || ev.key === "Delete") edit.setPoints(edit.points.slice(0, -1));
      else if (ev.key === "Escape") {
        if (edit.points.length || edit.rectStart) edit.clearDrawing();
        else setTool("select");
      } else return false;
      ev.preventDefault();
      return true;
    }
    const arrows: Record<string, Point> = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, 1], ArrowDown: [0, -1] };
    if (editable && arrows[ev.key]) {
      ev.preventDefault();
      const step = ev.shiftKey ? 0.1 : 0.01;
      const current = edit.draft?.id === editable.id ? edit.draft.outline : editable.outline;
      const outline = translate(current, arrows[ev.key][0] * step, arrows[ev.key][1] * step);
      edit.setDraft({ id: editable.id, outline });
      if (arrowTimer.current) window.clearTimeout(arrowTimer.current);
      const id = editable.id;
      arrowTimer.current = window.setTimeout(() => void saveDraft(id, outline, "Movido con las flechas · el metrado se recalcula"), 700);
      return true;
    }
    if (ev.key === "Escape" && (tool === "edit" || tool === "measure")) {
      setTool("select");
      return true;
    }
    return false;
  };

  return { cursor, editable, onPointerDown, onPointerMove, onPointerUp, onDoubleClick, onKey };
}

function Dimensions({ outline, size }: { outline: Point[]; size: number }) {
  const segments: [Point, Point][] = isRectangle(outline)
    ? [[outline[0], outline[1]], [outline[1], outline[2]]]
    : outline.slice(1).map((p, i) => [outline[i], p] as [Point, Point]);
  return (
    <>
      {segments.map(([a, b], i) => {
        const d = Math.hypot(b[0] - a[0], b[1] - a[1]);
        if (d < 0.02) return null;
        return (
          <text key={i} className="dimension" x={(a[0] + b[0]) / 2} y={-(a[1] + b[1]) / 2 - size * 0.5} fontSize={size} strokeWidth={size * 0.2} textAnchor="middle">
            {n2(d)}
          </text>
        );
      })}
    </>
  );
}

const svgPoints = (o: Point[]) => o.map(([x, y]) => `${x},${-y}`).join(" ");

export function EditLayer({ viewWidth, cursor, editable }: { viewWidth: number; cursor: Point | null; editable: DetectedElement | null }) {
  const tool = useTakeoffStore((s) => s.tool);
  const { addClass, addShape, points, rectStart, draft, measureStart, measure } = useEditStore();
  const text = viewWidth / 85;

  let adding: Point[] = [];
  if (tool === "add" && addClass) {
    if (addShape === "rect" && rectStart && cursor) adding = rectangleFrom(rectStart, snapPoint(cursor));
    else if (points.length) adding = cursor ? [...points, cursor] : points;
  }
  const outline = editable ? (draft?.id === editable.id ? draft.outline : editable.outline) : null;
  const linear = editable ? LINEAR_CLASSES.has(editable.elementClass) || editable.outline.length < 3 : false;
  const ruler = measure ?? (measureStart && cursor ? [measureStart, cursor] : null);
  const dot = viewWidth / 300;

  return (
    <g>
      {adding.length > 0 && (
        <>
          {addShape === "line" ? <polyline className="new-shape" points={svgPoints(adding)} fill="none" /> : <polygon className="new-shape" points={svgPoints(adding)} />}
          {adding.map(([x, y], i) => (
            <circle key={i} cx={x} cy={-y} r={viewWidth / 260} fill="#22c55e" />
          ))}
          {addShape === "rect" && adding.length === 4 && <Dimensions outline={adding} size={text} />}
        </>
      )}
      {outline && (
        <>
          {linear ? <polyline className="edit-outline" points={svgPoints(outline)} fill="none" /> : <polygon className="edit-outline" points={svgPoints(outline)} />}
          <Dimensions outline={outline} size={text} />
          {outline.map(([x, y], i) => {
            const s = viewWidth / 150;
            return <rect key={i} className="handle" data-vertex={i} x={x - s / 2} y={-y - s / 2} width={s} height={s} />;
          })}
        </>
      )}
      {ruler && (
        <>
          <line x1={ruler[0][0]} y1={-ruler[0][1]} x2={ruler[1][0]} y2={-ruler[1][1]} stroke="#38bdf8" strokeWidth={2} vectorEffect="non-scaling-stroke" strokeDasharray="5 3" />
          <circle cx={ruler[0][0]} cy={-ruler[0][1]} r={dot} fill="#38bdf8" />
          <circle cx={ruler[1][0]} cy={-ruler[1][1]} r={dot} fill="#38bdf8" />
          <text
            x={(ruler[0][0] + ruler[1][0]) / 2}
            y={-(ruler[0][1] + ruler[1][1]) / 2 - text * 0.4}
            fontSize={text * 1.2}
            fill="#38bdf8"
            fontWeight={600}
            textAnchor="middle"
            className="font-sans"
          >
            {n2(Math.hypot(ruler[1][0] - ruler[0][0], ruler[1][1] - ruler[0][1]))} m
          </text>
        </>
      )}
      {measureStart && !cursor && <circle cx={measureStart[0]} cy={-measureStart[1]} r={dot} fill="#38bdf8" />}
    </g>
  );
}

export function AddPanel({ ws }: { ws: Workspace }) {
  const { resolvedTheme } = useTheme();
  const theme = resolvedTheme === "light" ? "light" : "dark";
  const setTool = useTakeoffStore((s) => s.setTool);
  const { addClass, addShape, chooseClass, setShape } = useEditStore();
  const [query, setQuery] = useState("");
  const q = query.trim().toLowerCase();
  const groups = DISCIPLINE_ORDER.map((discipline) => ({
    discipline,
    codes: Object.entries(ELEMENT_CLASSES)
      .filter(([, c]) => c.discipline === discipline && (!q || c.name.toLowerCase().includes(q)))
      .map(([code]) => code),
  })).filter((g) => g.codes.length);
  const unit = addClass ? unitOf(ws, addClass) : null;

  return (
    <div className="canvas-float absolute top-[60px] left-[62px] z-[6] flex max-h-[calc(100%-120px)] w-[290px] flex-col gap-2 p-2.5">
      <div className="flex items-center justify-between">
        <b>Agregar elemento</b>
        <Button variant="ghost" size="icon-xs" title="Cerrar (Esc)" onClick={() => setTool("select")}>
          <X />
        </Button>
      </div>
      <Input
        autoFocus
        className="h-[26px] text-[12.5px]"
        placeholder="Tipo de elemento (muro, columna, tomacorriente…)"
        value={query}
        onChange={(ev) => setQuery(ev.target.value)}
        onKeyDown={(ev) => {
          if (ev.key === "Enter" && groups[0]) {
            chooseClass(groups[0].codes[0]);
            ev.currentTarget.blur();
          }
          if (ev.key === "Escape") setTool("select");
        }}
      />
      <div className="max-h-[300px] min-h-0 flex-1 overflow-y-auto">
        {groups.length === 0 && <div className="p-2.5 text-subtle">Ningún tipo con «{query}»</div>}
        {groups.map((g) => (
          <div key={g.discipline}>
            <div className="px-1 pt-1.5 pb-0.5 text-[11px] font-semibold tracking-[.05em] text-subtle uppercase">{DISCIPLINES[g.discipline]}</div>
            {g.codes.map((code) => (
              <button
                key={code}
                onClick={() => chooseClass(code)}
                className={cn(
                  "flex w-full items-center gap-2 rounded-md px-1.5 py-[5px] text-left text-[12.5px] text-muted-foreground hover:bg-elevated hover:text-foreground",
                  addClass === code && "bg-info-bg text-foreground ring-1 ring-info-border ring-inset",
                )}
              >
                <i className="inline-block size-2 rounded-full" style={{ background: classColor(code, theme) }} />
                {className(code)}
                <span className="ml-auto text-[11px] text-subtle">{SHAPES[shapeOf(code)].name.toLowerCase()}</span>
              </button>
            ))}
          </div>
        ))}
      </div>
      <div className="flex flex-col gap-1.5 border-t pt-2 text-xs">
        {addClass ? (
          <>
            <div className="flex items-center gap-1.5">
              <i className="inline-block size-2 rounded-full" style={{ background: classColor(addClass, theme) }} />
              <b>{className(addClass)}</b>
              <span className="text-subtle">· {unit === "m2" ? "se mide por área" : unit === "m" ? "se mide por largo" : "cuenta 1"}</span>
            </div>
            {shapesFor(addClass).length > 1 && (
              <div className="inline-flex w-fit gap-0.5 rounded-lg bg-elevated p-0.5">
                {shapesFor(addClass).map((shape) => (
                  <button
                    key={shape}
                    onClick={() => setShape(shape)}
                    className={cn("h-6 rounded-md px-2.5 text-xs font-medium text-muted-foreground", addShape === shape && "bg-panel text-foreground shadow-sm")}
                  >
                    {SHAPES[shape].name}
                  </button>
                ))}
              </div>
            )}
            <div className="text-subtle">{SHAPES[addShape].hint} Dibuja dentro de una vista de planta.</div>
          </>
        ) : (
          <div className="text-subtle">Elige el tipo de elemento que falta.</div>
        )}
      </div>
    </div>
  );
}
