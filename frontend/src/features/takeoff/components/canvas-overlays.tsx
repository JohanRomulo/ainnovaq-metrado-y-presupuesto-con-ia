"use client";

import { BoxSelect, ChevronDown, ChevronLeft, ChevronRight, CircleOff, Info, Layers, Maximize2, MousePointerClick, OctagonAlert, Scan, TriangleAlert, X } from "lucide-react";
import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { classColor, className } from "@/lib/classes";
import { cn } from "@/lib/utils";

import { frameElements } from "../canvas-commands";
import { REVIEW_STATES, viewKind } from "../labels";
import { type Theme, WALL_COLORS } from "../paint";
import { inPlan, isPending, isSetAside, linesOf, withoutLine } from "../rules";
import { type ColorMode, type Focus, useTakeoffStore } from "../store";
import type { DetectedElement, Workspace } from "../types";

const MODES: { mode: ColorMode; label: string }[] = [
  { mode: "class", label: "Clase" },
  { mode: "status", label: "Estado" },
  { mode: "line", label: "Partida" },
  { mode: "height", label: "Datos faltantes" },
  { mode: "wall", label: "Tipo de muro" },
  { mode: "sides", label: "Lados expuestos" },
  { mode: "change", label: "Cambios" },
];

export function ColorBar({ ws }: { ws: Workspace }) {
  const { mode, setMode, withoutLine: on, toggleWithoutLine, search, setSearch, setTab } = useTakeoffStore();
  const modes = ws.changes?.previousDrawingSetId ? MODES : MODES.filter((m) => m.mode !== "change");
  return (
    <div className="canvas-float absolute top-3 left-1/2 flex max-w-[calc(100%-140px)] -translate-x-1/2 items-center gap-1.5 overflow-hidden px-1.5 py-1 whitespace-nowrap">
      <span className="pl-1 text-[11.5px] text-subtle max-[1250px]:hidden">Colorear por</span>
      <div className="inline-flex gap-0.5 rounded-lg bg-elevated p-0.5">
        {modes.map((m) => (
          <button
            key={m.mode}
            onClick={() => {
              setMode(m.mode);
              if (m.mode === "change") setTab("changes");
            }}
            className={cn("h-6 rounded-md px-2.5 text-xs font-medium text-muted-foreground", mode === m.mode && !on && "bg-panel text-foreground shadow-sm")}
          >
            {m.label}
          </button>
        ))}
      </div>
      <span className="h-5 w-px bg-border" />
      <Button
        variant="outline"
        size="xs"
        title="Resaltar lo que no entró en ninguna partida"
        aria-pressed={on}
        className={cn(on && "border-border-strong bg-elevated")}
        onClick={() => {
          const n = ws.elements.filter((e) => withoutLine(ws, e)).length;
          toast.info(on ? "Vista normal" : n ? `${n} elementos con clase no entran en ninguna partida` : "Todos los elementos con clase entran en alguna partida");
          toggleWithoutLine();
        }}
      >
        <CircleOff />
        Sin partida
      </Button>
      <span className="h-5 w-px bg-border" />
      <Input className="h-[26px] w-[190px] text-[12.5px] max-[1250px]:w-[130px]" placeholder="Buscar capa, bloque o handle" value={search} onChange={(ev) => setSearch(ev.target.value.trim())} />
    </div>
  );
}

const Dot = ({ color }: { color: string }) => <i className="inline-block size-2 shrink-0 rounded-full" style={{ background: color }} />;
const Stroke = ({ color, style }: { color: string; style?: "dashed" | "dotted" }) => (
  <i className="inline-block h-0 w-[18px] border-t-2" style={{ borderColor: color, borderTopStyle: style ?? "solid" }} />
);

