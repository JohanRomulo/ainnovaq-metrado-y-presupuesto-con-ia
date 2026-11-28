"use client";

import { useQueryClient } from "@tanstack/react-query";
import { Info, LoaderCircle } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";

import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Dialog, DialogBody, DialogClose, DialogContent, DialogFooter, DialogHeader } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";
import { useSession } from "@/lib/session";

import { type Project, PROJECT_TYPES, type ProjectType, useActiveUsers, useClients } from "../data";

const field = "h-8 w-full rounded-md border bg-background px-2 text-[13px] text-foreground";

export function ProjectDialog({
  open,
  onOpenChange,
  project,
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  project?: Project;
  onSaved: (p: Project) => void;
}) {
  const queryClient = useQueryClient();
  const { isAdmin } = useSession();
  const clients = useClients();
  const users = useActiveUsers(isAdmin && open);
  const [name, setName] = useState(project?.name ?? "");
  const [clientId, setClientId] = useState<number | "">(project?.clientId ?? "");
  const [type, setType] = useState<ProjectType>(project?.type ?? "MULTI_FAMILY");
  const [responsible, setResponsible] = useState<number | "">(project?.responsibleUserId ?? "");
  const [busy, setBusy] = useState(false);

  const problem = !name.trim() ? "Escribe el nombre" : clientId === "" ? "Elige el cliente" : null;

  const save = async () => {
    setBusy(true);
    try {
      const body = { name: name.trim(), clientId: clientId as number, type, responsibleUserId: responsible === "" ? undefined : responsible };
      const saved = project
        ? await unwrap(api.PUT("/api/projects/{id}", { params: { path: { id: project.id! } }, body }))
        : await unwrap(api.POST("/api/projects", { body }));
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["projects"] }),
        queryClient.invalidateQueries({ queryKey: ["project-summaries"] }),
        queryClient.invalidateQueries({ queryKey: ["dashboard"] }),
        project && queryClient.invalidateQueries({ queryKey: ["project", project.id] }),
      ]);
      onSaved(saved);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader title={project ? "Editar proyecto" : "Nuevo proyecto"} />
        <DialogBody>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Nombre
            <Input autoFocus value={name} maxLength={150} placeholder="Vivienda multifamiliar…" className="text-foreground" onChange={(ev) => setName(ev.target.value)} />
          </label>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Cliente
            <select className={field} value={clientId} onChange={(ev) => setClientId(ev.target.value ? Number(ev.target.value) : "")}>
              <option value="">{clients.isLoading ? "Cargando…" : "Elegir…"}</option>
              {(clients.data ?? []).map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
            <Link href="/clientes" className="text-xs text-info hover:underline">
              o crea un cliente nuevo
            </Link>
          </label>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Tipo
            <select className={field} value={type} onChange={(ev) => setType(ev.target.value as ProjectType)}>
              {Object.entries(PROJECT_TYPES).map(([k, v]) => (
                <option key={k} value={k}>
                  {v}
                </option>
              ))}
            </select>
            <span className="text-[11.5px]">Se guarda para los reportes; todavía no cambia el metrado.</span>
          </label>
          {isAdmin && (
            <label className="flex flex-col gap-1 text-xs text-subtle">
              Arquitecto responsable
              <select className={field} value={responsible} onChange={(ev) => setResponsible(ev.target.value ? Number(ev.target.value) : "")}>
                <option value="">{project ? "Sin cambio" : "Yo"}</option>
                {(users.data ?? []).map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.name}
                  </option>
                ))}
              </select>
            </label>
          )}
          {project && (
            <Notice tone="info" icon={Info}>
              Si borras un proyecto con planos, se borran también sus metrados y presupuestos.
            </Notice>
          )}
        </DialogBody>
        <DialogFooter>
          {problem && <span className="mr-auto self-center text-xs text-subtle">{problem}</span>}
          <DialogClose asChild>
            <Button variant="outline">Cancelar</Button>
          </DialogClose>
          <Button disabled={!!problem || busy} onClick={() => void save()}>
            {busy && <LoaderCircle className="animate-spin" />}
            {project ? "Guardar" : "Crear y cargar planos"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
