"use client";

import { ArrowLeft, Check, PanelBottom, PanelLeft, PanelRight } from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { Fragment } from "react";

import { ThemeToggle } from "@/components/theme-toggle";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

import { isPending, isSetAside } from "../rules";
import type { Workspace } from "../types";
import { ApproveOrBudget, ExportMenu, UndoButton } from "./takeoff-actions";

export type PanelSide = "left" | "right" | "bottom";

const STEPS = ["Unidades", "Láminas", "Procesado", "Revisión", "Aprobar"];

export function WorkspaceBar({ ws, onTogglePanel }: { ws: Workspace; onTogglePanel: (side: PanelSide) => void }) {
  const reviewable = ws.elements.filter((e) => !isSetAside(e));
  const reviewed = reviewable.filter((e) => !isPending(e)).length;
  const doubtful = ws.elements.filter((e) => e.reviewStatus === "DOUBTFUL" && !e.reviewed).length;
  const unknown = ws.elements.filter((e) => e.elementClass === "UNKNOWN").length;
  const pending = ws.elements.filter(isPending).length;
  const sheets = ws.drawings.reduce((n, d) => n + d.sheets.length, 0);
  const done = ws.approved ? 5 : 3;

  return (
    <header className="flex h-[52px] min-w-0 items-center gap-2.5 border-b bg-panel px-3">
      <Button variant="ghost" size="icon" title="Volver al proyecto" className="shrink-0" asChild>
        <Link href={`/proyectos/${ws.projectId}`}>
          <ArrowLeft />
        </Link>
      </Button>
      <div className="flex shrink-0 items-center border-r pr-2.5">
        <Image src="/logo-white.png" alt="AINNOVAQ" width={26} height={26} className="hidden dark:block" />
        <Image src="/logo-black.png" alt="AINNOVAQ" width={26} height={26} className="dark:hidden" />
      </div>
      <div className="flex min-w-[90px] flex-col">
        <b className="truncate text-[13.5px]">{ws.projectName}</b>
        <span className="truncate text-[11.5px] text-subtle">
          {ws.drawings.map((d) => d.fileName).join(", ")} · {ws.elements.length} elementos · {sheets} láminas
        </span>
      </div>
      {ws.versions.length > 1 && (
        <div className="inline-flex shrink-0 gap-0.5 rounded-lg bg-elevated p-0.5" title="Versión de los planos">
          {ws.versions.map((v) => (
            <Link
              key={v.drawingSetId}
              href={`/juegos/${v.drawingSetId}/metrado`}
              className={cn(
                "grid h-6 place-items-center rounded-md px-2.5 text-xs font-medium text-muted-foreground",
                v.drawingSetId === ws.drawingSetId && "bg-panel text-foreground shadow-sm",
              )}
            >
              v{v.version}
            </Link>
          ))}
        </div>
      )}
      <nav aria-label="Pasos del metrado" className="ml-2 hidden shrink-0 items-center gap-1 min-[1250px]:flex">
        {STEPS.map((step, i) => {
          const state = i < done ? "done" : i === done ? "current" : "next";
          return (
            <Fragment key={step}>
              {i > 0 && <span className="h-px w-2 bg-border-strong min-[1700px]:w-3.5" />}
              <span
                className={cn(
                  "inline-flex h-[26px] items-center gap-1.5 rounded-full border border-transparent px-2.5 text-xs text-subtle",
                  state === "done" && "text-muted-foreground",
                  state === "current" && "border-border bg-elevated text-foreground",
                  state !== "current" && "max-[1700px]:gap-0 max-[1700px]:px-1",
                )}
                title={step}
              >
                <span
                  className={cn(
                    "grid size-[17px] place-items-center rounded-full border border-border-strong text-[10.5px] font-semibold",
                    state === "done" && "border-success-border bg-success-bg text-success",
                    state === "current" && "border-foreground bg-foreground text-background",
                  )}
                >
                  {state === "done" ? <Check className="size-3!" /> : i + 1}
                </span>
                <span className={cn(state !== "current" && "max-[1700px]:hidden")}>{step}</span>
              </span>
            </Fragment>
          );
        })}
      </nav>
      <span className="flex-1" />
      <div className="flex w-[90px] shrink-0 flex-col gap-1 min-[1250px]:w-[190px]" title="Avance de la revisión">
        <small className="hidden justify-between gap-2 text-[11px] whitespace-nowrap text-muted-foreground min-[1250px]:flex">
          <span>
            {reviewed} de {reviewable.length} revisados
          </span>
          <span>{ws.approved ? "aprobado" : unknown ? `${unknown} no reconocidos` : doubtful ? `${doubtful} dudosos` : `${pending} pendientes`}</span>
        </small>
        <div className="h-[5px] overflow-hidden rounded-full bg-elevated">
          <span className="block h-full rounded-full bg-success" style={{ width: `${(reviewed / Math.max(reviewable.length, 1)) * 100}%` }} />
        </div>
      </div>
      <UndoButton ws={ws} />
      <Button variant="ghost" size="icon" title="Mostrar u ocultar el panel izquierdo" onClick={() => onTogglePanel("left")}>
        <PanelLeft />
      </Button>
      <Button variant="ghost" size="icon" title="Mostrar u ocultar la planilla" onClick={() => onTogglePanel("bottom")}>
        <PanelBottom />
      </Button>
      <Button variant="ghost" size="icon" title="Mostrar u ocultar el inspector" onClick={() => onTogglePanel("right")}>
        <PanelRight />
      </Button>
      <ThemeToggle />
      <ExportMenu ws={ws} />
      <ApproveOrBudget ws={ws} />
    </header>
  );
}
