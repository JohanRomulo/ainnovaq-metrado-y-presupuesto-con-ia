"use client";

import { useQueryClient } from "@tanstack/react-query";
import { Ellipsis, RefreshCw, Ruler, Send, Trash2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { toast } from "sonner";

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
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuSeparator, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { generateBudget } from "../generate";
import type { Budget, BudgetContext } from "../types";
import { useBudgetUndo } from "../undo-store";

type Confirm = { title: string; body: React.ReactNode; action: string; danger?: boolean; run: () => Promise<void> };

function ConfirmDialog({ confirm, onClose }: { confirm: Confirm | null; onClose: () => void }) {
  const [busy, setBusy] = useState(false);
  return (
    <AlertDialog open={confirm != null} onOpenChange={(open) => !open && !busy && onClose()}>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>{confirm?.title}</AlertDialogTitle>
          <AlertDialogDescription asChild>
            <div className="flex flex-col gap-2 text-[13px]">{confirm?.body}</div>
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel disabled={busy}>Cancelar</AlertDialogCancel>
          <AlertDialogAction
            disabled={busy}
            variant={confirm?.danger ? "destructive" : "default"}
            onClick={async (ev) => {
              ev.preventDefault();
              if (!confirm) return;
              setBusy(true);
              try {
                await confirm.run();
                onClose();
              } finally {
                setBusy(false);
              }
            }}
          >
            {confirm?.action}
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}

export function MoreMenu({ b, context }: { b: Budget; context: BudgetContext }) {
  const router = useRouter();
  const [confirm, setConfirm] = useState<Confirm | null>(null);
  const takeoffPath = `/juegos/${context.drawingSetId}/metrado`;
  const remove = async () => {
    try {
      await unwrap(api.DELETE("/api/budgets/{id}", { params: { path: { id: b.id } } }));
      useBudgetUndo.getState().clear();
      return true;
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
      return false;
    }
  };
  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="outline" title="Más acciones">
            <Ellipsis />
            <span className="max-[1500px]:hidden">Más</span>
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end" className="min-w-[260px]">
          <DropdownMenuItem
            disabled={context.delivered}
            onSelect={() =>
              setConfirm({
                title: "¿Generar el presupuesto de nuevo?",
                body: (
                  <>
                    <p>Se vuelve a armar desde el metrado aprobado con los costos y reglas de hoy.</p>
                    <p>
                      <b>Se pierden los cambios hechos a mano</b>: partidas agregadas, capítulos propios, el orden, las exclusiones y los porcentajes.
                    </p>
                  </>
                ),
                action: "Generar de nuevo",
                danger: true,
                run: async () => {
                  if (await remove()) await generateBudget(b.takeoffId, (path) => router.replace(path));
                },
              })
            }
          >
            <RefreshCw />
            Generar de nuevo desde el metrado
          </DropdownMenuItem>
          <DropdownMenuItem asChild>
            <Link href={takeoffPath}>
              <Ruler />
              Abrir el metrado aprobado
            </Link>
          </DropdownMenuItem>
          <DropdownMenuSeparator />
          <DropdownMenuItem
            variant="destructive"
            disabled={context.delivered}
            onSelect={() =>
              setConfirm({
                title: "¿Borrar el presupuesto?",
                body: <p>Se borra con todos sus cambios. El metrado aprobado queda igual y se puede generar otro presupuesto desde él.</p>,
                action: "Borrar",
                danger: true,
                run: async () => {
                  if (await remove()) {
                    toast.success("Presupuesto borrado");
                    router.replace(takeoffPath);
                  }
                },
              })
            }
          >
            <Trash2 />
            Borrar el presupuesto
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
      <ConfirmDialog confirm={confirm} onClose={() => setConfirm(null)} />
    </>
  );
}

export function DeliverButton({ b, context }: { b: Budget; context: BudgetContext }) {
  const queryClient = useQueryClient();
  const [confirm, setConfirm] = useState<Confirm | null>(null);
  if (context.delivered) return null;
  const pending = b.pendingSuggestions.length;
  const errors = b.alerts.filter((a) => a.level === "ERROR").length;
  const blocked = !b.withinMargin || b.chapters.length === 0;
  const title = !b.withinMargin
    ? `Sube la utilidad a la mínima (${n2(b.minProfitPercentage)} %) para entregar`
    : pending
      ? `Quedan ${pending} sugerencias pendientes`
      : "Entregar al cliente";
  return (
    <>
      <Button
        disabled={blocked}
        title={title}
        onClick={() =>
          setConfirm({
            title: "¿Entregar el presupuesto al cliente?",
            body: (
              <>
                <p>El proyecto pasa a «Entregado» y el presupuesto queda de solo lectura. Si llegan planos nuevos, el proyecto vuelve al metrado.</p>
                {pending > 0 && (
                  <p>
                    <b>Quedan {pending} sugerencias pendientes</b> sin partida en el catálogo: no estarán en el presupuesto entregado.
                  </p>
                )}
                {errors > 0 && (
                  <p>
                    <b>Hay {errors} alertas de error</b> en el presupuesto (ver el resumen).
                  </p>
                )}
              </>
            ),
            action: "Entregar",
            run: async () => {
              try {
                await unwrap(api.POST("/api/projects/{id}/deliver", { params: { path: { id: context.projectId } } }));
                useBudgetUndo.getState().clear();
                await queryClient.invalidateQueries({ queryKey: ["budget-context", b.takeoffId] });
                toast.success("Presupuesto entregado: el proyecto pasa a Entregado");
              } catch (e) {
                toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
              }
            },
          })
        }
      >
        <Send />
        <span className="max-[1500px]:hidden">Entregar al cliente</span>
      </Button>
      <ConfirmDialog confirm={confirm} onClose={() => setConfirm(null)} />
    </>
  );
}
