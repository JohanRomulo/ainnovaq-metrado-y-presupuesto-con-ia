"use client";

import { CheckCheck, ClipboardPen, EyeOff, GitCompare, ListChecks, OctagonAlert, Table2, TriangleAlert, type LucideIcon } from "lucide-react";

import { Badge, type BadgeTone } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

import { useElementActions, withoutHeight } from "../actions";
import { isSetAside, pendingQueue } from "../rules";
import { type BottomTab, useTakeoffStore } from "../store";
import type { Workspace } from "../types";
import { elementsMissingData, MissingDataTab } from "./missing-data-tab";
import { alertItems, AlertsTab, ChangesTab, checkItems, ReviewTab, SetAsideTab } from "./review-tabs";
import { SheetTab } from "./sheet-tab";

type TabDef = { tab: BottomTab; icon: LucideIcon; label: string; count?: number; tone?: BadgeTone; step?: number };

export const APPROVAL_STEPS: BottomTab[] = ["review", "missing", "alerts"];

export function approvalSummary(ws: Workspace) {
  const items = alertItems(ws);
  const classes = new Set(items.filter((i) => i.error && i.go === "review").flatMap((i) => i.ids)).size;
  const data = elementsMissingData(ws).length;
  const checks = checkItems(ws).filter((i) => i.error).length;
  const parts = [
    classes && `${classes} ${classes === 1 ? "elemento sin clase segura" : "elementos sin clase segura"}`,
    data && `${data} ${data === 1 ? "elemento con datos faltantes" : "elementos con datos faltantes"}`,
    checks && `${checks} ${checks === 1 ? "comprobación" : "comprobaciones"} por resolver`,
  ].filter(Boolean) as string[];
  return { classes, data, checks, ready: parts.length === 0, text: parts.join(" · ") };
}

export function BottomPanel({ ws }: { ws: Workspace }) {
  const { tab, setTab } = useTakeoffStore();
  const actions = useElementActions(ws);
  const summary = approvalSummary(ws);
  const heightsPending = ws.heights.reduce((n, h) => n + withoutHeight(ws, h).length, 0);
  const withChanges = !!ws.changes?.previousDrawingSetId;
  const checks = checkItems(ws);

  const steps: TabDef[] = [
    { tab: "review", icon: ListChecks, label: "Clases", count: pendingQueue(ws).length, tone: summary.classes ? "danger" : "warning", step: 1 },
    { tab: "missing", icon: ClipboardPen, label: "Datos faltantes", count: elementsMissingData(ws).length, tone: "danger", step: 2 },
    { tab: "alerts", icon: TriangleAlert, label: "Comprobaciones", count: checks.length, tone: summary.checks ? "danger" : "warning", step: 3 },
  ];
  const after: TabDef[] = [{ tab: "setAside", icon: EyeOff, label: "Apartado por la IA", count: ws.elements.filter((e) => isSetAside(e) && e.warning).length }];
  if (withChanges) {
    after.push({ tab: "changes", icon: GitCompare, label: `Cambios v${ws.changes!.previousVersion} → v${ws.version}`, count: ws.changes!.elements.length, tone: "violet" });
  }
  const current = tab === "changes" && !withChanges ? "sheet" : tab;
  const inApproval = APPROVAL_STEPS.includes(current);

  const footer: Record<BottomTab, React.ReactNode> = {
    sheet: `${ws.lines.length} partidas · toca una fila para ver sus elementos en el plano`,
    alerts: summary.checks ? `${summary.checks} ${summary.checks === 1 ? "comprobación impide" : "comprobaciones impiden"} aprobar` : "Ninguna comprobación impide aprobar",
    missing:
      heightsPending && !ws.approved ? (
        <Button size="xs" disabled={actions.busy} onClick={() => void actions.acceptHeights(ws.heights)}>
          <CheckCheck />
          Aceptar las alturas sugeridas ({heightsPending} elementos)
        </Button>
      ) : (
        "Cada dato se pide una vez por elemento · toca una fila para verlos en el plano"
      ),
    review: pendingQueue(ws).length ? (
      <>
        Dudosos primero · <kbd>N</kbd> recorre la lista
      </>
    ) : (
      ""
    ),
    setAside: "Nada queda fuera sin motivo: lo apartado se puede devolver desde el inspector",
    changes: "Colorea el plano con «Cambios» para verlos en su sitio",
  };

  const tabButton = ({ tab: t, icon: Icon, label, count, tone, step }: TabDef) => (
    <button
      key={t}
      role="tab"
      aria-selected={current === t}
      onClick={() => setTab(t)}
      className={cn(
        "-mb-px inline-flex h-9 shrink-0 items-center gap-1.5 border-b-2 border-transparent px-2.5 font-medium whitespace-nowrap text-muted-foreground hover:text-foreground",
        current === t && "border-foreground text-foreground",
      )}
    >
      {step ? <span className="inline-grid size-4 place-items-center rounded-full border text-[10px] leading-none">{step}</span> : <Icon />}
      {label}
      {count !== undefined && <Badge tone={tone}>{count}</Badge>}
    </button>
  );

  return (
    <section className="flex h-full min-h-0 flex-col bg-panel">
      <div role="tablist" className="flex shrink-0 items-center gap-0.5 overflow-hidden border-b px-2">
        {tabButton({ tab: "sheet", icon: Table2, label: "Planilla de metrado" })}
        <div
          role="group"
          aria-label="Antes de aprobar"
          className={cn("ml-1 flex shrink-0 items-center gap-0.5 rounded-t-md border border-b-0 px-1", inApproval ? "border-border-strong" : "border-transparent")}
        >
          <span className="inline-flex items-center gap-1 px-1.5 text-[11.5px] font-semibold whitespace-nowrap text-subtle">
            {summary.ready ? <CheckCheck className="size-3.5 text-success" /> : <OctagonAlert className="size-3.5 text-danger" />}
            Antes de aprobar
          </span>
          {steps.map(tabButton)}
        </div>
        {after.map(tabButton)}
        <span className="flex-1" />
        <span className="min-w-0 truncate pr-2 text-xs whitespace-nowrap text-subtle">{footer[current]}</span>
      </div>
      {inApproval && !ws.approved && (
        <div data-approval-summary className={cn("shrink-0 border-b px-3 py-1.5 text-[12.5px]", summary.ready ? "text-success" : "text-foreground")}>
          {summary.ready ? (
            "Lista para aprobar: ningún paso tiene algo que lo impida."
          ) : (
            <>
              <b>Para aprobar falta:</b> {summary.text}.
            </>
          )}
        </div>
      )}
      <div className="min-h-0 flex-1 overflow-auto">
        {current === "sheet" && <SheetTab ws={ws} />}
        {current === "alerts" && <AlertsTab ws={ws} />}
        {current === "missing" && <MissingDataTab ws={ws} />}
        {current === "review" && <ReviewTab ws={ws} />}
        {current === "setAside" && <SetAsideTab ws={ws} />}
        {current === "changes" && <ChangesTab ws={ws} />}
      </div>
    </section>
  );
}
