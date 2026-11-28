"use client";

import { useQueryClient } from "@tanstack/react-query";
import { ArrowRight, Check, Copy, File, LoaderCircle, OctagonAlert, TriangleAlert } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { api, ApiError, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { type Inspection, setKey, useDrawingSet, useInspection } from "../data";
import { DrawingThumb, ThumbDrawings } from "./drawing-thumb";
import { WizardFooter } from "./upload-wizard";

type UnitWarning = components["schemas"]["UnitWarning"];

export const UNITS: Record<string, string> = { mm: "milímetros", cm: "centímetros", dm: "decímetros", m: "metros", in: "pulgadas", ft: "pies" };
const DXF_VERSIONS: Record<string, string> = { AC1009: "R12", AC1012: "R13", AC1014: "R14", AC1015: "2000", AC1018: "2004", AC1021: "2007", AC1024: "2010", AC1027: "2013", AC1032: "2018" };
const SCALES = ["1:20", "1:25", "1:50", "1:75", "1:100", "1:125", "1:200", "1:250", "1:500"];
const UNIT_DOUBTS = new Set(["UNIT_MISMATCH", "UNIT_SIZE_IMPLAUSIBLE"]);

type Choice = { unit: string; scale: string };

export function StepUnits({ setId, onNext }: { setId: number; onBack?: () => void; onNext: () => void }) {
  const queryClient = useQueryClient();
  const inspection = useInspection(setId);
  const set = useDrawingSet(setId);
  const [choices, setChoices] = useState<Record<number, Partial<Choice>>>({});
  const [after, setAfter] = useState<Record<number, UnitWarning[]>>({});
  const [busy, setBusy] = useState(false);

  if (inspection.isLoading || set.isLoading) {
    return (
      <div className="flex items-center gap-2.5 rounded-xl border bg-card p-6 text-muted-foreground">
        <LoaderCircle className="spinning size-5" />
        Inspeccionando los planos: versión del DXF, unidad, tamaño, láminas y vistas…
      </div>
    );
  }
  if (inspection.isError || !inspection.data || !set.data) {
    return <Notice tone="error">{inspection.error instanceof ApiError ? inspection.error.message : errorMessage(undefined)}</Notice>;
  }

  const drawings = inspection.data;
  const choiceOf = (d: Inspection): Partial<Choice> => {
    const doubt = (d.unitWarnings ?? []).some((w) => UNIT_DOUBTS.has(w.code ?? ""));
    return {
      unit: d.confirmedUnit ?? (doubt ? undefined : (d.detectedUnit ?? d.declaredUnit)),
      scale: d.confirmedScale ?? d.suggestedScale ?? "1:50",
      ...choices[d.drawingId!],
    };
  };
  const missing = drawings.filter((d) => !choiceOf(d).unit);
  const warned = Object.values(after).some((w) => w.length);

  const confirm = async () => {
    setBusy(true);
    try {
      const results = await Promise.all(
        drawings.map(async (d) => {
          const c = choiceOf(d) as Choice;
          const r = await unwrap(api.PUT("/api/drawings/{id}/units", { params: { path: { id: d.drawingId! } }, body: c }));
          return [d.drawingId!, (r.unitWarnings ?? []).filter((w) => w.code?.startsWith("CONFIRMED_"))] as const;
        }),
      );
      await queryClient.invalidateQueries({ queryKey: setKey(setId) });
      for (const d of drawings) queryClient.removeQueries({ queryKey: ["drawing-svg", d.drawingId] });
      const warnings = Object.fromEntries(results);
      if (!warned && results.some(([, w]) => w.length)) {
        setAfter(warnings);
        return;
      }
      onNext();
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      {drawings.map((d) => {
        const c = choiceOf(d);
        const details = set.data.drawings?.find((x) => x.id === d.drawingId);
        const doubts = (d.unitWarnings ?? []).filter((w) => UNIT_DOUBTS.has(w.code ?? ""));
        const others = (d.unitWarnings ?? []).filter((w) => !UNIT_DOUBTS.has(w.code ?? ""));
        const choose = (patch: Partial<Choice>) => {
          setChoices((all) => ({ ...all, [d.drawingId!]: { ...all[d.drawingId!], ...patch } }));
          setAfter((a) => ({ ...a, [d.drawingId!]: [] }));
        };
        return (
          <div key={d.drawingId} className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.2fr)] gap-6 rounded-xl border bg-card p-4 max-[1000px]:grid-cols-1">
            <div className="flex min-w-0 flex-col gap-3">
              <div className="flex items-center gap-2.5">
                <File className="size-4.5 shrink-0" />
                <b className="truncate">{d.fileName}</b>
                {c.unit ? <Badge tone="success">Listo</Badge> : <Badge tone="warning">Revisar la unidad</Badge>}
              </div>
              <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-[5px] text-[13px] [&_dt]:text-subtle">
                <dt>Versión del DXF</dt>
                <dd>
                  DXF {DXF_VERSIONS[d.dxfVersion ?? ""] ?? d.dxfVersion} · {d.entityCount} entidades
                </dd>
                <dt>El archivo declara</dt>
                <dd>
                  {d.declaredUnit ? UNITS[d.declaredUnit] ?? d.declaredUnit : "no declara unidad"} <span className="text-subtle">($INSUNITS)</span>
                </dd>
                <dt>Por los marcos de lámina</dt>
                <dd>{d.detectedUnit ? UNITS[d.detectedUnit] ?? d.detectedUnit : "no se pudo estimar"}</dd>
                <dt>Tamaño del dibujo</dt>
                <dd className="font-mono">
                  {n2(d.widthM)} × {n2(d.heightM)} m
                </dd>
                <dt>Escala de los rótulos</dt>
                <dd className="font-mono">{d.suggestedScale ?? "—"}</dd>
                <dt>Láminas encontradas</dt>
                <dd>{d.sheets?.length ?? 0}</dd>
              </dl>
              {(details?.earlierCopies ?? []).map((e) => (
                <Notice key={`${e.drawingSetVersion}-${e.fileName}`} tone="info" icon={Copy}>
                  Este archivo ya estaba en la versión {e.drawingSetVersion} del proyecto como «{e.fileName}». Se sube igual: el metrado de esta versión
                  conserva lo revisado.
                </Notice>
              ))}
              {doubts.map((w) => (
                <Notice key={w.code} icon={c.unit ? Check : TriangleAlert} tone={c.unit ? "info" : "warning"}>
                  <b>{w.code}</b> · {w.message}
                  {!choices[d.drawingId!]?.unit && w.suggestedUnit && (
                    <div className="mt-2 flex flex-wrap gap-1.5">
                      <Button size="sm" variant="outline" onClick={() => choose({ unit: w.suggestedUnit!, ...(w.suggestedScale ? { scale: w.suggestedScale } : {}) })}>
                        <Check />
                        Usar {UNITS[w.suggestedUnit] ?? w.suggestedUnit} (sugerido)
                      </Button>
                      {d.declaredUnit && d.declaredUnit !== w.suggestedUnit && (
                        <Button size="sm" variant="ghost" onClick={() => choose({ unit: d.declaredUnit! })}>
                          Mantener {UNITS[d.declaredUnit] ?? d.declaredUnit}
                        </Button>
                      )}
                    </div>
                  )}
                </Notice>
              ))}
              {others.map((w) => (
                <Notice key={w.code} icon={TriangleAlert}>
                  <b>{w.code}</b> · {w.message}
                  {w.suggestedScale && w.suggestedScale !== c.scale && (
                    <div className="mt-2">
                      <Button size="sm" variant="outline" onClick={() => choose({ scale: w.suggestedScale! })}>
                        <Check />
                        Usar {w.suggestedScale}
                      </Button>
                    </div>
                  )}
                </Notice>
              ))}
              <div className="grid grid-cols-2 gap-3">
                <label className="flex flex-col gap-1 text-xs text-subtle">
                  Unidad
                  <select className="h-8 rounded-md border bg-background px-2 text-[13px] text-foreground" value={c.unit ?? ""} onChange={(ev) => choose({ unit: ev.target.value })}>
                    {!c.unit && <option value="">Elegir…</option>}
                    {Object.entries(UNITS).map(([k, v]) => (
                      <option key={k} value={k}>
                        {v}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="flex flex-col gap-1 text-xs text-subtle">
                  Escala
                  <select className="h-8 rounded-md border bg-background px-2 text-[13px] text-foreground" value={c.scale} onChange={(ev) => choose({ scale: ev.target.value })}>
                    {[...new Set([...(c.scale ? [c.scale] : []), ...SCALES])].map((s) => (
                      <option key={s}>{s}</option>
                    ))}
                  </select>
                </label>
              </div>
              {(after[d.drawingId!] ?? []).map((w) => (
                <Notice key={w.code} tone="error" icon={OctagonAlert}>
                  <b>{w.code}</b> · {w.message}
                </Notice>
              ))}
            </div>
            <div className="min-w-0">
              <div className="mb-1.5 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">Vista previa</div>
              <div className="h-[240px] overflow-hidden rounded-lg border">
                <DrawingThumb drawingId={d.drawingId!} outline={sheetsFrame(d)} />
              </div>
              <div className="mt-1.5 text-[11.5px] text-subtle">
                {sheetsFrame(d) ? "Las láminas encontradas" : "Todo el espacio modelo"}. Con la unidad bien elegida, las cotas del plano se leen en metros.
              </div>
              <ThumbDrawings drawingIds={[d.drawingId!]} />
            </div>
          </div>
        );
      })}
      <WizardFooter
        reason={missing.length ? "Confirma la unidad del archivo con aviso" : warned ? "Revisa el aviso: si la unidad es correcta, sigue igual" : undefined}
        next={
          <Button disabled={missing.length > 0 || busy} onClick={() => void confirm()}>
            {busy && <LoaderCircle className="spinning" />}
            {warned ? "Seguir igual" : "Siguiente"}
            <ArrowRight />
          </Button>
        }
      />
    </>
  );
}

function sheetsFrame(d: Inspection): number[][] | undefined {
  const sheets = d.sheets ?? [];
  const coded = sheets.filter((s) => s.code);
  const points = (coded.length ? coded : sheets).flatMap((s) => s.outline ?? []);
  if (!points.length) return undefined;
  const xs = points.map((p) => p[0]), ys = points.map((p) => p[1]);
  const [x0, y0, x1, y1] = [Math.min(...xs), Math.min(...ys), Math.max(...xs), Math.max(...ys)];
  return [[x0, y0], [x1, y0], [x1, y1], [x0, y1]];
}
