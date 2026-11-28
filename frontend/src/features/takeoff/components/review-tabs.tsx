"use client";

import { ArrowRight, ChevronLeft, ChevronRight, OctagonAlert, PartyPopper, ScanEye, Tag, TriangleAlert, X } from "lucide-react";
import { useRouter } from "next/navigation";
import { useTheme } from "next-themes";
import { useState } from "react";
import { toast } from "sonner";

import { Badge, type BadgeTone } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { CLASS_CHOICES, classColor, className } from "@/lib/classes";
import { n4 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";
import { useSession } from "@/lib/session";
import { cn } from "@/lib/utils";

import { useElementActions } from "../actions";
import { frameElements } from "../canvas-commands";
import { REVIEW_STATES, viewKind } from "../labels";
import { isSetAside, pendingQueue, type UnknownGroup, unknownGroups } from "../rules";
import { type Focus, useTakeoffStore } from "../store";
import { alertText } from "../texts";
import { heightLabel } from "./missing-data-tab";
import type { DetectedElement, Workspace } from "../types";

function useShow(ws: Workspace) {
  const setFocus = useTakeoffStore((s) => s.setFocus);
  const clearFocus = useTakeoffStore((s) => s.clearFocus);
  return (ids: number[], label: string, tone: Focus["tone"] = "info", key?: string) => {
    if (!ids.length) return;
    if (key && useTakeoffStore.getState().focus?.key === key) {
      clearFocus();
      return;
    }
    setFocus({ ids, label, tone, key });
    frameElements(ws, ids);
  };
}

function FocusSteps({ ws }: { ws: Workspace }) {
  const focus = useTakeoffStore((s) => s.focus);
  const stepFocus = useTakeoffStore((s) => s.stepFocus);
  if (!focus || focus.ids.length < 2) return null;
  const go = (delta: -1 | 0 | 1) => {
    stepFocus(delta);
    const after = useTakeoffStore.getState().focus;
    if (after) frameElements(ws, after.index == null ? after.ids : [after.ids[after.index]]);
  };
  const n = focus.ids.length;
  return (
    <span className="flex items-center gap-0.5" onClick={(ev) => ev.stopPropagation()}>
      <Button variant="ghost" size="icon-xs" title="Anterior" onClick={() => go(-1)}>
        <ChevronLeft />
      </Button>
      <span className="font-mono text-xs whitespace-nowrap">{focus.index == null ? `${n} elementos` : `${focus.index + 1} de ${n}`}</span>
      <Button variant="ghost" size="icon-xs" title="Siguiente" onClick={() => go(1)}>
        <ChevronRight />
      </Button>
      {focus.index != null && (
        <Button variant="ghost" size="xs" title="Ver todos los elementos de la fila" onClick={() => go(0)}>
          Todos
        </Button>
      )}
    </span>
  );
}

function useOn(key: string) {
  return useTakeoffStore((s) => s.focus?.key === key);
}

function ShowButton({ onClick, disabled, on }: { onClick: () => void; disabled?: boolean; on?: boolean }) {
  return (
    <Button
      variant={on ? "outline" : "ghost"}
      size="xs"
      disabled={disabled}
      title={on ? "Volver a ver todo el plano (Esc)" : undefined}
      onClick={(ev) => {
        ev.stopPropagation();
        onClick();
      }}
    >
      {on ? <X /> : <ScanEye />}
      {on ? "Salir" : "Ver en el plano"}
    </Button>
  );
}

function ClassDot({ code }: { code: string }) {
  const { resolvedTheme } = useTheme();
  return <i className="inline-block size-2 shrink-0 rounded-full" style={{ background: classColor(code, resolvedTheme === "light" ? "light" : "dark") }} />;
}

type AlertGo = "review" | "missing" | "sheet" | "rules" | "pending";

export type AlertItem = { key: string; error: boolean; title: string; hint: string; ids: number[]; go?: AlertGo; ruleId?: number };

const GO_LABELS: Record<AlertGo, string> = { review: "Ir a Clases", missing: "Ir a Datos faltantes", sheet: "Ir a la planilla", rules: "Abrir Reglas", pending: "Elegir la partida" };

const elementsOfRule = (ws: Workspace, ruleId: number | null) =>
  ruleId == null ? [] : [...new Set(ws.lines.filter((l) => l.takeoffRuleId === ruleId).flatMap((l) => l.elementIds))];

const capital = (text: string) => text.charAt(0).toUpperCase() + text.slice(1);

const alertCache = new WeakMap<Workspace, AlertItem[]>();

export function alertItems(ws: Workspace): AlertItem[] {
  const cached = alertCache.get(ws);
  if (cached) return cached;
  const result = buildAlertItems(ws);
  alertCache.set(ws, result);
  return result;
}

function buildAlertItems(ws: Workspace): AlertItem[] {
  const items = new Map<string, AlertItem>();
  const seen = new Map<string, Set<number>>();
  const add = (key: string, make: () => Omit<AlertItem, "key" | "ids">, ids: number[]) => {
    if (!items.has(key)) {
      items.set(key, { key, ...make(), ids: [] });
      seen.set(key, new Set());
    }
    const item = items.get(key)!;
    const known = seen.get(key)!;
    for (const id of ids)
      if (!known.has(id)) {
        known.add(id);
        item.ids.push(id);
      }
  };
  for (const a of ws.alerts) {
    const error = a.level === "ERROR";
    const e = a.elementId != null ? ws.elementsById.get(a.elementId) : undefined;
    const ids = e ? [e.id] : [];
    const cls = e ? className(e.elementClass).toLowerCase() : "";
    switch (a.code) {
      case "REVIEW_PENDING":
        break;
      case "UNKNOWN_NOT_CLASSIFIED":
        add(a.code, () => ({ error, title: "La IA no reconoce estos elementos", hint: "No se metran ni dejan aprobar. En Clases se les da una clase por grupo, una sola vez.", go: "review" }), ids);
        break;
      case "DOUBTFUL_NOT_REVIEWED":
        add(a.code, () => ({ error, title: "La IA duda de la clase", hint: "No dejan aprobar hasta confirmarlos o corregirlos en Clases (N salta al siguiente, C confirma).", go: "review" }), ids);
        break;
      case "MISSING_PARAMETER":
      case "MISSING_THICKNESS":
        add(
          `${a.code}:${e?.elementClass}`,
          () => ({
            error,
            title: `Falta ${a.code === "MISSING_PARAMETER" ? (e ? heightLabel(e.elementClass) : "la altura") : "el ancho"}${cls ? ` · ${cls}` : ""}`,
            hint: "Cuentan 0 en el metrado. Complétalo una sola vez por elemento en Datos faltantes.",
            go: "missing",
          }),
          ids,
        );
        break;
      case "MISSING_WORK_ITEM": {
        const pending = ws.pendingLines.find((p) => p.takeoffRuleId === a.takeoffRuleId);
        const rule = a.takeoffRuleId != null ? ws.rules.get(a.takeoffRuleId) : undefined;
        const measure = pending?.measure ?? rule?.measure;
        const of = pending?.elementClass ?? rule?.elementClass;
        add(
          `${a.code}:${a.takeoffRuleId}`,
          () => ({
            error,
            title: `Falta la partida${measure ? ` · ${measure}` : ""}${of ? ` de ${className(of).toLowerCase()}` : ""}`,
            hint: "Esta medida no tiene partida por defecto en el catálogo: elígela en su fila de la planilla, arriba de todo.",
            go: "pending",
            ruleId: a.takeoffRuleId ?? undefined,
          }),
          pending?.elementIds ?? elementsOfRule(ws, a.takeoffRuleId),
        );
        break;
      }
      case "OTHER_SPECIALTY":
        add(
          `${a.code}:${e?.elementClass}`,
          () => ({
            error,
            title: `De otra especialidad${cls ? ` · ${cls}` : ""}`,
            hint: "Una vista solo metra lo de su especialidad: esto se metra en las láminas de la suya. Si la clase está mal, corrígela en Clases.",
            go: "review",
          }),
          ids,
        );
        break;
      case "OTHER_SYSTEM":
        add(
          `${a.code}:${e?.elementClass}`,
          () => ({
            error,
            title: `En la planta de otro sistema${cls ? ` · ${cls}` : ""}`,
            hint: "Esta planta mide solo su sistema (alumbrado, tomacorrientes, agua, desagüe…): esto se metra en la planta del suyo. Si la planta lleva todo, ponle «Todos los sistemas» en el paso 3.",
          }),
          ids,
        );
        break;
      case "NO_TAKEOFF_RULE": {
        const code = a.message.match(/for (\w+);/)?.[1] ?? "";
        add(
          `${a.code}:${code}`,
          () => ({
            error,
            title: `Sin regla de metrado · ${code ? className(code).toLowerCase() : "una clase"}`,
            hint: "Se reconocen, pero el sistema aún no tiene medidas para esta clase: no suman al metrado.",
          }),
          ws.elements.filter((x) => x.elementClass === code && !isSetAside(x)).map((x) => x.id),
        );
        break;
      }
      case "OPENING_WITHOUT_WALL":
        add(
          `${a.code}:${e?.elementClass}`,
          () => ({ error, title: `${capital(cls || "vano")} que no toca ningún muro`, hint: "No se descuenta de ningún muro. Ajusta su forma o la del muro hasta que se toquen." }),
          ids,
        );
        break;
      default:
        add(
          `${a.code}:${a.message}`,
          () => ({ error, title: alertText(a, e), hint: "Regla normativa: revisa las medidas o la clase de los elementos señalados." }),
          ids.length ? ids : elementsOfRule(ws, a.takeoffRuleId),
        );
    }
  }
  return [...items.values()].sort((x, y) => Number(y.error) - Number(x.error) || y.ids.length - x.ids.length);
}

const checkCache = new WeakMap<Workspace, AlertItem[]>();

export function checkItems(ws: Workspace): AlertItem[] {
  const cached = checkCache.get(ws);
  if (cached) return cached;
  const result = alertItems(ws).filter((i) => i.go !== "review" && i.go !== "missing");
  checkCache.set(ws, result);
  return result;
}

function AlertRow({ ws, item }: { ws: Workspace; item: AlertItem }) {
  const show = useShow(ws);
  const setTab = useTakeoffStore((s) => s.setTab);
  const router = useRouter();
  const { isAdmin } = useSession();
  const key = `alert:${item.key}`;
  const on = useOn(key);
  const see = () => show(item.ids, item.title, item.error ? "danger" : "warning", key);
  const go = item.go === "rules" && !isAdmin ? undefined : item.go;
  return (
    <div
      className={cn("flex flex-wrap items-center gap-x-3 gap-y-1.5 rounded-[9px] border bg-card px-3 py-2", item.ids.length > 0 && "cursor-pointer hover:border-border-strong", on && "card-on")}
      onClick={see}
    >
      {item.error ? <OctagonAlert className="size-4 shrink-0 text-danger" /> : <TriangleAlert className="size-4 shrink-0 text-warning" />}
      <div className="min-w-[240px] flex-1">
        <b>{item.title}</b> {item.ids.length > 0 && <Badge tone={item.error ? "danger" : "warning"}>{item.ids.length}</Badge>}
        <div className="text-[12px] text-subtle">{item.hint}</div>
      </div>
      <div className="flex shrink-0 gap-1">
        {on && <FocusSteps ws={ws} />}
        <ShowButton onClick={see} disabled={!item.ids.length} on={on} />
        {go && (
          <Button
            variant="outline"
            size="xs"
            onClick={(ev) => {
              ev.stopPropagation();
              if (go === "rules") router.push("/reglas");
              else if (go === "pending") useTakeoffStore.getState().showPending(item.ruleId ?? null);
              else setTab(go);
            }}
          >
            {GO_LABELS[go]}
            <ArrowRight />
          </Button>
        )}
      </div>
    </div>
  );
}

export function AlertsTab({ ws }: { ws: Workspace }) {
  const items = checkItems(ws);
  const errors = items.filter((i) => i.error);
  const warnings = items.filter((i) => !i.error);
  const [openWarnings, setOpenWarnings] = useState(errors.length === 0);
  const toConfirm = ws.alerts.filter((a) => a.code === "REVIEW_PENDING").length;
  const setTab = useTakeoffStore((s) => s.setTab);
  if (!items.length) {
    return (
      <div className="p-10 text-center text-subtle">
        <PartyPopper className="mx-auto" />
        <p className="mt-2">Sin comprobaciones que resolver: las medidas pasan las reglas del RNE y de la Norma.</p>
      </div>
    );
  }
  return (
    <div className="grid gap-3 p-2.5">
      {errors.length > 0 && (
        <section className="grid gap-1.5">
          <h3 className="text-[12.5px] font-semibold text-danger">Impiden aprobar · {errors.length}</h3>
          {errors.map((i) => (
            <AlertRow key={i.key} ws={ws} item={i} />
          ))}
        </section>
      )}
      {warnings.length > 0 && (
        <section className="grid gap-1.5">
          <button className="flex items-center gap-1.5 text-left text-[12.5px] font-semibold text-warning" onClick={() => setOpenWarnings(!openWarnings)}>
            <ChevronRight className={cn("size-4 transition-transform", openWarnings && "rotate-90")} />
            Avisos · {warnings.length} <span className="font-normal text-subtle">no impiden aprobar, pero conviene mirarlos</span>
          </button>
          {openWarnings && warnings.map((i) => <AlertRow key={i.key} ws={ws} item={i} />)}
        </section>
      )}
      {toConfirm > 0 && (
        <p className="text-[12px] text-subtle">
          Además, {toConfirm} {toConfirm === 1 ? "elemento tiene" : "elementos tienen"} la clase por confirmar: no impiden aprobar y se ven en{" "}
          <button className="underline" onClick={() => setTab("review")}>
            Clases
          </button>
          .
        </p>
      )}
    </div>
  );
}

function UnknownGroupRow({ ws, group }: { ws: Workspace; group: UnknownGroup }) {
  const show = useShow(ws);
  const actions = useElementActions(ws);
  const { isAdmin } = useSession();
  const [chosen, setChosen] = useState(group.guess ?? "");
  const block = group.key.startsWith("BLOCK:") ? group.key.slice(6) : null;
  const layer = !block && !group.key.startsWith("SYMBOL:") ? (group.key.split(":").slice(2).join(":") || null) : null;
  const [keep, setKeep] = useState(!!block);
  const ids = group.elements.map((e) => e.id);
  const groupLayer = group.elements[0]?.sourceLayer ?? null;
  const sameLayer = groupLayer == null ? [] : ws.elements.filter((e) => e.elementClass === "UNKNOWN" && e.sourceLayer === groupLayer).map((e) => e.id);
  const name = async () => {
    if (!chosen) return;
    const done = await actions.correct(ids, chosen);
    if (done === null || !keep || !isAdmin || !(block || layer)) return;
    try {
      await unwrap(api.POST("/api/catalog/layer-block-mappings", { body: { name: (block ?? layer)!, elementType: chosen, appliesTo: block ? "BLOCK" : "LAYER" } }));
      toast.success(`Guardado como equivalencia: ${block ? "el bloque" : "la capa"} se reconocerá como ${className(chosen).toLowerCase()} en los otros proyectos`);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };
  const key = `unknown:${group.key}`;
  const on = useOn(key);
  const leave = () => on && useTakeoffStore.getState().clearFocus();
  const see = () => show(ids, `No reconocido · ${group.label}`, "danger", key);
  return (
    <div className={cn("flex cursor-pointer flex-wrap items-center gap-2 rounded-[9px] border bg-card px-2.5 py-2 hover:border-border-strong", on && "card-on")} onClick={see}>
      <ClassDot code="UNKNOWN" />
      <div className="min-w-[180px] flex-1">
        <b>{group.label}</b> <Badge tone="danger">{group.elements.length}</Badge>
        <div className="text-[11.5px] text-subtle">{group.guess ? `La IA cree que es ${className(group.guess).toLowerCase()}, pero no está segura` : "La IA no sabe qué es"}</div>
      </div>
      {!ws.approved && (
        <div className="flex flex-wrap items-center gap-2" onClick={(ev) => ev.stopPropagation()}>
          <select className="h-[26px] rounded-sm border bg-panel px-2 text-[12.5px]" value={chosen} onChange={(ev) => setChosen(ev.target.value)}>
            <option value="">Elegir la clase…</option>
            {CLASS_CHOICES.map((code) => (
              <option key={code} value={code}>
                {className(code)}
              </option>
            ))}
          </select>
          {isAdmin && (block || layer) && (
            <label className="flex items-center gap-1 text-[11.5px] text-subtle" title="Se guarda en las equivalencias de capas y bloques (Configuración)">
              <input type="checkbox" checked={keep} onChange={(ev) => setKeep(ev.target.checked)} />
              Recordar {block ? "el bloque" : "la capa"}
            </label>
          )}
          <Button
            variant={chosen ? "default" : "outline"}
            size="xs"
            disabled={!chosen}
            title={chosen ? "Se aplica al presionar: hasta entonces nada cambia" : "Elige primero la clase"}
            onClick={() => {
              leave();
              void name();
            }}
          >
            <Tag />
            Nombrar {group.elements.length > 1 ? `los ${group.elements.length}` : ""}
            {chosen ? ` como ${className(chosen).toLowerCase()}` : ""}
          </Button>
          <Button variant="ghost" size="xs" title="No se metran: pasan a «Apartado por la IA» y se pueden devolver" onClick={() => { leave(); void actions.exclude(ids); }}>
            Apartar {group.elements.length > 1 ? `los ${group.elements.length}` : ""}
          </Button>
          {sameLayer.length > group.elements.length && (
            <Button variant="ghost" size="xs" title={`Todos los no reconocidos de la capa ${groupLayer}`} onClick={() => { leave(); void actions.exclude(sameLayer); }}>
              Apartar la capa ({sameLayer.length})
            </Button>
          )}
        </div>
      )}
      {on && <FocusSteps ws={ws} />}
      <ShowButton onClick={see} on={on} />
    </div>
  );
}

const GROUPS_PAGE = 30;

export function ReviewTab({ ws }: { ws: Workspace }) {
  const show = useShow(ws);
  const selection = useTakeoffStore((s) => s.selection);
  const queue = pendingQueue(ws).filter((e) => e.elementClass !== "UNKNOWN");
  const unknown = unknownGroups(ws);
  const [shown, setShown] = useState(GROUPS_PAGE);
  if (!queue.length && !unknown.length) {
    return (
      <div className="p-10 text-center text-subtle">
        <PartyPopper className="mx-auto" />
        <p className="mt-2">Todas las clases están resueltas.</p>
      </div>
    );
  }
  return (
    <div className="grid gap-2 p-2.5">
      {unknown.length > 0 && (
        <section className="grid gap-1.5">
          <p className="text-[12.5px] text-subtle">
            <b className="text-foreground">No reconocidos</b> · la IA no sabe qué son: no se metran ni dejan aprobar hasta que tengan una clase. Los parecidos van juntos: nombra el grupo una sola vez.
          </p>
          {unknown.slice(0, shown).map((g) => (
            <UnknownGroupRow key={g.key} ws={ws} group={g} />
          ))}
          {unknown.length > shown && (
            <Button variant="ghost" size="sm" onClick={() => setShown((n) => n + GROUPS_PAGE)}>
              Ver {Math.min(GROUPS_PAGE, unknown.length - shown)} grupos más (quedan {unknown.length - shown})
            </Button>
          )}
        </section>
      )}
      {queue.length > 0 && <ReviewQueue ws={ws} queue={queue} show={show} selection={selection} />}
    </div>
  );
}

const QUEUE_PAGE = 120;

function ReviewQueue({ ws, queue, show, selection }: { ws: Workspace; queue: DetectedElement[]; show: ReturnType<typeof useShow>; selection: Set<number> }) {
  const [shown, setShown] = useState(QUEUE_PAGE);
  const focusKey = useTakeoffStore((s) => s.focus?.key);
  return (
    <div className="grid grid-cols-[repeat(auto-fill,minmax(260px,1fr))] gap-1.5">
      {queue.length > shown && (
        <p className="col-span-full text-[12px] text-subtle">
          Se muestran {shown} de {queue.length}; con <b>N</b> en el plano se recorren todos.{" "}
          <button className="underline" onClick={() => setShown((n) => n + QUEUE_PAGE)}>
            Ver {Math.min(QUEUE_PAGE, queue.length - shown)} más
          </button>
        </p>
      )}
      {queue.slice(0, shown).map((e) => {
        const view = ws.views.get(e.viewId);
        const other = e.alternatives[0];
        return (
          <button
            key={e.id}
            onClick={() => show([e.id], `${REVIEW_STATES[e.reviewStatus].name} · ${className(e.elementClass).toLowerCase()}`, "warning", `queue:${e.id}`)}
            className={cn(
              "flex items-center gap-2.5 rounded-[9px] border bg-card px-2.5 py-[9px] text-left hover:border-border-strong",
              selection.has(e.id) && "border-info bg-info-bg",
              focusKey === `queue:${e.id}` && "card-on",
            )}
          >
            <ClassDot code={e.elementClass} />
            <div className="min-w-0 flex-1">
              <b>{className(e.elementClass)}</b> <Badge tone={REVIEW_STATES[e.reviewStatus].tone}>{REVIEW_STATES[e.reviewStatus].name}</Badge>
              <div className="truncate text-[11.5px] text-subtle">
                {view ? `${view.sheet.code ?? ""} · ${view.title ?? viewKind(view)}` : ""} · {Math.round(e.confidence * 100)} %
              </div>
            </div>
            {other && <span className="text-[11.5px] whitespace-nowrap text-subtle">o {className(other.elementClass)}</span>}
          </button>
        );
      })}
    </div>
  );
}

export function setAsideGroups(ws: Workspace): { reason: string; seenAs: string[]; elements: DetectedElement[] }[] {
  const groups = new Map<string, DetectedElement[]>();
  for (const e of ws.elements.filter((x) => isSetAside(x) && x.warning)) {
    const reason = e.warning!.replace(/\(la IA lo vio como \w+\)/, "").replace(/«[^»]*»/, "").trim();
    const list = groups.get(reason);
    if (list) list.push(e);
    else groups.set(reason, [e]);
  }
  return [...groups].map(([reason, elements]) => ({
    reason,
    elements,
    seenAs: [...new Set(elements.map((e) => e.warning!.match(/como (\w+)\)/)?.[1]).filter((c): c is string => !!c))],
  }));
}

export function SetAsideTab({ ws }: { ws: Workspace }) {
  const show = useShow(ws);
  const setShowSetAside = useTakeoffStore((s) => s.setShowSetAside);
  const focusKey = useTakeoffStore((s) => s.focus?.key);
  const groups = setAsideGroups(ws);
  if (!groups.length) return <p className="p-8 text-center text-subtle">La IA no apartó nada con motivo en este juego de planos.</p>;
  return (
    <table className="data-table">
      <thead>
        <tr>
          <th>Motivo</th>
          <th>La IA lo vio como</th>
          <th className="num">Elementos</th>
          <th />
        </tr>
      </thead>
      <tbody>
        {groups.map((g) => {
          const key = `aside:${g.reason}`;
          const view = () => {
            setShowSetAside(true);
            show(g.elements.map((e) => e.id), `Apartado · ${g.reason}`, "info", key);
          };
          return (
            <tr key={g.reason} className={cn("row", focusKey === key && "on")} onClick={view}>
              <td>{g.reason}</td>
              <td>
                <span className="flex flex-wrap gap-1">
                  {g.seenAs.map((c) => (
                    <Badge key={c}>
                      <ClassDot code={c} />
                      {className(c)}
                    </Badge>
                  ))}
                </span>
              </td>
              <td className="num font-mono">{g.elements.length}</td>
              <td className="w-[160px]">
                <ShowButton onClick={view} on={focusKey === key} />
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}

const CHANGES: Record<string, { name: string; tone: BadgeTone }> = {
  NEW: { name: "Nuevo", tone: "success" },
  MODIFIED: { name: "Modificado", tone: "warning" },
  REMOVED: { name: "Quitado", tone: "danger" },
};

export function ChangesTab({ ws }: { ws: Workspace }) {
  const show = useShow(ws);
  const focusKey = useTakeoffStore((s) => s.focus?.key);
  const c = ws.changes;
  if (!c?.previousDrawingSetId) return <p className="p-8 text-center text-subtle">Esta versión no tiene una anterior.</p>;
  const lines = c.lines.filter((l) => Math.abs(l.difference) > 1e-6);
  return (
    <>
      {c.partial && (
        <div className="px-3 pt-2.5">
          <Notice tone="warning">
            Comparación parcial: una de las dos versiones se procesó solo en las vistas que se mantuvieron. Lo que está fuera de ellas puede aparecer como quitado o nuevo sin haber cambiado.
          </Notice>
        </div>
      )}
      <div className="flex flex-wrap items-center gap-2 px-3 py-2.5">
        <Badge>{c.unchanged} sin cambios</Badge>
        <Badge tone="warning">{c.modified} modificados</Badge>
        <Badge tone="success">{c.added} nuevos</Badge>
        <Badge tone="danger">{c.removed} quitados</Badge>
        <span className="ml-2 text-xs text-subtle">Las correcciones y alturas de la v{c.previousVersion} pasaron a los elementos sin cambios; lo modificado vuelve a revisión.</span>
      </div>
      <table className="data-table">
        <thead>
          <tr>
            <th>Cambio</th>
            <th>Elemento</th>
            <th>Capa</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {c.elements.map((x) => {
            const here = x.change !== "REMOVED" && ws.elementsById.has(x.id);
            const key = `change:${x.change}:${x.id}`;
            const see = () => here && show([x.id], `${CHANGES[x.change].name} · ${className(x.elementClass).toLowerCase()}`, "info", key);
            return (
              <tr key={`${x.change}:${x.id}`} className={cn("row", focusKey === key && "on")} onClick={see}>
                <td className="w-[120px]">
                  <Badge tone={CHANGES[x.change].tone}>{CHANGES[x.change].name}</Badge>
                </td>
                <td>
                  {className(x.elementClass)} <span className="font-mono text-subtle">#{x.id}</span>
                </td>
                <td className="text-subtle">{x.sourceLayer ?? ""}</td>
                <td className="w-[160px]">{here && <ShowButton onClick={see} on={focusKey === key} />}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
      {lines.length > 0 && (
        <table className="data-table mt-2">
          <thead>
            <tr>
              <th>Partida</th>
              <th className="num">v{c.previousVersion}</th>
              <th className="num">v{ws.version}</th>
              <th className="num">Diferencia</th>
            </tr>
          </thead>
          <tbody>
            {lines.map((l) => (
              <tr key={`${l.takeoffRuleId}:${l.workItemName}`}>
                <td>{l.workItemName}</td>
                <td className="num font-mono">{n4(l.previousQuantity)}</td>
                <td className="num font-mono">{n4(l.currentQuantity)}</td>
                <td className={cn("num font-mono", l.difference > 0 ? "text-success" : "text-danger")}>
                  {l.difference > 0 ? "+" : ""}
                  {n4(l.difference)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  );
}
