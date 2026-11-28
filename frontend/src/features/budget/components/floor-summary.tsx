"use client";

import { CircleCheck, Layers, TriangleAlert } from "lucide-react";
import { Fragment } from "react";

import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { money, n2 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { type Amounts, floorName, type FloorSummary, useFloorSummary } from "../data";
import { useBudgetStore } from "../store";
import type { Budget } from "../types";

const COLUMNS = [
  { key: "labor", label: "M.O.", title: "Mano de obra" },
  { key: "materials", label: "MAT.", title: "Materiales" },
  { key: "equipment", label: "EQU.", title: "Equipo" },
] as const;

const adds = (s: FloorSummary) => Math.abs(s.total.partial - s.directCost) < 0.005;

export function FloorSheet({ b }: { b: Budget }) {
  const summary = useFloorSummary(b.id, true);
  const setCenter = useBudgetStore((s) => s.setCenter);
  const s = summary.data;
  const withoutBreakdown = !!s && Math.abs(s.total.withoutBreakdown) > 0.004;
  const span = withoutBreakdown ? 7 : 6;

  return (
    <div className="flex h-full min-h-0 flex-col bg-background">
      <div className="flex flex-wrap items-center gap-2 border-b bg-panel px-3 py-2">
        <Layers className="size-4 text-subtle" />
        <b className="text-[13px]">Resumen por pisos</b>
        <span className="text-xs text-subtle">Costo directo de cada piso por capítulo, con mano de obra, materiales y equipo</span>
        <span className="flex-1" />
        <Button variant="outline" size="sm" onClick={() => setCenter("sheet")}>
          Volver a la hoja
        </Button>
      </div>
      <div className="min-h-0 flex-1 overflow-auto">
        {summary.isLoading && <div className="p-10 text-center text-subtle">Calculando…</div>}
        {summary.isError && (
          <div className="p-6">
            <Notice tone="error">No se pudo calcular el resumen por pisos.</Notice>
          </div>
        )}
        {s && (
          <table className="budget-sheet floors">
            <colgroup>
              <col style={{ width: 110 }} />
              <col />
              {COLUMNS.map((c) => (
                <col key={c.key} style={{ width: 124 }} />
              ))}
              {withoutBreakdown && <col style={{ width: 124 }} />}
              <col style={{ width: 130 }} />
              <col style={{ width: 70 }} />
            </colgroup>
            <thead>
              <tr>
                <th>Ítem</th>
                <th>Capítulo</th>
                {COLUMNS.map((c) => (
                  <th key={c.key} className="num" title={c.title}>
                    {c.label}
                  </th>
                ))}
                {withoutBreakdown && (
                  <th className="num" title="Costos unitarios que no dicen su mano de obra, materiales y equipo">
                    Sin desglose
                  </th>
                )}
                <th className="num">Parcial (S/)</th>
                <th className="num">%</th>
              </tr>
            </thead>
            <tbody>
              {s.floors.map((f) => (
                <Fragment key={f.floorLevel ?? "general"}>
                  <tr className="chapter n1 floor-title">
                    <td colSpan={span + 1} className="name">
                      {floorName(f.floorLevel)}
                      {!f.floorLevel && <span className="ml-2 text-xs font-normal tracking-normal text-subtle normal-case">partidas manuales y sugerencias que no salen de elementos del plano</span>}
                    </td>
                  </tr>
                  {f.chapters.map((c) => (
                    <tr key={c.chapterId} className="floor-row">
                      <td className="number">{c.number}</td>
                      <td className="name">{c.name}</td>
                      <AmountCells a={c.amounts} withoutBreakdown={withoutBreakdown} />
                      <td className="num text-[11.5px] text-subtle">{n2(share(s, c.amounts.partial))} %</td>
                    </tr>
                  ))}
                  <tr className="floor-total">
                    <td />
                    <td className="name">Subtotal {floorName(f.floorLevel).toLowerCase()}</td>
                    <AmountCells a={f.total} withoutBreakdown={withoutBreakdown} />
                    <td className="num text-[11.5px]">{n2(share(s, f.total.partial))} %</td>
                  </tr>
                </Fragment>
              ))}
              <tr className="floor-grand">
                <td />
                <td className="name">Total (costo directo)</td>
                <AmountCells a={s.total} withoutBreakdown={withoutBreakdown} />
                <td className="num">100 %</td>
              </tr>
            </tbody>
          </table>
        )}
        {s && (
          <div className="flex flex-col gap-2 p-3">
            {adds(s) ? (
              <Notice tone="info" icon={CircleCheck}>
                La suma de los pisos es igual al costo directo del presupuesto ({money(s.directCost)}).
              </Notice>
            ) : (
              <Notice icon={TriangleAlert}>
                La suma de los pisos ({money(s.total.partial)}) no es igual al costo directo ({money(s.directCost)}).
              </Notice>
            )}
            <div className="text-[11.5px] text-subtle">
              Cada partida del metrado se reparte según lo que aporta cada elemento en el piso de su vista; las sugeridas, según las partidas
              del metrado de las que salen. Se exporta a Excel y PDF junto al presupuesto.
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

function AmountCells({ a, withoutBreakdown }: { a: Amounts; withoutBreakdown: boolean }) {
  return (
    <>
      {COLUMNS.map((c) => (
        <td key={c.key} className="num font-mono">
          {n2(a[c.key])}
        </td>
      ))}
      {withoutBreakdown && <td className="num font-mono">{n2(a.withoutBreakdown)}</td>}
      <td className="num font-mono font-semibold">{n2(a.partial)}</td>
    </>
  );
}

const share = (s: FloorSummary, v: number) => (s.directCost ? (v / s.directCost) * 100 : 0);

const BAR = { labor: "#60a5fa", materials: "#f59e0b", equipment: "#a78bfa" } as const;

export function FloorTab({ b }: { b: Budget }) {
  const summary = useFloorSummary(b.id, true);
  const setCenter = useBudgetStore((s) => s.setCenter);
  const s = summary.data;
  if (summary.isLoading) return <div className="text-xs text-subtle">Calculando…</div>;
  if (!s) return <Notice tone="error">No se pudo calcular el resumen por pisos.</Notice>;
  const part = (v: number, total: number) => `${total ? (v / total) * 100 : 0}%`;
  return (
    <>
      <div className="flex flex-wrap gap-2.5 text-[11px] text-muted-foreground">
        {COLUMNS.map((c) => (
          <span key={c.key} className="inline-flex items-center gap-1">
            <i className="inline-block size-2 rounded-full" style={{ background: BAR[c.key] }} />
            {c.title}
          </span>
        ))}
      </div>
      {s.floors.map((f) => (
        <div key={f.floorLevel ?? "general"}>
          <div className="flex justify-between gap-2 text-[12.5px]">
            <b>{floorName(f.floorLevel)}</b>
            <span className="font-mono">{money(f.total.partial)}</span>
          </div>
          <div className="mt-1 flex h-2 overflow-hidden rounded-full bg-elevated" title={`${n2(share(s, f.total.partial))} % del costo directo`}>
            {COLUMNS.map((c) => (
              <span key={c.key} style={{ width: part(f.total[c.key], s.directCost), background: BAR[c.key] }} />
            ))}
          </div>
          <div className={cn("mt-0.5 flex flex-wrap gap-x-3 text-[11px] text-subtle")}>
            {COLUMNS.map((c) => (
              <span key={c.key}>
                {c.label} <span className="font-mono">{n2(f.total[c.key])}</span>
              </span>
            ))}
          </div>
        </div>
      ))}
      <div className="flex justify-between border-t pt-2 text-[12.5px]">
        <b>Total (costo directo)</b>
        <b className="font-mono">{money(s.total.partial)}</b>
      </div>
      <Button variant="outline" size="sm" onClick={() => setCenter("floors")}>
        <Layers />
        Ver por capítulo
      </Button>
    </>
  );
}
