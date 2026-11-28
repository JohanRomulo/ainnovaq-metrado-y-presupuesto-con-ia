"use client";

import { Check, ChevronRight, Ellipsis, PencilLine, Plus } from "lucide-react";
import { useTheme } from "next-themes";
import { Fragment, useEffect } from "react";

import { Badge } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuSeparator, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { classColor, className, DISCIPLINE_ORDER, DISCIPLINES } from "@/lib/classes";
import { n2, n4 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useLineContributions } from "../actions";
import { frameElements } from "../canvas-commands";
import { viewKind } from "../labels";
import { inPlan, isPending, missingMeasures } from "../rules";
import { useTakeoffStore } from "../store";
import { contributionText } from "../texts";
import type { TakeoffLine, Workspace } from "../types";
import { elementsMissingData } from "./missing-data-tab";
import { PendingLines } from "./pending-lines";

export function elementsOfClass(ws: Workspace, line: TakeoffLine): number {
  return ws.elements.filter((e) => e.elementClass === line.elementClass && inPlan(ws, e)).length;
}

export function SheetTab({ ws }: { ws: Workspace }) {
  const { resolvedTheme } = useTheme();
  const theme = resolvedTheme === "light" ? "light" : "dark";
  const { line, chooseLine, openLines, toggleOpenLine, selection, openCorrection } = useTakeoffStore();

  const touchedLine = selection.size === 1 ? ws.lines.find((l) => l.elementIds.includes([...selection][0]))?.key : undefined;
  const target = line ?? touchedLine;
  useEffect(() => {
    if (target) document.querySelector(`tr[data-line="${target}"]`)?.scrollIntoView({ block: "nearest", behavior: "smooth" });
  }, [target]);

  const setTab = useTakeoffStore((s) => s.setTab);
  const missing = elementsMissingData(ws).filter((id) => missingMeasures(ws.elementsById.get(id)!)).length;
  const corrected = ws.lines.filter((l) => l.corrected).length;
  return (
    <>
      {!ws.approved && (
        <div className="flex items-center gap-2 border-b px-3 py-1 text-[12px]">
          <span className="flex-1 text-subtle">
            {corrected ? `${corrected} ${corrected === 1 ? "partida corregida" : "partidas corregidas"} a mano · ` : ""}Las correcciones se miden, nunca se escribe el total
          </span>
          <Button size="xs" variant="outline" onClick={() => openCorrection("add", null)}>
            <Plus />
            Agregar partida
          </Button>
        </div>
      )}
      {missing > 0 && (
        <div className="flex items-center gap-2 border-b border-danger-border bg-danger-bg px-3 py-1.5 text-[12.5px]">
          <span className="flex-1">
            <b>
              Faltan datos en {missing} {missing === 1 ? "elemento" : "elementos"}
            </b>{" "}
            (altura o ancho): sus partidas cuentan 0 hasta completarlos.
          </span>
          <Button size="xs" variant="outline" onClick={() => setTab("missing")}>
            Completar
          </Button>
        </div>
      )}
    <table className="data-table">
      <thead>
        <tr>
          <th />
          <th>Código</th>
          <th>Partida</th>
          <th>Medida</th>
          <th className="num">Und</th>
          <th className="num">Cantidad</th>
          <th className="num">Desp.</th>
          <th className="num">Elementos</th>
          <th>Estado</th>
          <th className="w-8" />
        </tr>
      </thead>
      <tbody>
        <PendingLines ws={ws} />
        {DISCIPLINE_ORDER.map((discipline) => {
          const lines = ws.lines.filter((l) => l.discipline === discipline);
          if (!lines.length) return null;
          return (
            <Fragment key={discipline}>
              <tr className="group">
                <td colSpan={10}>
                  {DISCIPLINES[discipline]} <span className="text-subtle">· {lines.length} partidas</span>
                </td>
              </tr>
              {lines.map((l) => {
                const ofClass = elementsOfClass(ws, l);
                const incomplete = l.elementIds.some((id) => missingMeasures(ws.elementsById.get(id)!));
                const touched = l.elementIds.some((id) => selection.has(id));
                const open = openLines.has(l.key);
                return (
                  <Fragment key={l.key}>
                    <tr
                      data-line={l.key}
                      className={cn("row", line === l.key && "chosen", touched && "touched", l.removed && "text-subtle")}
                      onClick={() => {
                        if (line !== l.key) frameElements(ws, l.elementIds);
                        chooseLine(l.key);
                      }}
                    >
                      <td className="w-7">
                        <Button
                          variant="ghost"
                          size="icon-xs"
                          title="Ver sus elementos"
                          onClick={(ev) => {
                            ev.stopPropagation();
                            toggleOpenLine(l.key);
                          }}
                        >
                          <ChevronRight className={cn("text-subtle transition-transform", open && "rotate-90")} />
                        </Button>
                      </td>
                      <td className="w-[120px] font-mono text-subtle">{l.catalogCode}</td>
                      <td className={cn(l.removed && "line-through")}>
                        {l.workItemName}
                        {l.addedTakeoffLineId != null && (
                          <Badge tone="info" className="ml-1.5" title="Partida agregada por el arquitecto en este metrado">
                            agregada
                          </Badge>
                        )}
                        {proposedIn(ws, l) > 0 && (
                          <Badge tone="info" className="ml-1.5" title="Tipo propuesto por la IA (tipo de muro): confírmalo en el inspector">
                            {proposedIn(ws, l)} con tipo propuesto por la IA
                          </Badge>
                        )}
                      </td>
                      <td>
                        <span className="inline-flex items-center gap-1.5">
                          <i className="inline-block size-2 rounded-full" style={{ background: classColor(l.elementClass, theme) }} />
                          {l.measure} · {className(l.elementClass).toLowerCase()}
                        </span>
                      </td>
                      <td className="num font-mono">{l.unit}</td>
                      <td className="num font-mono whitespace-nowrap">
                        {l.removed ? (
                          <span title="Quitada en este metrado: no pasa al presupuesto">
                            <s>{n4(l.calculatedQuantity)}</s> → <b>0</b>
                          </span>
                        ) : l.corrected && Math.abs(l.calculatedQuantity - l.quantity) > 1e-6 ? (
                          <span title={`Calculado del plano: ${n4(l.calculatedQuantity)}; corregido: ${n4(l.quantity)}`}>
                            <span className="text-subtle">{n4(l.calculatedQuantity)} →</span> <b>{n4(l.quantity)}</b>{" "}
                            <PencilLine className="inline size-3.5 text-warning" />
                          </span>
                        ) : (
                          <b>{n4(l.quantity)}</b>
                        )}
                      </td>
                      <td className="num font-mono text-subtle">{l.wasteApplied ? `${n2(l.wasteApplied)} %` : "—"}</td>
                      <td className="num">
                        <Badge tone={l.elementIds.length >= ofClass ? undefined : "warning"} title="Elementos de esta partida frente a los de su clase en las plantas">
                          {l.elementIds.length}
                          {l.elementIds.length < ofClass ? ` de ${ofClass}` : ""}
                        </Badge>
                      </td>
                      <td className="w-[120px]">
                        {l.removed ? (
                          <Badge tone="warning">Quitada</Badge>
                        ) : incomplete ? (
                          <Badge tone="danger" title="Algunos de sus elementos tienen datos faltantes">
                            Incompleta
                          </Badge>
                        ) : (
                          <Badge tone="success">
                            <Check />
                            Lista
                          </Badge>
                        )}
                      </td>
                      <td className="w-8" onClick={(ev) => ev.stopPropagation()}>
                        {!ws.approved && (
                          <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                              <Button variant="ghost" size="icon-xs" title="Corregir esta partida" aria-label={`Corregir ${l.workItemName}`}>
                                <Ellipsis />
                              </Button>
                            </DropdownMenuTrigger>
                            <DropdownMenuContent align="end">
                              <DropdownMenuItem disabled={l.removed} onSelect={() => (openCorrection("correct", l.key), frameElements(ws, l.elementIds))}>
                                Corregir cantidad
                              </DropdownMenuItem>
                              {l.addedTakeoffLineId == null && (
                                <DropdownMenuItem
                                  onSelect={() => {
                                    openCorrection("change", l.key);
                                    frameElements(ws, l.elementIds);
                                  }}
                                >
                                  Cambiar partida
                                </DropdownMenuItem>
                              )}
                              <DropdownMenuItem onSelect={() => openCorrection(l.removed || l.addedTakeoffLineId != null ? "corrections" : "remove", l.key)}>
                                {l.removed ? "Restaurar partida" : l.addedTakeoffLineId != null ? "Quitar partida agregada" : "Quitar partida"}
                              </DropdownMenuItem>
                              <DropdownMenuSeparator />
                              <DropdownMenuItem onSelect={() => openCorrection("corrections", l.key)}>Ver correcciones y sustento</DropdownMenuItem>
                            </DropdownMenuContent>
                          </DropdownMenu>
                        )}
                      </td>
                    </tr>
                    {open && <LineElements ws={ws} line={l} />}
                  </Fragment>
                );
              })}
            </Fragment>
          );
        })}
      </tbody>
    </table>
    </>
  );
}

