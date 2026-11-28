"use client";

import { ArrowRight, CircleCheck, LoaderCircle, MousePointerClick, OctagonAlert, Scan, Sparkles, TriangleAlert, X } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { className } from "@/lib/classes";
import { money, n2, n4 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useCatalog } from "../../budget/sources";
import { useElementActions } from "../actions";
import { frameElements } from "../canvas-commands";
import { type Correction, type CorrectionResult, formulaFits, rowMeasures, useAutoPreview, useCorrection, useCorrections } from "../corrections";
import { useEditStore } from "../edit-store";
import { FORMULAS, viewKind } from "../labels";
import { useTakeoffStore } from "../store";
import type { DetectedElement, TakeoffFormula, TakeoffLine, Workspace } from "../types";
import { parseMetres } from "./inspector";

const selectClass = "h-8 w-full rounded-md border bg-background px-2 text-[13px] text-foreground";

export function PreviewCard({ result, problem, busy }: { result: CorrectionResult | null; problem: string | null; busy: boolean }) {
  if (busy && !result) {
    return (
      <div className="flex items-center gap-2 text-subtle">
        <LoaderCircle className="size-4 animate-spin" /> Calculando el efecto…
      </div>
    );
  }
  if (problem) {
    return (
      <Notice tone="error" icon={OctagonAlert}>
        <b>No se puede guardar:</b> {problem}
      </Notice>
    );
  }
  if (!result) return null;
  const lines = result.lines ?? [];
  const errors = (result.newAlerts ?? []).filter((a) => a.level === "ERROR");
  const warnings = (result.newAlerts ?? []).filter((a) => a.level !== "ERROR");
  return (
    <div className="flex flex-col gap-2 rounded-lg border bg-elevated px-3 py-2.5" data-preview>
      <div className="text-xs font-semibold tracking-wide text-subtle uppercase">Efecto de la corrección</div>
      {lines.length === 0 && <span className="text-subtle">No cambia ninguna cantidad.</span>}
      {lines.map((l, i) => {
        const before = l.before ?? 0;
        const after = l.after ?? 0;
        const pct = before > 0 ? ((after - before) / before) * 100 : null;
        return (
          <div key={i} className="flex flex-wrap items-baseline gap-x-2 gap-y-0.5">
            <span className="min-w-0 flex-1 truncate">
              <span className="font-mono text-subtle">{l.catalogCode}</span> {l.workItemName}
            </span>
            <span className="font-mono">
              {n4(before)} <ArrowRight className="inline size-3.5" /> <b>{n4(after)}</b> {(l.unit ?? "").toLowerCase()}
            </span>
            {pct != null && (
              <Badge tone={Math.abs(pct) >= 50 ? "danger" : "info"}>
                {pct > 0 ? "+" : ""}
                {n2(pct)} %
              </Badge>
            )}
            {l.removed && <Badge tone="warning">quitada</Badge>}
            <span className="w-[110px] text-right font-mono text-xs">{l.costDelta != null ? money(l.costDelta) : "sin costo"}</span>
          </div>
        );
      })}
      {lines.length > 0 && (
        <div className="flex justify-between border-t pt-1.5 text-[12.5px]">
          <span className="text-subtle">Costo directo{result.costKnown ? "" : " (sin el costo de alguna partida)"}</span>
          <b className="font-mono">
            {(result.costDelta ?? 0) > 0 ? "+" : ""}
            {money(result.costDelta ?? 0)}
          </b>
        </div>
      )}
      {errors.map((a, i) => (
        <Notice key={`e${i}`} tone="error" icon={OctagonAlert}>
          {a.message}
        </Notice>
      ))}
      {warnings.map((a, i) => (
        <Notice key={`w${i}`} tone="warning" icon={TriangleAlert}>
          {a.message}
        </Notice>
      ))}
      {(result.solvedAlerts ?? []).slice(0, 4).map((a, i) => (
        <div key={`s${i}`} className="flex items-start gap-1.5 text-[12px] text-success">
          <CircleCheck className="mt-0.5 size-3.5 shrink-0" /> Se resuelve: {a.message}
        </div>
      ))}
      {(result.errorsAfter ?? 0) > 0 && (
        <span className="text-xs text-danger">
          Quedarían {result.errorsAfter} {result.errorsAfter === 1 ? "error" : "errores"} que impiden aprobar el metrado.
        </span>
      )}
    </div>
  );
}

export function sidesOf(e: DetectedElement): [number, number, number, number][] {
  const pts = e.outline.slice();
  if (pts.length > 2 && pts[0][0] === pts[pts.length - 1][0] && pts[0][1] === pts[pts.length - 1][1]) pts.pop();
  if (pts.length < 3) return [];
  return pts.map((p, i) => {
    const q = pts[(i + 1) % pts.length];
    return [p[0], p[1], q[0], q[1]];
  });
}

function insidePolygon(x: number, y: number, poly: [number, number][]): boolean {
  let inside = false;
  for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
    const [xi, yi] = poly[i];
    const [xj, yj] = poly[j];
    if (yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi || 1e-12) + xi) inside = !inside;
  }
  return inside;
}

function distanceToSegment(x: number, y: number, [ax, ay]: [number, number], [bx, by]: [number, number]): number {
  const dx = bx - ax;
  const dy = by - ay;
  const t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy || 1e-12)));
  return Math.hypot(x - (ax + t * dx), y - (ay + t * dy));
}

export function proposedSides(ws: Workspace, e: DetectedElement): number[] {
  const walls = ws.elements.filter((w) => w.viewId === e.viewId && w.elementClass === "WALL" && w.outline.length >= 3).map((w) => w.outline as [number, number][]);
  return sidesOf(e)
    .map(([x1, y1, x2, y2], i) => {
      const mx = (x1 + x2) / 2;
      const my = (y1 + y2) / 2;
      const touches = walls.some((poly) => insidePolygon(mx, my, poly) || poly.some((p, k) => distanceToSegment(mx, my, p, poly[(k + 1) % poly.length]) < 0.03));
      return touches ? -1 : i;
    })
    .filter((i) => i >= 0);
}