export function Legend({ ws, visible, theme }: { ws: Workspace; visible: DetectedElement[]; theme: Theme }) {
  const { mode, withoutLine: on, veilOutside, legendFolded, toggleLegend } = useTakeoffStore();
  if (legendFolded) {
    return (
      <button className="canvas-float absolute bottom-3 left-[60px] flex items-center gap-1 px-2.5 py-[5px] text-[11.5px] text-muted-foreground hover:text-foreground" onClick={toggleLegend}>
        <ChevronRight className="size-3.5 -rotate-90" />
        Leyenda
      </button>
    );
  }
  let items: React.ReactNode;
  if (on) {
    items = (
      <span>
        <Dot color="#ef4444" />
        Con clase pero sin partida: no entra en el metrado
      </span>
    );
  } else if (mode === "class") {
    const present = [...new Set(visible.filter((e) => !isSetAside(e)).map((e) => e.elementClass))];
    items = (
      <>
        {present.map((c) => (
          <span key={c}>
            <Dot color={classColor(c, theme)} />
            {className(c)}
          </span>
        ))}
        <span>
          <Stroke color="var(--muted-foreground)" />
          OK
        </span>
        <span>
          <Stroke color="#f59e0b" style="dashed" />
          Revisar
        </span>
        <span>
          <Stroke color="#ef4444" style="dotted" />
          Dudoso
        </span>
      </>
    );
  } else {
    const legends: Record<Exclude<ColorMode, "class">, [string, string][]> = {
      status: [["#22c55e", "OK o revisado"], ["#f59e0b", "Revisar"], ["#ef4444", "Dudoso"]],
      height: [["#ef4444", "Falta altura o ancho"], ["#f59e0b", "Tipo por confirmar"], ["#22c55e", "Completo"], ["#52525b", "No necesita datos"]],
      wall: [
        [WALL_COLORS.BEARING, "Portante (King Kong)"],
        [WALL_COLORS.PARTITION, "Tabique (pandereta)"],
        [WALL_COLORS.DRYWALL, "Drywall"],
        [WALL_COLORS.OTHER, "Otra partida"],
        ["#52525b", "No es muro"],
      ],
      sides: [["#22c55e", "Cuenta entero"], ["#f59e0b", "Solo una parte (lados, caras)"], ["#ef4444", "Sacado de una partida"], ["#52525b", "Sin medidas por lados"]],
      line: [],
      change: [["#22c55e", "Nuevo"], ["#f59e0b", "Modificado"], ["#ef4444", `Quitado (de la v${ws.changes?.previousVersion ?? ""})`]],
    };
    items =
      mode === "line" ? (
        <span className="text-subtle">Cada color es una partida del catálogo · elige una fila de la planilla para ver solo sus elementos</span>
      ) : (
        legends[mode].map(([color, label]) => (
          <span key={label}>
            <Dot color={color} />
            {label}
          </span>
        ))
      );
  }
  return (
    <div className="canvas-float absolute bottom-3 left-[60px] flex max-h-[40%] max-w-[calc(100%-320px)] flex-wrap gap-x-3 gap-y-1.5 overflow-y-auto px-2.5 py-[7px] text-[11.5px] text-muted-foreground max-[1150px]:max-w-[calc(100%-260px)] [&>span]:inline-flex [&>span]:items-center [&>span]:gap-1.5">
      <button className="inline-flex items-center text-subtle hover:text-foreground" title="Plegar la leyenda" onClick={toggleLegend}>
        <ChevronDown className="size-3.5" />
      </button>
      {items}
      {ws.onlyKeptViews && veilOutside && <span className="text-subtle">Atenuado: no se procesó</span>}
    </div>
  );
}

export function SelectionIndicator({ ws }: { ws: Workspace }) {
  const { line: lineKey, selection, chooseLine, clearSelection } = useTakeoffStore();
  const line = lineKey ? ws.lines.find((l) => l.key === lineKey) : undefined;
  if (line) {
    const ofClass = ws.elements.filter((e) => e.elementClass === line.elementClass && inPlan(ws, e)).length;
    const all = line.elementIds.length >= ofClass;
    return (
      <div className="canvas-float absolute top-[58px] left-1/2 flex max-w-[70%] -translate-x-1/2 items-center gap-2 border-info-border py-1.5 pr-2 pl-3">
        <Layers />
        <span className="truncate">
          <b>{line.workItemName}</b> · {line.elementIds.length} elementos
        </span>
        <Badge tone={all ? "success" : "warning"}>
          {line.elementIds.length} de {ofClass} {className(line.elementClass).toLowerCase()}s del plano
        </Badge>
        <Button variant="ghost" size="icon-xs" title="Quitar el resaltado" onClick={() => chooseLine(null)}>
          <X />
        </Button>
      </div>
    );
  }
  if (selection.size > 1) {
    return (
      <div className="canvas-float absolute top-[58px] left-1/2 flex -translate-x-1/2 items-center gap-2 border-info-border py-1.5 pr-2 pl-3">
        <BoxSelect />
        <span>
          <b>{selection.size}</b> elementos seleccionados
        </span>
        <Button variant="ghost" size="icon-xs" title="Quitar la selección (Esc)" onClick={clearSelection}>
          <X />
        </Button>
      </div>
    );
  }
  return null;
}

const FOCUS_ICONS = { danger: OctagonAlert, warning: TriangleAlert, info: Info };
const FOCUS_BORDERS = { danger: "border-danger", warning: "border-warning", info: "border-info-border" };

