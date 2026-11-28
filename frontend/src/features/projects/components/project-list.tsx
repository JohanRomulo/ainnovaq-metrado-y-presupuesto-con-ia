"use client";

import { useQueryClient } from "@tanstack/react-query";
import { Ellipsis, FolderOpen, Pencil, Plus, Trash2, Upload } from "lucide-react";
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
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuSeparator, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { Input } from "@/components/ui/input";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { money } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { deletionWarning, longDate, type Project, PROJECT_TYPES, type ProjectStatus, shownStatus, STATUSES, type ShownStatus, useClients, useProjects, useSummaries } from "../data";
import { ProjectDialog } from "./project-dialog";

const field = "h-8 rounded-md border bg-background px-2 text-[13px] text-foreground";

export function ProjectList({ initialStatus, openNew }: { initialStatus: ShownStatus | ""; openNew: boolean }) {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [q, setQ] = useState("");
  const [status, setStatus] = useState<ShownStatus | "">(initialStatus);
  const [clientId, setClientId] = useState<number | null>(null);
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(openNew);
  const [editing, setEditing] = useState<Project | null>(null);
  const [removing, setRemoving] = useState<Project | null>(null);
  const serverStatus: ProjectStatus | "" = status === "WITHOUT_DRAWINGS" ? "IN_TAKEOFF" : status;
  const projects = useProjects({ q, status: serverStatus, clientId, page });
  const summaries = useSummaries();
  const clients = useClients();

  const rows = (projects.data?.content ?? []).filter((p) => {
    const shown = shownStatus(p, summaries.data?.get(p.id!));
    return status === "" || shown === status;
  });
  const total = projects.data?.totalElements ?? 0;
  const pages = projects.data?.totalPages ?? 1;

  const remove = async (p: Project) => {
    try {
      await unwrap(api.DELETE("/api/projects/{id}", { params: { path: { id: p.id! } } }));
      toast.success("Proyecto borrado");
      await Promise.all(["projects", "project-summaries", "dashboard"].map((k) => queryClient.invalidateQueries({ queryKey: [k] })));
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };

  return (
    <>
      <TopBar crumbs={["Proyectos"]} />
      <Page>
        <PageHeader
          title="Proyectos"
          text="Cada proyecto tiene sus versiones de planos, su metrado y su presupuesto."
          actions={
            <Button onClick={() => setCreating(true)}>
              <Plus />
              Nuevo proyecto
            </Button>
          }
        />
        <div className="flex flex-wrap gap-2">
          <Input
            value={q}
            placeholder="Buscar por nombre o cliente"
            className="h-8 w-[280px] max-w-full text-foreground"
            onChange={(ev) => {
              setQ(ev.target.value);
              setPage(0);
            }}
          />
          <select
            className={`${field} w-[180px]`}
            value={status}
            onChange={(ev) => {
              setStatus(ev.target.value as ShownStatus | "");
              setPage(0);
            }}
          >
            <option value="">Todos los estados</option>
            {Object.entries(STATUSES).map(([k, s]) => (
              <option key={k} value={k}>
                {s.label}
              </option>
            ))}
          </select>
          <select
            className={`${field} w-[240px] max-w-full`}
            value={clientId ?? ""}
            onChange={(ev) => {
              setClientId(ev.target.value ? Number(ev.target.value) : null);
              setPage(0);
            }}
          >
            <option value="">Todos los clientes</option>
            {(clients.data ?? []).map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>
        </div>
        {projects.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
        <div className="overflow-x-auto rounded-xl border bg-card">
          <table className="data-table min-w-[860px] text-[13px]">
            <thead>
              <tr>
                <th>Proyecto</th>
                <th>Cliente</th>
                <th>Estado</th>
                <th className="num">Planos</th>
                <th className="num">Por revisar</th>
                <th className="num">Presupuesto</th>
                <th className="num">Actualizado</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {rows.map((p) => {
                const s = summaries.data?.get(p.id!);
                const shown = shownStatus(p, s);
                return (
                  <tr key={p.id} className="row" onClick={() => router.push(`/proyectos/${p.id}`)}>
                    <td>
                      <b>{p.name}</b>
                      <div className="text-xs text-subtle">
                        {PROJECT_TYPES[p.type ?? "SINGLE_FAMILY"]}
                      </div>
                    </td>
                    <td>{p.clientName}</td>
                    <td>
                      <Badge tone={STATUSES[shown].tone}>{STATUSES[shown].label}</Badge>
                    </td>
                    <td className="num font-mono">{s?.latestVersion ? `v${s.latestVersion}` : "—"}</td>
                    <td className="num">{s?.pendingElements ? <Badge tone="warning">{s.pendingElements}</Badge> : "—"}</td>
                    <td className="num font-mono">{s?.budgetTotal != null ? money(s.budgetTotal) : "—"}</td>
                    <td className="num text-subtle">{longDate(s?.updatedAt ?? p.createdAt)}</td>
                    <td className="num" onClick={(ev) => ev.stopPropagation()}>
                      <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                          <Button variant="ghost" size="icon-xs" title="Acciones del proyecto">
                            <Ellipsis />
                          </Button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end">
                          <DropdownMenuItem asChild>
                            <Link href={`/proyectos/${p.id}`}>
                              <FolderOpen />
                              Abrir
                            </Link>
                          </DropdownMenuItem>
                          <DropdownMenuItem asChild>
                            <Link href={`/proyectos/${p.id}/cargar`}>
                              <Upload />
                              {s?.versions ? "Nueva versión de planos" : "Cargar planos"}
                            </Link>
                          </DropdownMenuItem>
                          <DropdownMenuItem onSelect={() => setEditing(p)}>
                            <Pencil />
                            Editar
                          </DropdownMenuItem>
                          <DropdownMenuSeparator />
                          <DropdownMenuItem variant="destructive" onSelect={() => setRemoving(p)}>
                            <Trash2 />
                            Borrar
                          </DropdownMenuItem>
                        </DropdownMenuContent>
                      </DropdownMenu>
                    </td>
                  </tr>
                );
              })}
              {projects.data && !rows.length && (
                <tr>
                  <td colSpan={8} className="py-8 text-center text-subtle">
                    Ningún proyecto con esos filtros
                  </td>
                </tr>
              )}
            </tbody>
          </table>
          <div className="flex items-center justify-end gap-2 border-t px-3 py-2 text-xs text-subtle">
            {total} {total === 1 ? "proyecto" : "proyectos"} · página {page + 1} de {Math.max(1, pages)}
            <Button variant="outline" size="xs" disabled={page === 0} onClick={() => setPage((n) => n - 1)}>
              Anterior
            </Button>
            <Button variant="outline" size="xs" disabled={page + 1 >= pages} onClick={() => setPage((n) => n + 1)}>
              Siguiente
            </Button>
          </div>
        </div>
      </Page>
      {creating && (
        <ProjectDialog open onOpenChange={setCreating} onSaved={(p) => router.push(`/proyectos/${p.id}/cargar`)} />
      )}
      {editing && (
        <ProjectDialog
          open
          project={editing}
          onOpenChange={(open) => !open && setEditing(null)}
          onSaved={() => {
            setEditing(null);
            toast.success("Proyecto guardado");
          }}
        />
      )}
      <AlertDialog open={removing != null} onOpenChange={(open) => !open && setRemoving(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Borrar «{removing?.name}»?</AlertDialogTitle>
            <AlertDialogDescription>{deletionWarning(removing ? (summaries.data?.get(removing.id!)?.versions ?? 0) : 0)}</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction variant="destructive" onClick={() => removing && void remove(removing)}>
              Borrar
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