function SidesPicker({ e, value, onChange }: { e: DetectedElement; value: number[]; onChange: (sides: number[]) => void }) {
  const sides = sidesOf(e);
  if (!sides.length) return <span className="text-subtle">El contorno del elemento no tiene lados que marcar.</span>;
  const xs = e.outline.map((p) => p[0]);
  const ys = e.outline.map((p) => p[1]);
  const minX = Math.min(...xs);
  const minY = Math.min(...ys);
  const w = Math.max(...xs) - minX || 1;
  const h = Math.max(...ys) - minY || 1;
  const pad = Math.max(w, h) * 0.25;
  const chosen = new Set(value);
  const toggle = (i: number) => onChange(chosen.has(i) ? value.filter((x) => x !== i) : [...value, i].sort((a, b) => a - b));
  const length = (s: [number, number, number, number]) => Math.hypot(s[2] - s[0], s[3] - s[1]);
  return (
    <div className="flex flex-wrap items-start gap-3">
      <svg viewBox={`${minX - pad} ${-(minY + h + pad)} ${w + 2 * pad} ${h + 2 * pad}`} className="h-[120px] w-[120px] rounded-md border bg-background" role="group" aria-label="Lados del elemento">
        <polygon points={e.outline.map((p) => `${p[0]},${-p[1]}`).join(" ")} fill="currentColor" fillOpacity={0.06} stroke="none" />
        {sides.map((s, i) => (
          <line
            key={i}
            x1={s[0]}
            y1={-s[1]}
            x2={s[2]}
            y2={-s[3]}
            stroke={chosen.has(i) ? "#f59e0b" : "#71717a"}
            strokeWidth={chosen.has(i) ? Math.max(w, h) * 0.07 : Math.max(w, h) * 0.035}
            strokeLinecap="round"
            className="cursor-pointer"
            data-side={i}
            onClick={() => toggle(i)}
          >
            <title>{`Lado ${i + 1}: ${n2(length(s))} m`}</title>
          </line>
        ))}
      </svg>
      <div className="flex flex-col gap-1 text-[12.5px]">
        {sides.map((s, i) => (
          <label key={i} className="flex items-center gap-1.5">
            <input type="checkbox" checked={chosen.has(i)} onChange={() => toggle(i)} />
            Lado {i + 1} · {n2(length(s))} m
          </label>
        ))}
        <span className="text-xs text-subtle">
          Expuesto: {n2(value.reduce((sum, i) => sum + (sides[i] ? length(sides[i]) : 0), 0))} de {n2(sides.reduce((sum, s) => sum + length(s), 0))} m
        </span>
      </div>
    </div>
  );
}

function Shell({ title, description, children, footer }: { title: string; description?: React.ReactNode; children: React.ReactNode; footer?: React.ReactNode }) {
  const close = useTakeoffStore((s) => s.closeCorrection);
  return (
    <div className="flex h-full min-h-0 flex-col bg-panel" data-correction-panel>
      <div className="flex shrink-0 items-start gap-2 border-b px-3 py-2">
        <div className="min-w-0 flex-1">
          <h2 className="text-[14px] font-semibold">{title}</h2>
          {description && <div className="text-xs text-subtle">{description}</div>}
        </div>
        <Button variant="ghost" size="icon-xs" title="Cerrar sin guardar" aria-label="Cerrar" onClick={close}>
          <X />
        </Button>
      </div>
      <div className="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto p-3">{children}</div>
      {footer && <div className="flex shrink-0 flex-wrap items-center justify-end gap-1.5 border-t px-3 py-2">{footer}</div>}
    </div>
  );
}

const lineDescription = (line: TakeoffLine) => (
  <>
    <span className="font-mono">{line.catalogCode}</span> {line.workItemName} · {n4(line.quantity)} {line.unit.toLowerCase()}
  </>
);

function PlanPicker({ ws, ids, hint }: { ws: Workspace; ids: number[]; hint: string }) {
  const selection = useTakeoffStore((s) => s.selection);
  const { select, clearSelection } = useTakeoffStore();
  const chosen = ids.filter((id) => selection.has(id));
  return (
    <div className="flex flex-col gap-1.5">
      <Notice tone="info" icon={MousePointerClick}>
        {hint} Los de esta partida están resaltados en el plano; cada clic suma o quita uno. También puedes arrastrar con <kbd>Shift</kbd> para tomar un área.
      </Notice>
      <div className="flex flex-wrap items-center gap-1.5 text-xs">
        <Badge tone={chosen.length ? "info" : undefined}>
          {chosen.length} de {ids.length} elegidos
        </Badge>
        <Button variant="outline" size="xs" onClick={() => select(ids, { fromPlan: false })}>
          Todos
        </Button>
        <Button variant="outline" size="xs" disabled={!chosen.length} onClick={clearSelection}>
          Ninguno
        </Button>
        <Button variant="ghost" size="xs" onClick={() => frameElements(ws, chosen.length ? chosen : ids)}>
          <Scan />
          Encuadrar
        </Button>
      </div>
    </div>
  );
}

type Step = "ask" | "missing" | "extra" | "measure" | "partial" | "support";

const ASK: { step: Step; title: string; text: string }[] = [
  { step: "missing", title: "Falta un elemento", text: "Lo dibujas en el plano y se mide solo." },
  { step: "extra", title: "Sobra un elemento", text: "Lo tocas en el plano y sale de esta partida; sigue en las demás." },
  { step: "measure", title: "Una medida está mal", text: "Corriges su contorno, su altura o su ancho en el plano." },
  { step: "partial", title: "Solo una parte lleva la partida", text: "Lados expuestos, caras de muro o cuantía de acero." },
  { step: "support", title: "Hay algo que no está en el plano", text: "Una fila de sustento: veces × largo × ancho × alto." },
];

