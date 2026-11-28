"use client";

import { ExternalLink } from "lucide-react";
import { useTheme } from "next-themes";
import Link from "next/link";
import { useMemo } from "react";

import { Button } from "@/components/ui/button";
import { classColor } from "@/lib/classes";
import { cn } from "@/lib/utils";

import { useDrawing } from "../../takeoff/data";
import { drawingStyle } from "../../takeoff/drawing-mode";
import { box, pointsAttr } from "../../takeoff/geometry";
import { LINEAR_CLASSES } from "../../takeoff/labels";
import { elementsOfItem, usePlan, useSuggestionRules } from "../sources";
import { useBudgetStore } from "../store";
import type { BudgetContext, BudgetIndex } from "../types";

export function MiniPlan({ index, context }: { index: BudgetIndex; context: BudgetContext }) {
  const { resolvedTheme } = useTheme();
  const theme = resolvedTheme === "light" ? "light" : "dark";
  const itemId = useBudgetStore((s) => s.item);
  const item = itemId != null ? index.items.get(itemId) : undefined;
  const plan = usePlan(context.drawingSetId);
  const rules = useSuggestionRules();

  const own = useMemo(() => (item && plan.data ? elementsOfItem(item, context.lines, plan.data, rules.data) : []), [item, plan.data, context.lines, rules.data]);
  const drawingId = useMemo(() => {
    if (!plan.data) return null;
    const count = new Map<number, number>();
    for (const e of own) {
      const d = plan.data.views.get(e.viewId)?.sheet.drawingId;
      if (d != null) count.set(d, (count.get(d) ?? 0) + 1);
    }
    return [...count].sort((a, b) => b[1] - a[1])[0]?.[0] ?? plan.data.drawings[0]?.id ?? null;
  }, [own, plan.data]);
  const drawing = useDrawing(drawingId).data ?? null;

  const ownIds = new Set(own.map((e) => e.id));
  const shown = own.filter((e) => plan.data?.views.get(e.viewId)?.sheet.drawingId === drawingId);
  const views = new Set(shown.map((e) => e.viewId));
  const around = (plan.data?.elements ?? []).filter((e) => views.has(e.viewId) && e.elementClass !== "OTHER");

  let viewBox: string | undefined;
  if (drawing) {
    const [x, y, w, h] = drawing.total;
    const m = Math.max(w, h) * 0.03;
    viewBox = `${x - m} ${y - m} ${w + 2 * m} ${h + 2 * m}`;
  }
  if (shown.length) {
    const [x0, y0, x1, y1] = box(shown.flatMap((e) => e.outline));
    const m = Math.max(x1 - x0, y1 - y0) * 0.08 + 1;
    viewBox = `${x0 - m} ${-y1 - m} ${x1 - x0 + 2 * m} ${y1 - y0 + 2 * m}`;
  }
  const text = !item
    ? "Elige una fila"
    : !own.length
      ? "Esta fila no sale de elementos del plano"
      : `${own.length} elementos · ${views.size} ${views.size === 1 ? "vista" : "vistas"}${shown.length < own.length ? " (en este plano)" : ""}`;
  const line = item?.origin === "TAKEOFF" ? item.takeoffItemIds[0] : undefined;

  return (
    <div className="flex h-[clamp(170px,28vh,270px)] shrink-0 flex-col border-t">
      <div className="flex h-[34px] shrink-0 items-center gap-2 border-b pr-1.5 pl-3">
        <span className="text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">Plano</span>
        <span className="min-w-0 flex-1 truncate text-[11px] text-subtle">{text}</span>
        <Button variant="ghost" size="icon-xs" title="Abrir en el metrado" asChild>
          <Link href={`/juegos/${context.drawingSetId}/metrado${line ? `#linea=${line}` : ""}`}>
            <ExternalLink />
          </Link>
        </Button>
      </div>
      <svg className="mini-plan min-h-0 w-full flex-1" style={drawingStyle("muted")} viewBox={viewBox} preserveAspectRatio="xMidYMid meet" xmlns="http://www.w3.org/2000/svg">
        {drawing && <g className="drawing" transform="scale(1,-1)" fill="none" dangerouslySetInnerHTML={{ __html: drawing.markup }} />}
        <g transform="scale(1,-1)">
          {around.map((e) => {
            const linear = LINEAR_CLASSES.has(e.elementClass) || e.outline.length < 3;
            const color = classColor(e.elementClass, theme);
            const props = {
              points: pointsAttr(e.outline),
              className: cn("el-mini", ownIds.has(e.id) && "on"),
              style: { stroke: color, fill: linear ? "none" : color },
            };
            return linear ? <polyline key={e.id} {...props} /> : <polygon key={e.id} {...props} />;
          })}
        </g>
      </svg>
    </div>
  );
}
