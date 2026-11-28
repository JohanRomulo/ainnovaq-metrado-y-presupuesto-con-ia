"use client";

import { BetweenHorizontalStart, Building, Check, Eye, EyeOff, File, LayoutGrid, Maximize, ScanSearch, Table, type LucideIcon } from "lucide-react";
import { useTheme } from "next-themes";
import { useEffect, useRef } from "react";

import { Badge } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { classColor, className, DISCIPLINE_ORDER, DISCIPLINES, ELEMENT_CLASSES } from "@/lib/classes";
import { cn } from "@/lib/utils";

import { useCanvasCommands } from "../canvas-commands";
import { box } from "../geometry";
import { isPlan, REVIEW_STATES, viewKind } from "../labels";
import { floorRangeName } from "@/lib/floors";

import { isPending, isSetAside } from "../rules";
import { useTakeoffStore } from "../store";
import type { ReviewStatus, ViewRole, Workspace } from "../types";

const VIEW_ICONS: Partial<Record<ViewRole, LucideIcon>> = { SECTION: BetweenHorizontalStart, DETAIL: ScanSearch, ELEVATION: Building, SCHEDULE_LEGEND: Table, OTHER: Table };
const STATE_DOTS: Record<ReviewStatus, string> = { OK: "#22c55e", REVIEW: "#f59e0b", DOUBTFUL: "#ef4444", UNKNOWN: "#a855f7" };

function Dot({ color, className: extra }: { color: string; className?: string }) {
  return <i className={cn("inline-block size-2 shrink-0 rounded-full", extra)} style={{ background: color }} />;
}