function SaveButton({ ws, ready, busy, onSave, children = "Guardar" }: { ws: Workspace; ready: boolean; busy: boolean; onSave: () => void; children?: React.ReactNode }) {
  return (
    <Button disabled={!ready || busy || ws.approved} title={!ready ? "Elige qué corregir: el efecto se calcula solo y luego se guarda" : undefined} onClick={onSave}>
      {busy && <LoaderCircle className="animate-spin" />}
      {children}
    </Button>
  );
}

function CorrectLinePanel({ ws, line }: { ws: Workspace; line: TakeoffLine }) {
  const rule = line.addedTakeoffLineId == null ? ws.rules.get(line.takeoffRuleId) : undefined;
  const formula = rule?.formula;
  const { preview, problem, busy, simulate, save, reset, seen } = useCorrection(ws);
  const { setTool, select, closeCorrection, setSides } = useTakeoffStore();
  const selection = useTakeoffStore((s) => s.selection);
  const sidesPick = useTakeoffStore((s) => s.sides);
  const [step, setStep] = useState<Step>("ask");
  const [beamParts, setBeamParts] = useState<number[]>([0, 1, 2]);
  const [faces, setFaces] = useState(1);
  const [ratio, setRatio] = useState(rule?.ratio != null ? String(rule.ratio) : "");
  const [row, setRow] = useState({ description: "", times: "1", length: "", width: "", height: "", kgPerM: "", deduction: false });
  const measures = rowMeasures(line.unit);
  const chosen = useMemo(() => line.elementIds.filter((id) => selection.has(id)), [line.elementIds, selection]);
  const sidesStep = step === "partial" && formula === "PERIMETER_X_HEIGHT";
  const sidesElement = sidesStep ? (chosen[chosen.length - 1] ?? null) : null;
  useEffect(() => {
    if (!sidesStep) return;
    if (chosen.length > 1 && sidesElement != null) select([sidesElement], { fromPlan: false });
    if (sidesPick.element !== sidesElement) setSides(sidesElement, []);
  }, [sidesStep, chosen.length, sidesElement, sidesPick.element, select, setSides]);
  useEffect(() => {
    if (!sidesStep) setSides(null, []);
  }, [sidesStep, setSides]);
  useEffect(() => {
    if (sidesElement != null) frameElements(ws, [sidesElement]);
  }, [sidesElement, ws]);
  const sides = useMemo(() => (sidesPick.element === sidesElement ? sidesPick.sides : []), [sidesPick, sidesElement]);

  const correction: Correction | null = useMemo(() => {
    if (step === "extra" && rule && chosen.length) return { kind: "adjust", body: { elementIds: chosen, takeoffRuleId: line.takeoffRuleId, excluded: true } };
    if (step === "partial" && rule) {
      if (formula === "PERIMETER_X_HEIGHT" && sidesElement != null && sides.length)
        return { kind: "adjust", body: { elementIds: [sidesElement], takeoffRuleId: line.takeoffRuleId, sides } };
      if (formula === "BEAM_EXPOSED_SURFACE" && chosen.length && beamParts.length) return { kind: "adjust", body: { elementIds: chosen, takeoffRuleId: line.takeoffRuleId, sides: beamParts } };
      if ((formula === "WALL_TWO_FACES" || formula === "TWO_SIDES_LENGTH_X_HEIGHT") && chosen.length) return { kind: "adjust", body: { elementIds: chosen, takeoffRuleId: line.takeoffRuleId, faces } };
      const r = parseMetres(ratio);
      if (formula === "STEEL_BY_RATIO" && chosen.length && r) return { kind: "adjust", body: { elementIds: chosen, takeoffRuleId: line.takeoffRuleId, ratio: r } };
    }
    if (step === "support" && row.description.trim() && Number(row.times) >= 1) {
      const num = (v: string) => (v.trim() ? (parseMetres(v) ?? undefined) : undefined);
      return {
        kind: "addRow",
        body: {
          ...(line.addedTakeoffLineId != null ? { addedTakeoffLineId: line.addedTakeoffLineId } : { takeoffRuleId: line.takeoffRuleId, workItemId: line.workItemId }),
          description: row.description.trim(),
          times: Math.round(Number(row.times)),
          length: num(row.length),
          width: num(row.width),
          height: num(row.height),
          kgPerM: num(row.kgPerM),
          deduction: row.deduction,
        },
      };
    }
    return null;
  }, [step, rule, chosen, formula, sidesElement, sides, beamParts, faces, ratio, row, line]);
  useAutoPreview(correction, simulate, reset);

  const go = (s: Step) => setStep(s);
  const sidesEl = sidesElement != null ? ws.elementsById.get(sidesElement) : undefined;
  const picking = step === "extra" || (step === "partial" && formula !== "PERIMETER_X_HEIGHT" && formula !== undefined);

  return (
    <Shell
      title="Corregir cantidad"
      description={lineDescription(line)}
      footer={
        <>
          {step !== "ask" && (
            <Button variant="ghost" className="mr-auto" onClick={() => go("ask")}>
              Volver
            </Button>
          )}
          <Button variant="outline" onClick={closeCorrection}>
            Cancelar
          </Button>
          {step === "missing" && (
            <Button
              onClick={() => {
                useEditStore.getState().chooseClass(line.elementClass);
                closeCorrection();
                setTool("add");
              }}
            >
              Dibujar en el plano
            </Button>
          )}
          {step === "measure" && (
            <Button
              onClick={() => {
                closeCorrection();
                setTool("edit");
                useTakeoffStore.setState({ line: line.key });
                frameElements(ws, line.elementIds);
                toast.info("Toca el elemento en el plano: su forma, su altura y su ancho se corrigen en el inspector", { id: "measure-hint" });
              }}
            >
              Ir al plano
            </Button>
          )}
          {["extra", "partial", "support"].includes(step) && (
            <SaveButton
              ws={ws}
              busy={busy}
              ready={seen(correction) && !problem}
              onSave={async () => {
                if (correction && (await save(correction, "Corrección guardada: el metrado se recalculó"))) closeCorrection();
              }}
            />
          )}
        </>
      }
    >
      {step === "ask" && (
        <div className="grid gap-1.5" role="list">
          <span className="text-subtle">¿Qué está mal? Nunca se escribe el total: cada respuesta lleva a algo que se mide.</span>
          {ASK.filter((a) => !(line.addedTakeoffLineId != null && (a.step === "extra" || a.step === "partial"))).map((a) => (
            <button key={a.step} role="listitem" className="flex flex-col items-start rounded-lg border px-3 py-2 text-left hover:bg-elevated" onClick={() => go(a.step)}>
              <b>{a.title}</b>
              <span className="text-xs text-subtle">{a.text}</span>
            </button>
          ))}
        </div>
      )}

      {step === "missing" && (
        <Notice tone="info">
          Se abre la herramienta <b>Agregar</b> con {className(line.elementClass).toLowerCase()} ya elegido: lo dibujas en el plano, se mide con las mismas fórmulas y entra solo en sus partidas.
        </Notice>
      )}

      {step === "measure" && (
        <Notice tone="info">
          Los elementos de la partida quedan resaltados y se activa <b>Editar la forma</b>: tocas el que está mal, arrastras sus vértices o escribes su largo y ancho exactos, y su altura o ancho en el inspector. La partida se recalcula sola.
        </Notice>
      )}

      {step === "extra" && <PlanPicker ws={ws} ids={line.elementIds} hint="Toca en el plano los elementos que no llevan esta partida: siguen en sus demás partidas y se pueden devolver." />}

      {sidesStep && (
        <>
          <Notice tone="info" icon={MousePointerClick}>
            Toca en el plano el elemento (uno a la vez) y luego <b>sus lados</b>: en ámbar los que llevan la partida. Los de esta partida están resaltados.
          </Notice>
          {sidesEl ? (
            <>
              <div className="text-xs text-subtle">
                {className(sidesEl.elementClass)} · {viewOf(ws, sidesEl)}
              </div>
              <SidesPicker e={sidesEl} value={sides} onChange={(s) => setSides(sidesEl.id, s)} />
              <div>
                <Button variant="outline" size="xs" onClick={() => setSides(sidesEl.id, proposedSides(ws, sidesEl))}>
                  <Sparkles />
                  Proponer: los que no tocan un muro
                </Button>
              </div>
            </>
          ) : (
            <span className="text-subtle">Aún no tocas ningún elemento.</span>
          )}
        </>
      )}
      {step === "partial" && formula === "BEAM_EXPOSED_SURFACE" && (
        <div className="flex flex-wrap gap-3">
          <span className="w-full text-xs text-subtle">Qué lleva la partida en los elementos que toques:</span>
          {["Fondo", "Costado 1", "Costado 2"].map((label, i) => (
            <label key={i} className="flex items-center gap-1.5">
              <input type="checkbox" checked={beamParts.includes(i)} onChange={(ev) => setBeamParts(ev.target.checked ? [...beamParts, i].sort() : beamParts.filter((x) => x !== i))} />
              {label}
            </label>
          ))}
        </div>
      )}
      {step === "partial" && (formula === "WALL_TWO_FACES" || formula === "TWO_SIDES_LENGTH_X_HEIGHT") && (
        <div className="flex gap-3">
          {[1, 2].map((f) => (
            <label key={f} className="flex items-center gap-1.5">
              <input type="radio" checked={faces === f} onChange={() => setFaces(f)} />
              {f === 1 ? "Una cara" : "Dos caras"}
            </label>
          ))}
        </div>
      )}
      {step === "partial" && formula === "STEEL_BY_RATIO" && (
        <label className="flex flex-col gap-1 text-xs text-subtle">
          Cuantía del elemento (kg/m³)
          <Input className="w-[140px] text-right font-mono" value={ratio} inputMode="decimal" onChange={(ev) => setRatio(ev.target.value)} />
          {rule?.ratio != null && (
            <span>
              Por defecto {n2(rule.ratio)}; se admite de {n2(rule.ratio / 2)} a {n2(rule.ratio * 2)}.
            </span>
          )}
        </label>
      )}
      {picking && step === "partial" && <PlanPicker ws={ws} ids={line.elementIds} hint="Toca en el plano los elementos a los que se aplica." />}
      {step === "partial" && !["PERIMETER_X_HEIGHT", "BEAM_EXPOSED_SURFACE", "WALL_TWO_FACES", "TWO_SIDES_LENGTH_X_HEIGHT", "STEEL_BY_RATIO"].includes(formula ?? "") && (
        <Notice tone="info">Esta medida no admite una parte del elemento: usa otra respuesta (sacar el elemento o una fila de sustento).</Notice>
      )}

      {step === "support" && (
        <div className="grid gap-2">
          <span className="text-subtle">
            En {line.unit.toLowerCase()} se necesita {measures.need}. El sistema multiplica; ninguna medida puede superar las plantas ni la altura del edificio.
          </span>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Qué se mide
            <Input value={row.description} maxLength={200} placeholder="Losa del patio" onChange={(ev) => setRow({ ...row, description: ev.target.value })} />
          </label>
          <div className="flex flex-wrap items-end gap-2">
            <label className="flex flex-col gap-1 text-xs text-subtle">
              Veces
              <Input className="w-[64px] text-right font-mono" value={row.times} inputMode="numeric" onChange={(ev) => setRow({ ...row, times: ev.target.value })} />
            </label>
            {(["length", "width", "height", "kgPerM"] as const)
              .filter((f) => measures.fields.includes(f))
              .map((f) => (
                <label key={f} className="flex flex-col gap-1 text-xs text-subtle">
                  {{ length: "Largo (m)", width: "Ancho (m)", height: "Alto (m)", kgPerM: "kg/m" }[f]}
                  <Input className="w-[78px] text-right font-mono" value={row[f]} inputMode="decimal" onChange={(ev) => setRow({ ...row, [f]: ev.target.value })} />
                </label>
              ))}
          </div>
          <label className="flex items-center gap-1.5">
            <input type="checkbox" checked={row.deduction} onChange={(ev) => setRow({ ...row, deduction: ev.target.checked })} />
            Es un descuento
          </label>
        </div>
      )}

      {["extra", "partial", "support"].includes(step) && <PreviewCard result={correction ? preview : null} problem={correction ? problem : null} busy={busy} />}
    </Shell>
  );
}

