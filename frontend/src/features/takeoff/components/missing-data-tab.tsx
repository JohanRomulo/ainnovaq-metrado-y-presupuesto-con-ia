"use client";

import { Check, ChevronRight, ScanEye, X } from "lucide-react";
import { useTheme } from "next-themes";
import { Fragment, useState } from "react";

import { Badge } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { classColor, className } from "@/lib/classes";
import { n2 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useElementActions } from "../actions";
import { frameElements } from "../canvas-commands";
import { viewKind } from "../labels";
import { isSetAside, needsHeight, typesOf } from "../rules";
import { useTakeoffStore } from "../store";
import type { MissingData, View, Workspace } from "../types";
import { HeightSketch, heightMeaning } from "./height-sketch";
import { parseMetres } from "./inspector";

export function heightLabel(elementClass: string): string {
  if (["BEAM", "FOUNDATION_BEAM", "FOOTING", "STRIP_FOUNDATION", "PLINTH"].includes(elementClass)) return "peralte";
  if (["DOOR", "WINDOW"].includes(elementClass)) return "alto";
  if (elementClass === "SLAB") return "espesor";
  return "altura";
}

const FIELD_LABEL = (field: MissingData, elementClass: string) =>
  field === "HEIGHT" ? heightLabel(elementClass) : field === "THICKNESS" ? "ancho (dibujado como línea)" : "tipo propuesto por la IA";

export type MissingGroup = { key: string; view: View | undefined; viewId: number; elementClass: string; field: MissingData; ids: number[]; current?: number };

function viewOrder(ws: Workspace): Map<number, number> {
  const order = new Map<number, number>();
  ws.drawings.forEach((d) => d.sheets.forEach((s) => s.views.forEach((v) => order.set(v.id, order.size))));
  return order;
}

export function missingGroups(ws: Workspace): MissingGroup[] {
  const order = viewOrder(ws);
  const groups = new Map<string, MissingGroup>();
  for (const e of ws.elements) {
    if (isSetAside(e)) continue;
    for (const field of e.missingData) {
      const key = `${e.viewId}:${e.elementClass}:${field}`;
      if (!groups.has(key)) groups.set(key, { key, view: ws.views.get(e.viewId), viewId: e.viewId, elementClass: e.elementClass, field, ids: [] });
      groups.get(key)!.ids.push(e.id);
    }
  }
  const fieldOrder: MissingData[] = ["TYPE", "HEIGHT", "THICKNESS"];
  return [...groups.values()].sort(
    (a, b) =>
      (order.get(a.viewId) ?? 1e9) - (order.get(b.viewId) ?? 1e9) ||
      className(a.elementClass).localeCompare(className(b.elementClass), "es") ||
      fieldOrder.indexOf(a.field) - fieldOrder.indexOf(b.field),
  );
}

export function heightGroups(ws: Workspace): MissingGroup[] {
  const order = viewOrder(ws);
  const groups = new Map<string, MissingGroup>();
  for (const e of ws.elements) {
    if (isSetAside(e) || e.height == null || e.missingData.includes("HEIGHT") || !needsHeight(ws, e)) continue;
    const value = Math.round(e.height * 1000) / 1000;
    const key = `set:${e.viewId}:${e.elementClass}:${value}`;
    if (!groups.has(key)) groups.set(key, { key, view: ws.views.get(e.viewId), viewId: e.viewId, elementClass: e.elementClass, field: "HEIGHT", ids: [], current: value });
    groups.get(key)!.ids.push(e.id);
  }
  return [...groups.values()].sort(
    (a, b) =>
      (order.get(a.viewId) ?? 1e9) - (order.get(b.viewId) ?? 1e9) ||
      className(a.elementClass).localeCompare(className(b.elementClass), "es") ||
      (a.current ?? 0) - (b.current ?? 0),
  );
}

export function elementsMissingData(ws: Workspace): number[] {
  return ws.elements.filter((e) => !isSetAside(e) && e.missingData.length > 0).map((e) => e.id);
}

const viewName = (v: View | undefined) => (v ? `${v.sheet.code ?? ""} · ${v.title ?? viewKind(v)}` : "Sin vista");