export function FocusBar({ ws }: { ws: Workspace }) {
  const { focus, stepFocus, clearFocus, selection, select } = useTakeoffStore();
  if (!focus || focus.key) return null;
  if (focus.pick) return <PickBar ws={ws} focus={focus} chosen={focus.ids.filter((id) => selection.has(id)).length} onAll={() => select(focus.ids, { fromPlan: false })} onNone={() => select([], { fromPlan: false })} onExit={clearFocus} />;
  const Icon = FOCUS_ICONS[focus.tone];
  const n = focus.ids.length;
  const current = focus.index != null ? ws.elementsById.get(focus.ids[focus.index]) : undefined;
  const view = current ? ws.views.get(current.viewId) : undefined;
  const go = (delta: -1 | 0 | 1) => {
    const { focus: before } = useTakeoffStore.getState();
    stepFocus(delta);
    const after = useTakeoffStore.getState().focus;
    if (!after || !before) return;
    frameElements(ws, after.index == null ? after.ids : [after.ids[after.index]]);
  };
  return (
    <div
      className={cn(
        "canvas-float absolute top-[58px] left-1/2 flex max-w-[calc(100%-40px)] -translate-x-1/2 items-center gap-2 border-2 py-1 pr-1.5 pl-2.5",
        FOCUS_BORDERS[focus.tone],
      )}
      role="status"
    >
      <Icon className={cn("size-4 shrink-0", focus.tone === "danger" ? "text-danger" : focus.tone === "warning" ? "text-warning" : "text-info")} />
      <span className="min-w-0 truncate">
        <b>{focus.label}</b>
        {current && (
          <span className="text-subtle">
            {" "}
            · {className(current.elementClass)}
            {view ? ` · ${view.sheet.code ?? ""} ${view.title ?? viewKind(view)}` : ""}
          </span>
        )}
      </span>
      {n > 1 && (
        <>
          <Button variant="ghost" size="icon-xs" title="Anterior" onClick={() => go(-1)}>
            <ChevronLeft />
          </Button>
          <span className="font-mono text-xs whitespace-nowrap">{focus.index == null ? `${n} elementos` : `${focus.index + 1} de ${n}`}</span>
          <Button variant="ghost" size="icon-xs" title="Siguiente" onClick={() => go(1)}>
            <ChevronRight />
          </Button>
          {focus.index != null && (
            <Button variant="ghost" size="xs" title="Ver todos los elementos de la alerta" onClick={() => go(0)}>
              <Maximize2 />
              Todos
            </Button>
          )}
        </>
      )}
      <Button variant="ghost" size="xs" title="Volver a ver todo el plano (Esc)" onClick={clearFocus}>
        <X />
        Salir
      </Button>
    </div>
  );
}

export type MinimapHandle = { setViewBox: (vb: [number, number, number, number]) => void };

const MINIMAP_WIDTH = 220;
const MINIMAP_HEIGHT = 70;

function useMinimapPicture(canvas: React.RefObject<HTMLCanvasElement | null>, total: [number, number, number, number], markup: string) {
  useEffect(() => {
    const target = canvas.current;
    if (!target) return;
    let cancelled = false;
    let url: string | null = null;
    const page = getComputedStyle(target);
    const colour = (name: string) => page.getPropertyValue(name).trim();
    const paint = () => {
      const svg =
        `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${total.join(" ")}" preserveAspectRatio="xMidYMid meet" ` +
        `width="${MINIMAP_WIDTH * 2}" height="${MINIMAP_HEIGHT * 2}" ` +
        `style="--dw-stroke:${colour("--dw-muted-line")};--dw-text:${colour("--dw-muted-text")};--dw-fill:${colour("--dw-muted-fill")}">` +
        `<g transform="scale(1,-1)" fill="none">${markup}</g></svg>`;
      url = URL.createObjectURL(new Blob([svg], { type: "image/svg+xml" }));
      const image = new Image();
      image.onload = () => {
        if (!cancelled) target.getContext("2d")?.drawImage(image, 0, 0, target.width, target.height);
        if (url) URL.revokeObjectURL(url);
        url = null;
      };
      image.src = url;
    };
    const timer = window.setTimeout(paint, 1500);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
      if (url) URL.revokeObjectURL(url);
    };
  }, [canvas, total, markup]);
}

export const Minimap = forwardRef<
  MinimapHandle,
  { total: [number, number, number, number]; markup: string; onMove: (cx: number, cy: number) => void; hidden?: boolean }
