"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { BadgeCheck, Calculator, Download, Lock, Undo2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Button } from "@/components/ui/button";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { download } from "@/lib/download";
import { errorMessage } from "@/lib/messages";

import { generateBudget } from "../../budget/generate";
import { useElementActions } from "../actions";
import { workspaceKey } from "../data";
import { pendingProposals } from "../rules";
import type { Workspace } from "../types";
import { useUndoStore } from "../undo-store";

export function UndoButton({ ws }: { ws: Workspace }) {
  const actions = useElementActions(ws);
  const steps = useUndoStore((s) => s.steps);
  if (ws.approved) return null;
  const last = steps.at(-1);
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

export function ExportMenu({ ws }: { ws: Workspace }) {
  if (ws.takeoffId == null) return null;
  const get = async (format: "xlsx" | "pdf") => {
    try {
      await download(`/api/takeoffs/${ws.takeoffId}/export?format=${format}`, `metrado.${format}`);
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
        <DropdownMenuItem onSelect={() => void get("pdf")}>PDF</DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

export function ApproveOrBudget({ ws }: { ws: Workspace }) {
  const queryClient = useQueryClient();
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const errors = ws.alerts.filter((a) => a.level === "ERROR").length;

  const budget = useQuery({
    queryKey: ["takeoff-budget", ws.takeoffId],
    enabled: ws.approved && ws.takeoffId != null,
    queryFn: async () => {
      const { data, response } = await api.GET("/api/takeoffs/{id}/budget", { params: { path: { id: ws.takeoffId! } } });
      return response.ok ? (data?.id ?? null) : null;
    },
  });

  if (ws.takeoffId == null) return null;

  if (ws.approved) {
    const approvedAt = ws.approvedAt ? new Date(ws.approvedAt).toLocaleDateString("es-PE") : "";
    return (
      <>
        <Badge tone="success" title={approvedAt ? `Aprobado el ${approvedAt}` : undefined} className="h-6 px-2 text-xs">
          <Lock />
          Aprobado · solo lectura
        </Badge>
        {budget.data ? (
          <Button asChild title="Ver presupuesto">
            <Link href={`/presupuestos/${budget.data}`}>
              <Calculator />
              <span className="max-[1500px]:hidden">Ver presupuesto</span>
            </Link>
          </Button>
        ) : (
          <Button
            disabled={busy || budget.isLoading}
            title="Generar el presupuesto de este metrado"
            onClick={async () => {
              setBusy(true);
              await generateBudget(ws.takeoffId!, (path) => router.push(path));
              setBusy(false);
            }}
          >
            <Calculator />
            <span className="max-[1500px]:hidden">Generar presupuesto</span>
          </Button>
        )}
      </>
    );
  }

  const approve = async () => {
    setBusy(true);
    try {
      await unwrap(api.POST("/api/takeoffs/{id}/approve", { params: { path: { id: ws.takeoffId! } } }));
      useUndoStore.getState().clear();
      await queryClient.invalidateQueries({ queryKey: workspaceKey(ws.drawingSetId), exact: true });
      toast.success("Metrado aprobado: queda de solo lectura y las correcciones se envían para reentrenar la IA");
      setOpen(false);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <Button
        disabled={errors > 0}
        title={errors ? `No se puede aprobar: ${errors} alertas de error (faltan alturas o hay dudosos sin revisar)` : "Aprobar el metrado"}
        onClick={() => setOpen(true)}
      >
        <BadgeCheck />
        <span className="max-[1500px]:hidden">Aprobar metrado</span>
      </Button>
      <AlertDialog open={open} onOpenChange={setOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Aprobar el metrado?</AlertDialogTitle>
            <AlertDialogDescription>
              Queda de solo lectura: ya no se podrán corregir elementos, alturas ni partidas. Las correcciones se envían para reentrenar la IA y con
              el metrado aprobado se genera el presupuesto.
              {pendingProposals(ws).length > 0 && (
                <span className="mt-2 block">
                  <b>
                    {pendingProposals(ws).length} {pendingProposals(ws).length === 1 ? "tipo propuesto" : "tipos propuestos"} por la IA sin confirmar
                  </b>{" "}
                  (tipo de muro): se aprueban como están.
                </span>
              )}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={busy}>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              disabled={busy}
              onClick={(ev) => {
                ev.preventDefault();
                void approve();
              }}
            >
              Aprobar
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
