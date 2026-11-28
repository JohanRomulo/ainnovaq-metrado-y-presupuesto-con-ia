"use client";

import { cn } from "@/lib/utils";

import { useDrawing } from "../../takeoff/data";
import { DrawingDefs, drawingDefsId, drawingStyle, useDrawingMode } from "../../takeoff/drawing-mode";
import { box, type Point } from "../../takeoff/geometry";

const toPoints = (outline: number[][] | undefined): Point[] => (outline ?? []).map(([x, y]) => [x, y] as Point);

export function DrawingThumb({
  drawingId,
  outline,
  views = [],
  active,
  onViewClick,
  className,
}: {
  drawingId: number;
  outline?: number[][];
  views?: { id?: number; outline?: number[][]; doubtful: boolean }[];
  active?: number | null;
  onViewClick?: (id: number) => void;
  className?: string;
}) {
  const svg = useDrawing(drawingId);
  const drawing = svg.data;
  const { mode } = useDrawingMode();
  const frame = toPoints(outline);
  let viewBox = drawing?.total.join(" ");
  if (frame.length) {
    const [x0, y0, x1, y1] = box(frame);
    const m = (x1 - x0) * 0.02;
    viewBox = `${x0 - m} ${-y1 - m} ${x1 - x0 + 2 * m} ${y1 - y0 + 2 * m}`;
  }
  const ordered = [...views].sort((a, b) => Number(a.id === active) - Number(b.id === active));
  return (
    <svg className={cn("thumb block h-full w-full", className)} style={drawingStyle(mode)} viewBox={viewBox} preserveAspectRatio="xMidYMid meet" xmlns="http://www.w3.org/2000/svg">
      {drawing && <use href={`#${drawingDefsId(drawingId)}`} />}
      {!drawing && svg.isLoading && (
        <text x="50%" y="50%" textAnchor="middle" className="fill-subtle text-[10px]">
          Cargando…
        </text>
      )}
      {ordered.map((v, i) => {
        const points = toPoints(v.outline);
        if (!points.length) return null;
        return (
          <polygon
            key={v.id ?? i}
            points={points.map(([x, y]) => `${x},${-y}`).join(" ")}
            className={cn("view-frame", v.doubtful && "doubtful", v.id != null && v.id === active && "active", onViewClick && "pickable")}
            onClick={
              onViewClick && v.id != null
                ? (ev) => {
                    ev.stopPropagation();
                    onViewClick(v.id!);
                  }
                : undefined
            }
          />
        );
      })}
    </svg>
  );
}

export function ThumbDrawings({ drawingIds }: { drawingIds: number[] }) {
  return drawingIds.map((id) => <ThumbDrawing key={id} drawingId={id} />);
}

function ThumbDrawing({ drawingId }: { drawingId: number }) {
  return <DrawingDefs id={drawingDefsId(drawingId)} drawing={useDrawing(drawingId).data} />;
}