const viewOf = (ws: Workspace, e: DetectedElement) => {
  const v = ws.views.get(e.viewId);
  return v ? `${v.sheet.code ?? ""} · ${v.title ?? viewKind(v)}` : "Sin vista";
};

function LineCorrectionsPanel({ ws, line, removing }: { ws: Workspace; line: TakeoffLine; removing: boolean }) {
  const corrections = useCorrections(ws);
  const { preview, problem, busy, simulate, save, reset } = useCorrection(ws);
  const { select, closeCorrection } = useTakeoffStore();
  const [pending, setPending] = useState<{ c: Correction; label: string } | null>(() =>
    removing && line.addedTakeoffLineId == null ? { c: { kind: "remove", takeoffRuleId: line.takeoffRuleId, removed: true }, label: "Quitar la partida" } : null,
  );
  const [first] = useState(pending);
  useEffect(() => {
    if (first) void simulate(first.c);
  }, [first, simulate]);
  const ask = (c: Correction, label: string) => {
    reset();
    setPending({ c, label });
    void simulate(c);
  };
  const data = corrections.data;
  const rows = (data?.supportRows ?? []).filter((r) =>
    line.addedTakeoffLineId != null ? r.addedTakeoffLineId === line.addedTakeoffLineId : r.takeoffRuleId === line.takeoffRuleId && r.workItemId === line.workItemId,
  );
  const adjusted = line.addedTakeoffLineId != null ? [] : (data?.adjustments ?? []).filter((a) => a.takeoffRuleId === line.takeoffRuleId);
  const describe = (a: (typeof adjusted)[number]) =>
    a.excluded ? "fuera de la partida" : a.sides ? `${a.sides.length} ${a.sides.length === 1 ? "lado" : "lados"}` : a.faces ? `${a.faces} ${a.faces === 1 ? "cara" : "caras"}` : a.ratio ? `cuantía ${n2(a.ratio)} kg/m³` : "";
  return (
    <Shell
      title="Correcciones de la partida"
      description={
        <>
          <span className="font-mono">{line.catalogCode}</span> {line.workItemName} · calculado {n4(line.calculatedQuantity)} → {n4(line.quantity)} {line.unit.toLowerCase()}
        </>
      }
      footer={
        <>
          <Button variant="outline" onClick={closeCorrection}>
            Cerrar
          </Button>
          {pending && (
            <SaveButton
              ws={ws}
              busy={busy}
              ready={!!preview && !problem}
              onSave={async () => {
                if (await save(pending.c, `${pending.label}: hecho`, pending.label.toLowerCase())) {
                  setPending(null);
                  reset();
                  if (pending.c.kind === "remove" || pending.c.kind === "deleteLine") closeCorrection();
                }
              }}
            />
          )}
        </>
      }
    >
      {line.addedTakeoffLineId != null ? (
        <div className="flex flex-wrap items-center gap-2">
          <Badge tone="info">Partida agregada</Badge>
          <Button variant="outline" size="xs" className="text-danger" disabled={ws.approved} onClick={() => ask({ kind: "deleteLine", lineId: line.addedTakeoffLineId! }, "Quitar la partida agregada")}>
            Quitar la partida agregada
          </Button>
        </div>
      ) : (
        <div className="flex flex-wrap items-center gap-2">
          {line.removed ? <Badge tone="warning">Quitada en este metrado</Badge> : <span className="text-subtle">La partida se paga en este metrado.</span>}
          <Button
            variant="outline"
            size="xs"
            disabled={ws.approved}
            onClick={() => ask({ kind: "remove", takeoffRuleId: line.takeoffRuleId, removed: !line.removed }, line.removed ? "Restaurar la partida" : "Quitar la partida")}
          >
            {line.removed ? "Restaurar" : "Quitar partida"}
          </Button>
        </div>
      )}
      <div>
        <b>Filas de sustento</b>
        {rows.length === 0 ? (
          <p className="text-subtle">Ninguna.</p>
        ) : (
          <table className="data-table mt-1 text-[12.5px]">
            <tbody>
              {rows.map((r) => (
                <tr key={r.id}>
                  <td>
                    {r.deduction ? "Descuento: " : ""}
                    {r.description}
                    <div className="font-mono text-xs text-subtle">
                      {r.times} × {[r.length, r.width, r.height, r.kgPerM].filter((v) => v != null).map((v) => n2(v)).join(" × ")} = {n4(r.quantity)}
                    </div>
                  </td>
                  <td className="w-[60px]">
                    <Button variant="ghost" size="xs" className="text-danger" disabled={ws.approved} onClick={() => ask({ kind: "deleteRow", rowId: r.id! }, "Quitar la fila")}>
                      Quitar
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
      <div>
        <b>Elementos corregidos</b>
        {adjusted.length === 0 ? (
          <p className="text-subtle">Ninguno.</p>
        ) : (
          <table className="data-table mt-1 text-[12.5px]">
            <tbody>
              {adjusted.map((a) => {
                const e = ws.elementsById.get(a.elementId!);
                return (
                  <tr
                    key={a.elementId}
                    className="row cursor-pointer"
                    title="Verlo en el plano"
                    onClick={() => {
                      select([a.elementId!], { fromPlan: false });
                      frameElements(ws, [a.elementId!]);
                    }}
                  >
                    <td>
                      {e ? className(e.elementClass) : "Elemento"} <span className="text-xs text-subtle">· {e ? viewOf(ws, e) : ""}</span>
                      <div className="text-xs text-subtle">{describe(a)}</div>
                    </td>
                    <td className="w-[70px]">
                      <Button
                        variant="ghost"
                        size="xs"
                        disabled={ws.approved}
                        onClick={(ev) => {
                          ev.stopPropagation();
                          ask({ kind: "adjust", body: { elementIds: [a.elementId!], takeoffRuleId: line.takeoffRuleId, reset: true } }, "Devolver el elemento");
                        }}
                      >
                        Devolver
                      </Button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>
      {pending && (
        <>
          <b>{pending.label}</b>
          <PreviewCard result={preview} problem={problem} busy={busy} />
        </>
      )}
    </Shell>
  );
}

function AddLinePanel({ ws }: { ws: Workspace }) {
  const catalog = useCatalog();
  const selection = useTakeoffStore((s) => s.selection);
  const { clearSelection, closeCorrection } = useTakeoffStore();
  const { preview, problem, busy, simulate, save, reset, seen } = useCorrection(ws);
  const [search, setSearch] = useState("");
  const [itemId, setItemId] = useState<number | null>(null);
  const [formula, setFormula] = useState<TakeoffFormula | "">("");
  const [ratio, setRatio] = useState("");
  const [chapter, setChapter] = useState("");
  const [useSelection, setUseSelection] = useState(true);
  const selected = [...selection].filter((id) => {
    const e = ws.elementsById.get(id);
    return !!e && e.elementClass !== "OTHER" && e.elementClass !== "UNKNOWN";
  });
  const item = catalog.data?.items.find((w) => w.id === itemId);
  const found = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (q.length < 2) return [];
    return (catalog.data?.items ?? []).filter((w) => w.catalogCode.toLowerCase().includes(q) || w.name.toLowerCase().includes(q)).slice(0, 60);
  }, [catalog.data, search]);
  const formulas = item ? (Object.keys(FORMULAS) as TakeoffFormula[]).filter((f) => formulaFits(f, item.unit)) : [];
  const group = item?.catalogCode.includes(".") ? item.catalogCode.slice(0, item.catalogCode.lastIndexOf(".")) : "";
  const r = parseMetres(ratio);
  const selectedKey = selected.join(",");
  const correction: Correction | null = useMemo(
    () =>
      item && formula && (formula !== "STEEL_BY_RATIO" || r) && (!useSelection || selectedKey)
        ? {
            kind: "addLine",
            body: {
              workItemId: item.id,
              formula,
              ratio: formula === "STEEL_BY_RATIO" ? (r ?? undefined) : undefined,
              chapterCode: chapter.trim() || undefined,
              elementIds: useSelection ? selectedKey.split(",").map(Number) : [],
            },
          }
        : null,
    [item, formula, r, chapter, useSelection, selectedKey],
  );
  useAutoPreview(correction, simulate, reset);
  const missing = !item ? "elige la partida" : !formula ? "elige cómo se mide" : formula === "STEEL_BY_RATIO" && !r ? "escribe la cuantía" : useSelection && !selected.length ? "toca sus elementos en el plano" : null;

  return (
    <Shell
      title="Agregar partida"
      description="Una partida que ninguna regla genera, medida sobre los elementos que toques en el plano."
      footer={
        <>
          {missing && <span className="mr-auto text-xs text-subtle">Falta: {missing}</span>}
          <Button variant="outline" onClick={closeCorrection}>
            Cancelar
          </Button>
          <SaveButton
            ws={ws}
            busy={busy}
            ready={seen(correction) && !problem}
            onSave={async () => {
              if (correction && (await save(correction, "Partida agregada: el metrado se recalculó"))) closeCorrection();
            }}
          >
            Agregar
          </SaveButton>
        </>
      }
    >
      <label className="flex flex-col gap-1 text-xs text-subtle">
        1. Partida del catálogo
        {item ? (
          <div className="flex items-center gap-2 text-[13px] text-foreground">
            <Badge className="font-mono">{item.catalogCode}</Badge>
            <span className="flex-1 truncate">{item.name}</span>
            <span className="font-mono text-subtle">{item.unit}</span>
            <Button variant="ghost" size="xs" onClick={() => (setItemId(null), setFormula(""))}>
              Cambiar
            </Button>
          </div>
        ) : (
          <Input autoFocus value={search} placeholder="Código o nombre (por ejemplo, pintura)" onChange={(ev) => setSearch(ev.target.value)} />
        )}
      </label>
      {!item && found.length > 0 && (
        <div className="max-h-[220px] overflow-auto rounded-md border">
          {found.map((w) => (
            <button
              key={w.id}
              className="flex w-full items-center gap-2 border-b px-2 py-1 text-left last:border-b-0 hover:bg-elevated"
              onClick={() => {
                setItemId(w.id);
                setFormula("");
              }}
            >
              <span className="font-mono text-subtle">{w.catalogCode}</span>
              <span className="flex-1 truncate">{w.name}</span>
              <span className="font-mono text-xs">{w.unit}</span>
            </button>
          ))}
        </div>
      )}
      {!item && search.trim().length >= 2 && !found.length && !catalog.isLoading && <span className="text-xs text-subtle">Nada en el catálogo con «{search.trim()}».</span>}
      {item && (
        <>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            2. Cómo se mide (solo las fórmulas que dan {item.unit})
            <select className={selectClass} value={formula} onChange={(ev) => setFormula(ev.target.value as TakeoffFormula)}>
              <option value="">Elegir…</option>
              {formulas.map((f) => (
                <option key={f} value={f}>
                  {FORMULAS[f]}
                </option>
              ))}
            </select>
            {formulas.length === 0 && <span className="text-danger">Ninguna fórmula da {item.unit}: usa filas de sustento sobre una partida existente.</span>}
          </label>
          {formula === "STEEL_BY_RATIO" && (
            <label className="flex flex-col gap-1 text-xs text-subtle">
              Cuantía (kg/m³)
              <Input className="w-[140px] text-right font-mono" value={ratio} inputMode="decimal" onChange={(ev) => setRatio(ev.target.value)} />
            </label>
          )}
          <div className="flex flex-col gap-1.5">
            <span className="text-xs text-subtle">3. Sobre qué</span>
            <label className="flex items-center gap-1.5">
              <input type="radio" checked={useSelection} onChange={() => setUseSelection(true)} />
              Los elementos que toque en el plano
            </label>
            {useSelection && (
              <div className="flex flex-col gap-1.5 pl-5">
                <Notice tone="info" icon={MousePointerClick}>
                  Toca en el plano los elementos que llevan la partida: cada clic suma o quita uno; <kbd>Shift</kbd> + arrastrar toma un área.
                </Notice>
                <div className="flex items-center gap-1.5">
                  <Badge tone={selected.length ? "info" : "warning"}>{selected.length} elegidos</Badge>
                  <Button variant="outline" size="xs" disabled={!selected.length} onClick={clearSelection}>
                    Ninguno
                  </Button>
                  {selected.length > 0 && (
                    <Button variant="ghost" size="xs" onClick={() => frameElements(ws, selected)}>
                      <Scan />
                      Encuadrar
                    </Button>
                  )}
                </div>
              </div>
            )}
            <label className="flex items-center gap-1.5">
              <input type="radio" checked={!useSelection} onChange={() => setUseSelection(false)} />
              Sin elementos (después le agregas filas de sustento)
            </label>
          </div>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Capítulo del presupuesto
            <Input className="w-[180px] font-mono" value={chapter} placeholder={group} onChange={(ev) => setChapter(ev.target.value)} />
          </label>
        </>
      )}
      <PreviewCard result={correction ? preview : null} problem={correction ? problem : null} busy={busy && !!correction} />
    </Shell>
  );
}

function ChangeWorkItemPanel({ ws, line }: { ws: Workspace; line: TakeoffLine }) {
  const catalog = useCatalog();
  const actions = useElementActions(ws);
  const selection = useTakeoffStore((s) => s.selection);
  const { closeCorrection } = useTakeoffStore();
  const [search, setSearch] = useState("");
  const [itemId, setItemId] = useState<number | null>(null);
  const [scope, setScope] = useState<"line" | "some">("line");
  const chosen = line.elementIds.filter((id) => selection.has(id));
  const unit = line.unit.toUpperCase();
  const groupOf = (code: string) => (code.includes(".") ? code.slice(0, code.lastIndexOf(".")) : code);
  const ownGroup = groupOf(line.catalogCode);
  const options = useMemo(() => {
    const q = search.trim().toLowerCase();
    const sameUnit = (catalog.data?.items ?? []).filter((w) => w.unit.toUpperCase() === unit && w.id !== line.workItemId);
    if (q.length < 2) return sameUnit.filter((w) => groupOf(w.catalogCode) === ownGroup).slice(0, 60);
    return sameUnit.filter((w) => w.catalogCode.toLowerCase().includes(q) || w.name.toLowerCase().includes(q)).slice(0, 60);
  }, [catalog.data, search, unit, line.workItemId, ownGroup]);
  const item = catalog.data?.items.find((w) => w.id === itemId);
  const otherGroup = !!item && groupOf(item.catalogCode) !== ownGroup;
  const name = item ? `${item.catalogCode} ${item.name}` : "";
  const apply = async () => {
    if (!item) return;
    const done = scope === "line" ? await actions.chooseWorkItem(line, item.id, name) : await actions.chooseWorkItemFor(chosen, line, item.id, name);
    if (done) closeCorrection();
  };

  return (
    <Shell
      title="Cambiar partida"
      description={lineDescription(line)}
      footer={
        <>
          <Button variant="outline" onClick={closeCorrection}>
            Cancelar
          </Button>
          <Button disabled={!item || actions.busy || ws.approved || (scope === "some" && !chosen.length)} onClick={() => void apply()}>
            {actions.busy && <LoaderCircle className="animate-spin" />}
            Aplicar a {scope === "line" ? line.elementIds.length : chosen.length}
          </Button>
        </>
      }
    >
      <span className="text-subtle">
        La cantidad no cambia: cambia la partida que la paga (por ejemplo, muro de soga a muro de cabeza). Solo partidas en {line.unit.toLowerCase()}, la unidad de esta medida.
      </span>
      <label className="flex flex-col gap-1 text-xs text-subtle">
        Nueva partida
        {item ? (
          <div className="flex items-center gap-2 text-[13px] text-foreground">
            <Badge className="font-mono">{item.catalogCode}</Badge>
            <span className="flex-1 truncate">{item.name}</span>
            <Button variant="ghost" size="xs" onClick={() => setItemId(null)}>
              Otra
            </Button>
          </div>
        ) : (
          <Input autoFocus value={search} placeholder="Buscar en todo el catálogo por código o nombre" onChange={(ev) => setSearch(ev.target.value)} />
        )}
      </label>
      {!item && (
        <>
          {search.trim().length < 2 && <span className="text-xs text-subtle">De su mismo grupo ({ownGroup}):</span>}
          {catalog.isLoading ? (
            <span className="flex items-center gap-2 text-subtle">
              <LoaderCircle className="size-4 animate-spin" /> Cargando el catálogo…
            </span>
          ) : options.length ? (
            <div className="max-h-[240px] overflow-auto rounded-md border">
              {options.map((w) => (
                <button key={w.id} className="flex w-full items-center gap-2 border-b px-2 py-1 text-left last:border-b-0 hover:bg-elevated" onClick={() => setItemId(w.id)}>
                  <span className="font-mono text-subtle">{w.catalogCode}</span>
                  <span className="flex-1 truncate">{w.name}</span>
                </button>
              ))}
            </div>
          ) : (
            <span className="text-xs text-subtle">
              {search.trim().length < 2 ? "Su grupo no tiene otra partida en esta unidad: busca en todo el catálogo." : `Nada en ${line.unit.toLowerCase()} con «${search.trim()}».`}
            </span>
          )}
        </>
      )}
      {otherGroup && (
        <Notice tone="warning" icon={TriangleAlert}>
          Es de otro grupo del catálogo ({groupOf(item!.catalogCode)}). Se permite, pero revisa que sea la misma clase de trabajo. Si lo que está mal es el tipo del elemento (soga o cabeza), cámbialo en el inspector del elemento: trae solas todas sus partidas.
        </Notice>
      )}
      <div className="flex flex-col gap-1.5">
        <span className="text-xs text-subtle">A qué elementos</span>
        <label className="flex items-center gap-1.5">
          <input type="radio" checked={scope === "line"} onChange={() => setScope("line")} />
          A toda la partida ({line.elementIds.length} elementos)
        </label>
        <label className="flex items-center gap-1.5">
          <input type="radio" checked={scope === "some"} onChange={() => setScope("some")} />
          Solo a los que toque en el plano
        </label>
        {scope === "some" && <PlanPicker ws={ws} ids={line.elementIds} hint="Toca en el plano los elementos que pasan a la nueva partida." />}
      </div>
    </Shell>
  );
}

export function CorrectionPanel({ ws }: { ws: Workspace }) {
  const session = useTakeoffStore((s) => s.correction);
  const close = useTakeoffStore((s) => s.closeCorrection);
  if (!session) return null;
  if (session.kind === "add") return <AddLinePanel ws={ws} />;
  const line = ws.lines.find((l) => l.key === session.line);
  if (!line) {
    return (
      <Shell title="Corrección">
        <span className="text-subtle">La partida ya no está en la planilla (se recalculó).</span>
        <div>
          <Button variant="outline" size="xs" onClick={close}>
            Cerrar
          </Button>
        </div>
      </Shell>
    );
  }
  const key = `${session.kind}:${line.key}`;
  if (session.kind === "correct") return <CorrectLinePanel key={key} ws={ws} line={line} />;
  if (session.kind === "change") return <ChangeWorkItemPanel key={key} ws={ws} line={line} />;
  return <LineCorrectionsPanel key={key} ws={ws} line={line} removing={session.kind === "remove"} />;
}

export function ElementCorrections({ ws, e }: { ws: Workspace; e: DetectedElement }) {
  const corrections = useCorrections(ws);
  const openCorrection = useTakeoffStore((s) => s.openCorrection);
  const own = (corrections.data?.adjustments ?? []).filter((a) => a.elementId === e.id);
  if (!own.length) return null;
  return (
    <div className="flex flex-col gap-1 text-[12.5px]">
      {own.map((a) => {
        const line = ws.lines.find((l) => l.takeoffRuleId === a.takeoffRuleId);
        const rule = ws.rules.get(a.takeoffRuleId!);
        return (
          <div key={a.takeoffRuleId} className={cn("flex items-center gap-2 rounded-md border px-2 py-1", a.excluded && "border-warning-border")}>
            <span className="flex-1">
              {rule?.measure ?? "Medida"}:{" "}
              {a.excluded ? "fuera de la partida" : a.sides ? `${a.sides.length} lados expuestos` : a.faces ? `${a.faces} cara${a.faces === 1 ? "" : "s"}` : `cuantía ${n2(a.ratio)} kg/m³`}
            </span>
            {line && (
              <Button variant="ghost" size="xs" onClick={() => openCorrection("corrections", line.key, [e.id])}>
                Ver
              </Button>
            )}
          </div>
        );
      })}
    </div>
  );
}

export function ElementLinesSection({ ws, e, lines }: { ws: Workspace; e: DetectedElement; lines: TakeoffLine[] }) {
  const openCorrection = useTakeoffStore((s) => s.openCorrection);
  const measured = lines.filter((l) => l.addedTakeoffLineId == null && !l.removed);
  if (ws.approved && !measured.length) return null;
  return (
    <div className="flex flex-col gap-1.5">
      <ElementCorrections ws={ws} e={e} />
      {!ws.approved && measured.length > 0 && (
        <select
          aria-label="Corregir el elemento en una partida"
          className="h-[26px] rounded-sm border bg-panel px-2 text-[12.5px] text-foreground"
          value=""
          onChange={(ev) => {
            const line = measured.find((l) => l.key === ev.target.value);
            if (line) openCorrection("correct", line.key, [e.id]);
          }}
        >
          <option value="">Corregir en una partida…</option>
          {measured.map((l) => (
            <option key={l.key} value={l.key}>
              {l.measure} · {l.catalogCode}
            </option>
          ))}
        </select>
      )}
    </div>
  );
}