export function LeftPanel({ ws, drawingId }: { ws: Workspace; drawingId: number }) {
  const { resolvedTheme } = useTheme();
  const theme = resolvedTheme === "light" ? "light" : "dark";
  const {
    view,
    setView,
    setDrawing,
    hiddenClasses,
    toggleClass,
    showAllClasses,
    hideAllClasses,
    hideEverything,
    showEverything,
    states,
    toggleState,
    showSetAside,
    setShowSetAside,
    search,
  } = useTakeoffStore();
  const requestFrame = useCanvasCommands((s) => s.requestFrame);

  const counts = new Map<string, number>();
  const pending = new Map<string, number>();
  for (const e of ws.elements) {
    if (isSetAside(e)) continue;
    counts.set(e.elementClass, (counts.get(e.elementClass) ?? 0) + 1);
    if (isPending(e)) pending.set(e.elementClass, (pending.get(e.elementClass) ?? 0) + 1);
  }
  const setAside = ws.elements.filter(isSetAside).length;
  const stateCounts = new Map<ReviewStatus, number>();
  for (const e of ws.elements) if (!isSetAside(e)) stateCounts.set(e.reviewStatus, (stateCounts.get(e.reviewStatus) ?? 0) + 1);
  const bySpecialty = Object.keys(ELEMENT_CLASSES).filter((code) => counts.get(code) && ELEMENT_CLASSES[code as keyof typeof ELEMENT_CLASSES].discipline);
  const withoutSpecialty = [...counts.keys()].filter((code) => !bySpecialty.includes(code));
  const present = [...bySpecialty, ...withoutSpecialty];
  const shownClasses = present.filter((code) => !hiddenClasses.has(code)).length;
  const everything = shownClasses === present.length && states.size === Object.keys(REVIEW_STATES).length && !search;
  const nothing = shownClasses === 0 && (!showSetAside || setAside === 0);
  const several = ws.drawings.length > 1;

  return (
    <div className="flex h-full min-h-0 flex-col bg-panel">
      <div className="flex h-[38px] shrink-0 items-center gap-2 border-b pr-2.5 pl-3">
        <span className="flex-1 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">Láminas y vistas</span>
        <Button
          variant="ghost"
          size="icon-sm"
          title="Ver todo el plano"
          onClick={() => {
            setView(null);
            requestFrame(null, { margin: 0.02 });
          }}
        >
          <Maximize />
        </Button>
      </div>
      <div className="min-h-0 flex-1 overflow-y-auto">
        <div className="px-1.5 pt-0.5 pb-2">
          {ws.drawings.map((d) => (
            <div key={d.id}>
              {several && (
                <button
                  className={cn("mt-1 w-full truncate rounded-sm px-1.5 py-1 text-left text-xs text-subtle hover:bg-elevated", d.id === drawingId && "text-foreground")}
                  onClick={() => setDrawing(d.id)}
                  title={d.fileName}
                >
                  {d.fileName}
                </button>
              )}
              {d.id === drawingId &&
                d.sheets.map((sheet) => (
                  <div key={sheet.id}>
                    <button
                      className="flex w-full min-w-0 items-center gap-1.5 rounded-sm px-1.5 py-[5px] text-left text-[12.5px] font-semibold whitespace-nowrap hover:bg-elevated"
                      onClick={() => sheet.outline.length && requestFrame(box(sheet.outline), { margin: 0.03 })}
                    >
                      <File className="size-3.5!" />
                      {sheet.code ?? "Sin código"}
                      <span className="truncate text-[11.5px] font-normal text-subtle">{sheet.name ?? ""}</span>
                    </button>
                    {sheet.views.map((v) => {
                      const els = ws.elements.filter((e) => e.viewId === v.id);
                      const measured = els.filter((e) => !isSetAside(e)).length;
                      const pend = els.filter(isPending).length;
                      const plan = isPlan(v);
                      const Icon = plan ? LayoutGrid : (VIEW_ICONS[v.role] ?? Table);
                      return (
                        <button
                          key={v.id}
                          className={cn(
                            "flex w-full items-center gap-[7px] rounded-sm py-1 pr-1.5 pl-[26px] text-left text-[12.5px] text-muted-foreground hover:bg-elevated",
                            view === v.id && "bg-info-bg text-foreground",
                            !plan && "opacity-70",
                          )}
                          title={`${viewKind(v)}${v.floorLevel ? ` · ${floorRangeName(v.floorLevel, v.floorLevelTo).toLowerCase()}${v.floorLevelTo ? " (se metra una vez por piso)" : ""}` : ""}${v.scale ? ` · ${v.scale}` : ""}`}
                          onClick={() => {
                            setView(v.id);
                            requestFrame(v.outline.length ? box(v.outline) : null, { margin: 0.06 });
                          }}
                        >
                          <Icon className="size-3.5!" />
                          <span className="truncate">{v.title ?? viewKind(v)}</span>
                          <span className="ml-auto flex gap-1">
                            <Badge title={plan ? "Elementos que se metran" : "No se metra"}>{plan ? measured : "—"}</Badge>
                            {pend > 0 && <Badge tone="warning">{pend}</Badge>}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                ))}
            </div>
          ))}
        </div>

        <div className="border-t">
          <div className="flex items-center gap-1.5 px-3 pt-[9px] pb-1.5">
            <span className="flex-1 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">Mostrar</span>
            <Button variant="ghost" size="xs" disabled={nothing} title="Ninguna clase ni lo apartado por la IA: luego enciende solo lo que quieras ver" onClick={() => hideEverything(present)}>
              <EyeOff />
              Ocultar todo
            </Button>
            <Button variant="ghost" size="xs" disabled={everything} title="Todas las clases y estados (lo que no se metra sigue con su casilla, abajo)" onClick={showEverything}>
              <Eye />
              Mostrar todo
            </Button>
          </div>
          <div className="px-3 pb-1 text-[11px] text-subtle">Por estado de la revisión</div>
          <div className="flex flex-wrap gap-1.5 px-3 pb-2.5">
            {(Object.keys(REVIEW_STATES) as ReviewStatus[]).map((s) => {
              const on = states.has(s);
              return (
                <button
                  key={s}
                  aria-pressed={on}
                  data-state-pill={s}
                  title={on ? `Se ven los elementos «${REVIEW_STATES[s].name}»: toca para ocultarlos` : `Ocultos: toca para ver los elementos «${REVIEW_STATES[s].name}»`}
                  onClick={() => toggleState(s)}
                  className={cn(
                    "inline-flex h-6 items-center gap-1.5 rounded-full border px-2 text-[12px] font-medium transition-colors",
                    on ? "text-foreground" : "border-dashed text-subtle opacity-60 hover:opacity-90",
                  )}
                  style={on ? { borderColor: STATE_DOTS[s], background: `${STATE_DOTS[s]}26` } : undefined}
                >
                  {on ? <Check className="size-3!" style={{ color: STATE_DOTS[s] }} /> : <Dot color={STATE_DOTS[s]} className="opacity-50" />}
                  <span className={cn(!on && "line-through")}>{REVIEW_STATES[s].name}</span>
                  <span className="font-mono text-[11px] text-subtle">{stateCounts.get(s) ?? 0}</span>
                </button>
              );
            })}
          </div>
          <label className="flex cursor-pointer items-center gap-2 border-t px-3 pt-2 pb-1 text-[11px] font-semibold tracking-[.05em] text-subtle uppercase">
            <ClassesBox
              mark={shownClasses === present.length ? "all" : shownClasses === 0 ? "none" : "some"}
              onToggle={() => (shownClasses === present.length ? hideAllClasses(present) : showAllClasses())}
            />
            <span className="flex-1">Clases de elementos</span>
            <span className="font-mono font-normal normal-case">
              {shownClasses} de {present.length}
            </span>
          </label>
          {[
            ...DISCIPLINE_ORDER.map((discipline) => ({
              key: discipline,
              title: DISCIPLINES[discipline],
              codes: bySpecialty.filter((code) => ELEMENT_CLASSES[code as keyof typeof ELEMENT_CLASSES].discipline === discipline),
            })),
            { key: "none", title: "Sin especialidad", codes: withoutSpecialty },
          ].map(({ key, title, codes }) => {
            if (!codes.length) return null;
            return (
              <div key={key}>
                <div className="px-3 pt-1.5 pb-0.5 text-[11px] font-semibold tracking-[.05em] text-subtle uppercase">{title}</div>
                {codes.map((code) => {
                  const hidden = hiddenClasses.has(code);
                  return (
                    <label
                      key={code}
                      className={cn("flex cursor-pointer items-center gap-2 px-3 py-1 text-[12.5px] hover:bg-elevated", hidden && "text-subtle opacity-50 hover:opacity-80")}
                      title={hidden ? "Oculta: toca para verla" : "Se ve: toca para ocultarla"}
                    >
                      <input type="checkbox" className="accent-foreground" checked={!hidden} onChange={() => toggleClass(code)} />
                      <Dot color={classColor(code, theme)} />
                      <span className={cn(hidden && "line-through")}>{className(code)}</span>
                      {pending.get(code) ? <span className="text-[11px] font-semibold text-warning">{pending.get(code)} pend.</span> : null}
                      <span className="ml-auto text-[11.5px] text-subtle">{counts.get(code)}</span>
                    </label>
                  );
                })}
              </div>
            );
          })}
          <label
            className={cn("mt-1.5 mb-2.5 flex cursor-pointer items-center gap-2 border-t px-3 pt-2.5 pb-1 text-[12.5px] hover:bg-elevated", !showSetAside && "text-subtle opacity-50 hover:opacity-80")}
          >
            <input type="checkbox" className="accent-foreground" checked={showSetAside} onChange={(e) => setShowSetAside(e.target.checked)} />
            <span>
              Mostrar lo que no se metra <span className="text-subtle">(apartado por la IA o por ti)</span>
            </span>
            <span className="ml-auto text-[11.5px] text-subtle">{setAside}</span>
          </label>
        </div>
      </div>
    </div>
  );
}

function ClassesBox({ mark, onToggle }: { mark: "all" | "some" | "none"; onToggle: () => void }) {
  const ref = useRef<HTMLInputElement>(null);
  useEffect(() => {
    if (ref.current) ref.current.indeterminate = mark === "some";
  }, [mark]);
  return (
    <input
      ref={ref}
      type="checkbox"
      className="accent-foreground"
      aria-label="Ver todas las clases"
      title={mark === "all" ? "Ocultar todas las clases" : "Ver todas las clases"}
      checked={mark === "all"}
      onChange={onToggle}
    />
  );
}
