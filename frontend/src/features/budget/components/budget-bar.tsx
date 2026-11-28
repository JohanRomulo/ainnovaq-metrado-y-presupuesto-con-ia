"use client";

import { ArrowLeft, Download, OctagonAlert, PanelLeft, PanelRight, ShieldAlert, ShieldCheck, Undo2 } from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { ThemeToggle } from "@/components/theme-toggle";
import { Button } from "@/components/ui/button";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { ApiError } from "@/lib/api/client";
import { download } from "@/lib/download";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { useBudgetActions } from "../actions";
import { DeliverButton, MoreMenu } from "./bar-actions";
import type { Budget, BudgetContext } from "../types";
import { useBudgetUndo } from "../undo-store";

export type Side = "left" | "right";

export function BudgetBar({ b, context, onToggle }: { b: Budget; context: BudgetContext; onToggle: (side: Side) => void }) {
  const pending = b.pendingSuggestions.length;
  const generated = b.generatedAt ? new Date(b.generatedAt).toLocaleDateString("es-PE") : "";
  const state = context.delivered ? "Entregado · solo lectura" : pending ? `Borrador · ${pending} pendientes` : "Borrador";

  return (
    <header className="flex h-[52px] min-w-0 items-center gap-2 overflow-hidden border-b bg-panel px-3">
      <Button variant="ghost" size="icon" title="Volver al proyecto" className="shrink-0" asChild>
        <Link href={`/proyectos/${context.projectId}`}>
          <ArrowLeft />
        </Link>
      </Button>
      <div className="flex shrink-0 items-center border-r pr-2.5 max-[760px]:hidden">
        <Image src="/logo-white.png" alt="AINNOVAQ" width={26} height={26} className="hidden dark:block" />
        <Image src="/logo-black.png" alt="AINNOVAQ" width={26} height={26} className="dark:hidden" />
      </div>
      <div className="flex min-w-[120px] shrink flex-col">
        <b className="truncate text-[13.5px]">{context.projectName}</b>
        <span className="truncate text-[11.5px] text-subtle max-[1500px]:hidden">
          Presupuesto v{b.version} · del metrado aprobado (planos v{context.drawingSetVersion}){generated ? ` · ${generated}` : ""}
        </span>
      </div>
      <div className="flex shrink-0 gap-1.5">
        <Badge tone={context.delivered ? "success" : undefined} className="max-[1150px]:hidden">
          {state}
        </Badge>
        <MarginBadge b={b} />
      </div>
      <span className="flex-1" />
      {!context.delivered && <UndoButton b={b} />}
      <Button variant="ghost" size="icon" title="Mostrar u ocultar el catálogo" onClick={() => onToggle("left")}>
        <PanelLeft />
      </Button>
      <Button variant="ghost" size="icon" title="Mostrar u ocultar el detalle" onClick={() => onToggle("right")}>
        <PanelRight />
      </Button>
      <ThemeToggle />
      <MoreMenu b={b} context={context} />
      <ExportMenu b={b} />
      <DeliverButton b={b} context={context} />
    </header>
  );
}

function UndoButton({ b }: { b: Budget }) {
  const actions = useBudgetActions(b);
  const last = useBudgetUndo((s) => s.steps.at(-1));
  return (
    <Button
      variant="ghost"
      size="icon"
      title={last ? `Deshacer: ${last.label} (Ctrl+Z)` : "Deshacer (Ctrl+Z)"}
      disabled={!last || actions.busy}
      onClick={() => void actions.undo()}
    >
      <Undo2 />
    </Button>
  );
}

function MarginBadge({ b }: { b: Budget }) {
  if (b.chapters.length === 0) {
    return (
      <Badge tone="danger">
        <OctagonAlert />
        Sin partidas
      </Badge>
    );
  }
  return b.withinMargin ? (
    <Badge tone="success" title="La utilidad alcanza la mínima de los parámetros del presupuesto">
      <ShieldCheck />
      Utilidad {n2(b.profitPercentage)} % ≥ {n2(b.minProfitPercentage)} %
    </Badge>
  ) : (
    <Badge tone="danger" title="Sube la utilidad a la mínima para poder entregar">
      <ShieldAlert />
      Utilidad {n2(b.profitPercentage)} % &lt; mínima {n2(b.minProfitPercentage)} %
    </Badge>
  );
}

function ExportMenu({ b }: { b: Budget }) {
  const get = async (format: "xlsx" | "pdf") => {
    try {
      await download(`/api/budgets/${b.id}/export?format=${format}`, `presupuesto.${format}`);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="outline" title="Exportar">
          <Download />
          <span className="max-[1500px]:hidden">Exportar</span>
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={() => void get("xlsx")}>Excel, con las fórmulas</DropdownMenuItem>
        <DropdownMenuItem onSelect={() => void get("pdf")}>PDF para el cliente</DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