function GroupRows({ ws, groups }: { ws: Workspace; groups: MissingGroup[] }) {
  return groups.map((g, i) => (
    <Fragment key={g.key}>
      {(i === 0 || g.viewId !== groups[i - 1].viewId) && (
        <tr className="group">
          <td colSpan={6}>{viewName(g.view)}</td>
        </tr>
      )}
      <GroupRow ws={ws} g={g} />
    </Fragment>
  ));
}

export function MissingDataTab({ ws }: { ws: Workspace }) {
  const groups = missingGroups(ws);
  const given = heightGroups(ws);
  const [showGiven, setShowGiven] = useState(groups.length === 0);
  return (
    <table className="data-table">
      <thead>
        <tr>
          <th>Clase</th>
          <th>Falta</th>
          <th className="num">Elementos</th>
          <th>Valor</th>
          <th>Sugerido</th>
          <th />
        </tr>
      </thead>
      <tbody>
        {groups.length ? (
          <GroupRows ws={ws} groups={groups} />
        ) : (
          <tr>
            <td colSpan={6} className="px-4 py-4 text-center text-subtle">
              No falta ningún dato: cada elemento tiene lo que necesitan sus medidas.
            </td>
          </tr>
        )}
        {given.length > 0 && (
          <>
            <tr className="row cursor-pointer" data-given-toggle onClick={() => setShowGiven(!showGiven)}>
              <td colSpan={6} className="font-semibold">
                <span className="inline-flex items-center gap-1.5">
                  <ChevronRight className={cn("size-4 text-subtle transition-transform", showGiven && "rotate-90")} />
                  Alturas ya puestas
                  <span className="font-normal text-subtle">
                    · {given.length} {given.length === 1 ? "grupo" : "grupos"} por valor: tócalos para ver cuáles son y cámbialas a todos o a los que elijas
                  </span>
                </span>
              </td>
            </tr>
            {showGiven && <GroupRows ws={ws} groups={given} />}
          </>
        )}
      </tbody>
    </table>
  );
}

