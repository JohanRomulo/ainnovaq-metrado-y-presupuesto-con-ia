"use client";

import { ArrowLeft, Minus, Plus, Printer } from "lucide-react";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";

import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

import { useLayoutDrawing } from "../../takeoff/data";
import type { ViewBox } from "../../takeoff/drawing";
import { drawingStyle, useDrawingMode } from "../../takeoff/drawing-mode";

export function PaperView({ drawingId, index, name, onClose }: { drawingId: number; index: number; name: string; onClose: () => void }) {
  const layout = useLayoutDrawing(drawingId, index);
  const { mode, setMode } = useDrawingMode();
  const svgRef = useRef<SVGSVGElement>(null);
  const drag = useRef<{ x: number; y: number; vb: ViewBox } | null>(null);
  const [moved, setMoved] = useState<ViewBox | null>(null);
  const total = layout.data?.total;
  const whole = useMemo((): ViewBox | null => {
    if (!total) return null;
    const [x, y, w, h] = total;
    const m = Math.max(w, h) * 0.04;
    return [x - m, y - m, w + 2 * m, h + 2 * m];
  }, [total]);
  const viewBox = moved ?? whole;
  const setViewBox = useCallback((change: ViewBox | ((vb: ViewBox | null) => ViewBox | null)) => {
    setMoved((vb) => (typeof change === "function" ? change(vb ?? whole) : change));
  }, [whole]);

  const scaleOf = useCallback((vb: ViewBox) => {
    const r = svgRef.current!.getBoundingClientRect();
    return Math.max(vb[2] / r.width, vb[3] / r.height);
  }, []);

  const zoomBy = useCallback((factor: number, clientX?: number, clientY?: number) => {
    setViewBox((vb) => {
      if (!vb || !svgRef.current) return vb;
      const r = svgRef.current.getBoundingClientRect();
      const s = Math.max(vb[2] / r.width, vb[3] / r.height);
      const ox = (r.width * s - vb[2]) / 2, oy = (r.height * s - vb[3]) / 2;
      const cx = clientX == null ? vb[0] + vb[2] / 2 : vb[0] - ox + (clientX - r.left) * s;
      const cy = clientY == null ? vb[1] + vb[3] / 2 : vb[1] - oy + (clientY - r.top) * s;
      return [cx - (cx - vb[0]) * factor, cy - (cy - vb[1]) * factor, vb[2] * factor, vb[3] * factor];
    });
  }, [setViewBox]);

  useEffect(() => {
    const svg = svgRef.current;
    if (!svg) return;
    const onWheel = (ev: WheelEvent) => {
      ev.preventDefault();
      zoomBy(ev.deltaY > 0 ? 1.15 : 1 / 1.15, ev.clientX, ev.clientY);
    };
    svg.addEventListener("wheel", onWheel, { passive: false });
    return () => svg.removeEventListener("wheel", onWheel);
  }, [zoomBy, layout.data]);

  const style = mode === "print" ? drawingStyle("print") : { ...drawingStyle("color"), background: "#ffffff" };
  return (
    <div className="relative min-h-0 overflow-hidden" style={style}>
      {layout.isLoading && <p className="p-6 text-subtle">Cargando la presentación…</p>}
      {layout.isError && <p className="p-6 text-danger">No se pudo cargar la presentación.</p>}
      <svg
        ref={svgRef}
        className="sheets-canvas cursor-grab"
        viewBox={viewBox?.map((v) => v.toFixed(5)).join(" ")}
        xmlns="http://www.w3.org/2000/svg"
        onPointerDown={(ev) => {
          if (!viewBox) return;
          ev.currentTarget.setPointerCapture(ev.pointerId);
          drag.current = { x: ev.clientX, y: ev.clientY, vb: [...viewBox] };
        }}
        onPointerMove={(ev) => {
          const d = drag.current;
          if (!d) return;
          const s = scaleOf(d.vb);
          setViewBox([d.vb[0] - (ev.clientX - d.x) * s, d.vb[1] - (ev.clientY - d.y) * s, d.vb[2], d.vb[3]]);
        }}
        onPointerUp={() => (drag.current = null)}
      >
        {layout.data && viewBox && (
          <g className="drawing" transform="scale(1,-1)" fill="none" dangerouslySetInnerHTML={{ __html: layout.data.markup }} />
        )}
      </svg>
      <div className="canvas-float absolute top-3 left-3 flex max-w-[calc(100%-24px)] items-center gap-2 py-1 pr-3 pl-1 text-[12.5px] text-foreground">
        <Button variant="ghost" size="sm" onClick={onClose}>
          <ArrowLeft />
          Espacio modelo
        </Button>
        <span className="min-w-0 truncate">
          Presentación <b>{name}</b> · solo para mirar
        </span>
        <Button
          variant="ghost"
          size="sm"
          aria-pressed={mode === "print"}
          title={mode === "print" ? "Ver con los colores del dibujo" : "Ver como se imprime: líneas negras con sus grosores"}
          onClick={() => setMode(mode === "print" ? "color" : "print")}
          className={cn("shrink-0", mode === "print" && "border-border-strong bg-elevated")}
        >
          <Printer />
          Impresión
        </Button>
      </div>
      <div className="canvas-float absolute right-3 bottom-3 flex items-center gap-0.5 p-[3px]">
        <Button variant="ghost" size="icon-sm" title="Alejar" onClick={() => zoomBy(1.3)}>
          <Minus />
        </Button>
        <Button variant="ghost" size="icon-sm" title="Acercar" onClick={() => zoomBy(1 / 1.3)}>
          <Plus />
        </Button>
      </div>
    </div>
  );
}