const SHOWN = 60;

function LineElements({ ws, line }: { ws: Workspace; line: TakeoffLine }) {
  const contributions = useLineContributions(ws, line);
  const { selection, select } = useTakeoffStore();
  const rule = ws.rules.get(line.takeoffRuleId);
  return (
    <>
      {line.elementIds.slice(0, SHOWN).map((id) => {
        const e = ws.elementsById.get(id);
        if (!e) return null;
        const c = contributions.data?.get(id);
        const result = rule && c ? contributionText(rule.formula, c, e) : null;
        const view = ws.views.get(e.viewId);
        return (
          <tr
            key={id}
            className={cn("row sub", selection.has(id) && "chosen")}
            onClick={() => {
              select([id], { fromPlan: false });
              frameElements(ws, [id]);
            }}
          >
            <td />
            <td className="font-mono text-subtle">#{id}</td>
            <td className="text-subtle">{view ? `${view.sheet.code ?? ""} · ${view.title ?? viewKind(view)}` : ""}</td>
            <td className="font-mono text-subtle">{result?.text ?? (contributions.isLoading ? "…" : "")}</td>
            <td />
            <td className="num font-mono">{c && !result?.missingHeight ? n4(c.quantity) : "—"}</td>
            <td />
            <td />
            <td>{result?.missingHeight ? <Badge tone="danger">falta altura</Badge> : isPending(e) ? <Badge tone="warning">revisar</Badge> : null}</td>
            <td />
          </tr>
        );
      })}
      {line.elementIds.length > SHOWN && (
        <tr className="sub">
          <td />
          <td colSpan={9} className="text-subtle">
            … y {line.elementIds.length - SHOWN} más (todos están resaltados en el plano)
          </td>
        </tr>
      )}
    </>
  );
}

function proposedIn(ws: Workspace, l: TakeoffLine): number {
  return l.elementIds.filter((id) => ws.elementsById.get(id)?.typeProposed).length;
}