function GroupRow({ ws, g }: { ws: Workspace; g: MissingGroup }) {
  const { resolvedTheme } = useTheme();
  const actions = useElementActions(ws);
  const { selection, setFocus, clearFocus, setMissingDraft, select } = useTakeoffStore();
  const draft = useTakeoffStore((s) => s.missingDrafts.get(g.key));
  const active = useTakeoffStore((s) => s.focus?.key === g.key);
  const given = g.current != null;
  const suggestion =
    g.field === "TYPE" || given ? undefined : ws.heights.find((h) => h.viewId === g.viewId && h.elementClass === g.elementClass && (g.field === "HEIGHT" ? h.height : h.thickness) != null);
  const suggested = suggestion ? (g.field === "HEIGHT" ? suggestion.height : suggestion.thickness) : null;
  const value = draft ?? (suggested != null ? n2(suggested).replace(",", ".") : "");
  const setValue = (text: string) => setMissingDraft(g.key, text);
  const chosen = active ? g.ids.filter((id) => selection.has(id)) : [];
  const targets = chosen.length ? chosen : g.ids;
  const types = typesOf(ws, g.elementClass);
  const readOnly = ws.approved;
  const label = FIELD_LABEL(g.field, g.elementClass);

  const show = () => {
    if (active) {
      clearFocus();
      return;
    }
    setFocus({
      key: g.key,
      pick: true,
      label: given ? `${className(g.elementClass)} · ${label} ${n2(g.current)} m` : `${className(g.elementClass)} · falta ${label}`,
      tone: g.field === "TYPE" || given ? "info" : g.field === "HEIGHT" ? "danger" : "warning",
      ids: g.ids,
    });
    frameElements(ws, g.ids);
  };
  const afterPut = (done: unknown) => {
    if (!done) return;
    setMissingDraft(g.key, "");
    const focus = useTakeoffStore.getState().focus;
    if (!active || !focus) return;
    const rest = g.ids.filter((id) => !targets.includes(id));
    if (rest.length && !given) setFocus({ ...focus, ids: rest });
    else clearFocus();
  };
  const put = async () => {
    const metres = parseMetres(value);
    if (metres == null || metres <= 0) return;
    afterPut(await actions.setParameters(targets, g.field === "HEIGHT" ? metres : null, g.field === "THICKNESS" ? metres : null));
  };
  const who = chosen.length ? `${chosen.length} ${chosen.length === 1 ? "elegido" : "elegidos"}` : `los ${g.ids.length}`;

  return (
    <tr className={cn("row", active && "on")} data-group={g.key} onClick={show}>
      <td>
        <span className="inline-flex items-center gap-1.5">
          <i className="inline-block size-2 shrink-0 rounded-full" style={{ background: classColor(g.elementClass, resolvedTheme === "light" ? "light" : "dark") }} />
          {className(g.elementClass)}
        </span>
      </td>
      <td>
        <span className="inline-flex items-center gap-2" title={g.field === "HEIGHT" ? heightMeaning(g.elementClass) : undefined}>
          {g.field === "HEIGHT" && <HeightSketch elementClass={g.elementClass} />}
          {given ? (
            <Badge tone="success">
              {label} {n2(g.current)} m
            </Badge>
          ) : (
            <Badge tone={g.field === "TYPE" ? "warning" : "danger"}>{label}</Badge>
          )}
        </span>
      </td>
      <td className="num font-mono">{chosen.length ? `${chosen.length} de ${g.ids.length}` : g.ids.length}</td>
      <td className="w-[300px]" onClick={(ev) => ev.stopPropagation()}>
        {readOnly ? null : g.field === "TYPE" ? (
          <div className="flex items-center gap-1.5">
            <select
              aria-label={`Tipo de ${className(g.elementClass).toLowerCase()}`}
              className="h-[26px] min-w-0 flex-1 rounded-sm border bg-panel px-2 text-[12.5px] text-foreground"
              value=""
              disabled={actions.busy}
              onChange={async (ev) => {
                const t = ws.elementTypes.get(Number(ev.target.value));
                if (t) afterPut(await actions.chooseType(targets, t.id, t.name));
              }}
            >
              <option value="">Otro tipo…</option>
              {types.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.name}
                </option>
              ))}
            </select>
            <Button size="xs" variant="outline" disabled={actions.busy} onClick={async () => afterPut(await actions.confirmTypes(targets))}>
              <Check />
              Confirmar {targets.length}
            </Button>
          </div>
        ) : (
          <div className="flex items-center gap-1.5">
            <Input
              aria-label={`${label} en metros`}
              className="h-[26px] w-[80px] text-right font-mono"
              value={value}
              placeholder={given ? n2(g.current) : "m"}
              inputMode="decimal"
              onFocus={() => !active && show()}
              onChange={(ev) => setValue(ev.target.value)}
              onKeyDown={(ev) => ev.key === "Enter" && void put()}
            />
            <Button
              size="xs"
              variant="outline"
              disabled={actions.busy || !(parseMetres(value) ?? 0)}
              title={chosen.length ? "Solo a los elegidos en el plano; el resto queda para otro valor" : "A todo el grupo: elige en el plano para poner solo a algunos"}
              onClick={() => void put()}
            >
              {given ? "Cambiar" : "Poner"} a {who}
            </Button>
          </div>
        )}
      </td>
      <td className="text-xs text-subtle">
        {g.field === "TYPE"
          ? "Se usa así hasta confirmarlo; el motivo, en el inspector"
          : active
            ? chosen.length
              ? given
                ? "Se cambia solo a los elegidos"
                : "Se pone solo a los elegidos; el resto sigue aquí"
              : "Elige en el plano los que llevan este valor"
            : given
              ? "Toca para verlos en el plano"
              : suggestion
                ? `${n2(suggested)} m · ${suggestion.source}`
                : "—"}
      </td>
      <td className={active ? "w-[200px]" : "w-[40px]"} onClick={(ev) => ev.stopPropagation()}>
        {active ? (
          <span className="flex items-center justify-end gap-0.5">
            <Button variant="ghost" size="xs" onClick={() => select(g.ids, { fromPlan: false })}>
              Todos
            </Button>
            <Button variant="ghost" size="xs" disabled={!chosen.length} onClick={() => select([], { fromPlan: false })}>
              Ninguno
            </Button>
            <Button variant="outline" size="xs" title="Volver a ver todo el plano (Esc)" onClick={() => clearFocus()}>
              <X />
              Salir
            </Button>
          </span>
        ) : (
          <Button variant="ghost" size="icon-xs" title="Ver en el plano y elegir" onClick={show}>
            <ScanEye />
          </Button>
        )}
      </td>
    </tr>
  );
}