>(
  function Minimap({ total, markup, onMove, hidden }, ref) {
    const frame = useRef<SVGRectElement>(null);
    const picture = useRef<HTMLCanvasElement>(null);
    useMinimapPicture(picture, total, markup);
    useImperativeHandle(ref, () => ({
      setViewBox: ([x, y, w, h]) => {
        const r = frame.current;
        if (!r) return;
        r.setAttribute("x", String(x));
        r.setAttribute("y", String(y));
        r.setAttribute("width", String(w));
        r.setAttribute("height", String(h));
      },
    }));
    const [x, y, w, h] = total;
    return (
      <div className={cn("canvas-float absolute right-3 bottom-[52px] h-[70px] w-[220px] overflow-hidden max-[1150px]:hidden", hidden && "hidden")}>
        <canvas ref={picture} width={MINIMAP_WIDTH * 2} height={MINIMAP_HEIGHT * 2} className="absolute inset-0 size-full" />
        <svg
          className="relative block size-full cursor-pointer"
          viewBox={`${x} ${y} ${w} ${h}`}
          preserveAspectRatio="xMidYMid meet"
          onClick={(ev) => {
            const r = ev.currentTarget.getBoundingClientRect();
            const scale = Math.min(r.width / w, r.height / h);
            const ox = (r.width - w * scale) / 2, oy = (r.height - h * scale) / 2;
            onMove(x + (ev.clientX - r.left - ox) / scale, y + (ev.clientY - r.top - oy) / scale);
          }}
        >
          <rect ref={frame} fill="rgba(59, 130, 246, 0.12)" stroke="#3b82f6" vectorEffect="non-scaling-stroke" strokeWidth={1.2} />
        </svg>
      </div>
    );
  },
);

export type TooltipHandle = { show: (e: DetectedElement | null, clientX: number, clientY: number) => void };

export const Tooltip = forwardRef<TooltipHandle, { ws: Workspace; theme: Theme }>(function Tooltip({ ws, theme }, ref) {
  const box = useRef<HTMLDivElement>(null);
  const [element, setElement] = useState<DetectedElement | null>(null);
  useImperativeHandle(ref, () => ({
    show: (e, clientX, clientY) => {
      setElement((current) => (current?.id === e?.id ? current : e));
      if (box.current) {
        box.current.style.left = `${clientX + 14}px`;
        box.current.style.top = `${clientY + 14}px`;
      }
    },
  }));
  const lines = element ? linesOf(ws, element) : [];
  return (
    <div
      ref={box}
      className={cn("canvas-float pointer-events-none fixed z-30 max-w-[300px] px-2.5 py-2 text-xs", !element && "hidden")}
      role="tooltip"
    >
      {element && (
        <>
          <b style={{ color: classColor(element.elementClass, theme) }}>{className(element.elementClass)}</b> · {Math.round(element.confidence * 100)} %{" "}
          {isPending(element) && <Badge tone={REVIEW_STATES[element.reviewStatus].tone}>{REVIEW_STATES[element.reviewStatus].name}</Badge>}
          {element.warning && <div className="mt-1 text-subtle">{element.warning}</div>}
          {lines.length > 0 && (
            <div className="mt-1">
              {lines[0].workItemName}
              {lines.length > 1 && <span className="text-subtle"> y {lines.length - 1} más</span>}
            </div>
          )}
        </>
      )}
    </div>
  );
});

function PickBar({ ws, focus, chosen, onAll, onNone, onExit }: { ws: Workspace; focus: Focus; chosen: number; onAll: () => void; onNone: () => void; onExit: () => void }) {
  const n = focus.ids.length;
  return (
    <div
      className={cn("canvas-float absolute top-[58px] left-1/2 flex max-w-[calc(100%-40px)] -translate-x-1/2 items-center gap-2 border-2 py-1 pr-1.5 pl-2.5", FOCUS_BORDERS[focus.tone])}
      role="status"
      data-pick-bar
    >
      <MousePointerClick className="size-4 shrink-0 text-info" />
      <span className="min-w-0 truncate">
        <b>{focus.label}</b>
        <span className="text-subtle" title="Clic suma o quita uno · Shift + arrastrar toma un área"> · elige los del mismo valor</span>
      </span>
      <span className="font-mono text-xs whitespace-nowrap">
        {chosen ? `${chosen} de ${n} elegidos` : `0 de ${n} (sin elegir: a todos)`}
      </span>
      <Button variant="ghost" size="xs" onClick={onAll}>
        Todos
      </Button>
      <Button variant="ghost" size="xs" disabled={!chosen} onClick={onNone}>
        Ninguno
      </Button>
      <Button variant="ghost" size="xs" title="Encuadrar el grupo" onClick={() => frameElements(ws, focus.ids)}>
        <Scan />
      </Button>
      <Button variant="ghost" size="xs" title="Salir (Esc)" onClick={onExit}>
        <X />
        Salir
      </Button>
    </div>
  );
}
