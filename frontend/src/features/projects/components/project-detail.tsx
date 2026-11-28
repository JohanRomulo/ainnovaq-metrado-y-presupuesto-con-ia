"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Calculator, Check, ChevronRight, Info, Lock, Pencil, Ruler, Send, Trash2, Upload } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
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
import { api, ApiError, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { money, n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { deletionWarning, longDate, PROJECT_TYPES, projectKey, shownStatus, STATUSES, useHistory, useMovements, useProject, useSummaries, when } from "../data";
import { Timeline } from "./panel";
import { ProjectDialog } from "./project-dialog";

type Version = components["schemas"]["Version"];

export function ProjectDetail({ projectId }: { projectId: number }) {
  const router = useRouter();
  const queryClient = useQueryClient();
  const project = useProject(projectId);
  const history = useHistory(projectId);
  const movements = useMovements(projectId);
  const summaries = useSummaries();
  const [editing, setEditing] = useState(false);
  const [confirm, setConfirm] = useState<"deliver" | "delete" | null>(null);

  const p = project.data;
  const s = summaries.data?.get(projectId);
  const versions = [...(history.data?.versions ?? [])].sort((a, b) => (b.version ?? 0) - (a.version ?? 0));
  const latest = versions[0];
  const budget = latest?.takeoff?.status === "APPROVED" ? latest.budget : undefined;

  const lines = useQuery({
    queryKey: ["takeoff-lines", latest?.takeoff?.id],
    enabled: latest?.takeoff?.id != null,
    queryFn: async () => {
      const t = await unwrap(api.GET("/api/takeoffs/{id}", { params: { path: { id: latest!.takeoff!.id! } } }));
      return (t.sections ?? []).reduce((n, x) => n + (x.lines?.length ?? 0), 0);
    },
  });
  const budgetView = useQuery({
    queryKey: ["budget", budget?.id],
    enabled: budget?.id != null && confirm === "deliver",
    queryFn: () => unwrap(api.GET("/api/budgets/{id}", { params: { path: { id: budget!.id! } } })),
  });

  const refresh = () =>
    Promise.all(
      [projectKey(projectId), ["project-history", projectId], ["project-movements", projectId], ["project-summaries"], ["projects"], ["dashboard"]].map((k) =>
        queryClient.invalidateQueries({ queryKey: k }),
      ),
    );

  const deliver = async () => {
    try {
      await unwrap(api.POST("/api/projects/{id}/deliver", { params: { path: { id: projectId } } }));
      toast.success("Proyecto entregado: el metrado y el presupuesto quedan de solo lectura");
      await refresh();
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };
  const remove = async () => {
    try {
      await unwrap(api.DELETE("/api/projects/{id}", { params: { path: { id: projectId } } }));
      toast.success("Proyecto borrado");
      await refresh();
      router.replace("/proyectos");
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };

  if (project.isError) {
    return (
      <>
        <TopBar crumbs={["Proyectos", "…"]} />
        <Page>
          <Notice tone="error">{project.error instanceof ApiError ? project.error.message : errorMessage(undefined)}</Notice>
        </Page>
      </>
    );
  }

  const shown = p ? shownStatus(p, s) : "IN_TAKEOFF";
  const canDeliver = p?.status === "IN_BUDGET" && budget != null && budget.withinMargin;
  const deliverTitle =
    p?.status === "DELIVERED"
      ? "Ya está entregado"
      : p?.status !== "IN_BUDGET"
        ? "Se entrega con el metrado aprobado y su presupuesto"
        : !budget
          ? "Genera el presupuesto antes de entregar"
          : !budget.withinMargin
            ? "La utilidad del presupuesto está bajo la mínima"
            : "Entregar al cliente";

  return (
    <>
      <TopBar crumbs={["Proyectos", p?.name ?? "…"]} />
      <Page>
        <PageHeader
          title={p?.name ?? "…"}
          text={p ? `${p.clientName} · ${PROJECT_TYPES[p.type ?? "SINGLE_FAMILY"]} · responsable ${p.responsibleName}` : undefined}
          actions={
            <>
              <Button variant="outline" onClick={() => setEditing(true)} disabled={!p}>
                <Pencil />
                Editar
              </Button>
              <Button variant="outline" onClick={() => setConfirm("delete")} disabled={!history.data}>
                <Trash2 />
                Borrar
              </Button>
              <Button variant="outline" asChild>
                <Link href={`/proyectos/${projectId}/cargar`}>
                  <Upload />
                  {versions.length ? "Nueva versión de planos" : "Cargar planos"}
                </Link>
              </Button>
              <Button disabled={!canDeliver} title={deliverTitle} onClick={() => setConfirm("deliver")}>
                <Send />
                Entregar
              </Button>
            </>
          }
        />
        <div className="grid grid-cols-4 gap-3.5 max-[1100px]:grid-cols-2">
          <Kpi label="Estado">
            <Badge tone={STATUSES[shown].tone} className="mt-2.5 h-6 px-2 text-xs">
              {STATUSES[shown].label}
            </Badge>
          </Kpi>
          <Kpi label="Versiones de planos">
            <div className="mt-1.5 text-[28px] font-semibold tracking-tight">{history.data ? versions.length : "…"}</div>
          </Kpi>
          <Kpi label="Partidas de metrado">
            <div className="mt-1.5 text-[28px] font-semibold tracking-tight">{latest?.takeoff ? (lines.data ?? "…") : "—"}</div>
          </Kpi>
          <Kpi label="Presupuesto con IGV">
            <div className="mt-2 text-[22px] font-semibold tracking-tight">{budget ? money(budget.total) : "—"}</div>
          </Kpi>
        </div>
        <div className="grid grid-cols-2 gap-3.5 max-[1100px]:grid-cols-1">
          <section className="rounded-xl border bg-card">
            <div className="flex flex-wrap items-baseline gap-2 border-b px-4 py-3">
              <h2 className="text-[15px] font-semibold">Versiones de planos</h2>
              <span className="text-xs text-subtle">la más reciente arriba</span>
            </div>
            {history.data && !versions.length && (
              <div className="flex flex-col items-center gap-3 p-8 text-center text-subtle">
                Todavía no hay planos.
                <Button asChild>
                  <Link href={`/proyectos/${projectId}/cargar`}>
                    <Upload />
                    Cargar planos
                  </Link>
                </Button>
              </div>
            )}
            <div className="flex flex-col">
              {versions.map((v, i) => (
                <VersionCard key={v.drawingSetId} projectId={projectId} v={v} latest={i === 0} next={versions[i - 1]} />
              ))}
            </div>
          </section>
          <section className="rounded-xl border bg-card">
            <div className="flex flex-wrap items-baseline gap-2 border-b px-4 py-3">
              <h2 className="text-[15px] font-semibold">Historial</h2>
              <span className="text-xs text-subtle">RF-25</span>
            </div>
            <Timeline movements={movements.data ?? []} empty={movements.data ? "Sin movimientos." : "…"} />
          </section>
        </div>
      </Page>
      {editing && p && (
        <ProjectDialog
          open
          project={p}
          onOpenChange={setEditing}
          onSaved={() => {
            setEditing(false);
            toast.success("Proyecto guardado");
          }}
        />
      )}
      <AlertDialog open={confirm != null} onOpenChange={(open) => !open && setConfirm(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{confirm === "deliver" ? "Entregar el proyecto" : `¿Borrar «${p?.name}»?`}</AlertDialogTitle>
            <AlertDialogDescription asChild>
              <div className="flex flex-col gap-2 text-[13px]">
                {confirm === "deliver" ? (
                  <>
                    <p>
                      Se marca como <b>Entregado</b> con el presupuesto de {money(budget?.total)}. El metrado y el presupuesto quedan de solo lectura; si
                      llegan planos nuevos, el proyecto vuelve al metrado.
                    </p>
                    {(budgetView.data?.pendingSuggestions?.length ?? 0) > 0 && (
                      <Notice tone="info" icon={Info}>
                        Quedan {budgetView.data!.pendingSuggestions!.length} sugerencias pendientes en el presupuesto.
                      </Notice>
                    )}
                  </>
                ) : (
                  <p>{deletionWarning(versions.length)}</p>
                )}
              </div>
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction variant={confirm === "delete" ? "destructive" : "default"} onClick={() => void (confirm === "deliver" ? deliver() : remove())}>
              {confirm === "deliver" ? "Entregar" : "Borrar"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}

function Kpi({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="rounded-xl border bg-card p-4">
      <span className="text-muted-foreground">{label}</span>
      <div>{children}</div>
    </div>
  );
}

function VersionCard({ projectId, v, latest, next }: { projectId: number; v: Version; latest: boolean; next?: Version }) {
  const changes = useQuery({
    queryKey: ["drawing-set-changes", v.drawingSetId],
    enabled: latest && (v.version ?? 1) > 1 && v.takeoff != null,
    queryFn: async () => {
      const { data, response } = await api.GET("/api/drawing-sets/{id}/changes", { params: { path: { id: v.drawingSetId! } } });
      return response.ok ? data : null;
    },
  });
  const t = v.takeoff;
  const approved = t?.status === "APPROVED";
  const files = v.files ?? [];
  return (
    <div className="flex flex-wrap items-start gap-3 border-b px-4 py-3 last:border-b-0">
      <span className="grid size-9 shrink-0 place-items-center rounded-lg border bg-panel font-mono text-[13px] font-semibold">v{v.version}</span>
      <div className="min-w-0 flex-1">
        <b className="break-all">{files.map((f) => f.fileName).join(", ") || "Sin archivos"}</b>{" "}
        <span className="text-xs text-subtle">
          · subido {when(v.uploadedAt)} · {files.length} {files.length === 1 ? "archivo" : "archivos"}
          {files[0]?.unit ? ` · en ${files[0].unit}, ${files[0].scale ?? ""}` : ""}
        </span>
        <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
          {t ? (
            <Badge tone="success">
              <Check />
              Procesado
            </Badge>
          ) : (
            <Badge tone="warning">Sin procesar</Badge>
          )}
          {t && <ChevronRight className="size-3.5 text-subtle" />}
          {t &&
            (approved ? (
              <Badge tone="success">
                <Lock />
                Metrado aprobado {longDate(t.approvedAt)}
              </Badge>
            ) : (
              <Badge>{latest ? "Metrado en revisión" : `Metrado en revisión (reemplazado por la v${next?.version})`}</Badge>
            ))}
          {approved && <ChevronRight className="size-3.5 text-subtle" />}
          {approved && (v.budget ? <Badge tone="info">Presupuesto {money(v.budget.total)}</Badge> : <Badge>Sin presupuesto</Badge>)}
          {changes.data && (
            <span className="ml-1.5 text-xs text-subtle">
              Cambios con la v{changes.data.previousVersion}: {changes.data.modified} modificados, {changes.data.added} nuevos, {changes.data.removed} quitados
            </span>
          )}
        </div>
        {approved && v.budget && !v.budget.withinMargin && (
          <div className="mt-1 text-xs text-danger">Utilidad bajo la mínima · costo directo {n2(v.budget.directCost)}</div>
        )}
      </div>
      <div className="flex flex-wrap gap-1.5">
        {!t && (
          <Button size="sm" variant="outline" asChild>
            <Link href={`/proyectos/${projectId}/cargar?juego=${v.drawingSetId}&paso=2`}>
              <Upload />
              Continuar la carga
            </Link>
          </Button>
        )}
        {t && (
          <Button size="sm" variant="outline" asChild>
            <Link href={`/juegos/${v.drawingSetId}/metrado`}>
              <Ruler />
              Metrado
            </Link>
          </Button>
        )}
        {approved && v.budget && (
          <Button size="sm" asChild>
            <Link href={`/presupuestos/${v.budget.id}`}>
              <Calculator />
              Presupuesto
            </Link>
          </Button>
        )}
      </div>
    </div>
  );
}
