"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { LoaderCircle, Pencil, Trash2, UserPlus } from "lucide-react";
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
import { Dialog, DialogBody, DialogClose, DialogContent, DialogFooter, DialogHeader } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { errorMessage } from "@/lib/messages";

import { Field, selectClass, toastError } from "../form";

type Client = components["schemas"]["ClientResponse"];
type DocType = "RUC" | "DNI";

export function validRuc(ruc: string): boolean {
  if (!/^(10|15|16|17|20)\d{9}$/.test(ruc)) return false;
  const weights = [5, 4, 3, 2, 7, 6, 5, 4, 3, 2];
  const sum = weights.reduce((a, w, i) => a + w * Number(ruc[i]), 0);
  const d = 11 - (sum % 11);
  return (d === 10 ? 0 : d === 11 ? 1 : d) === Number(ruc[10]);
}

const docType = (document: string | undefined): DocType => (document?.length === 8 ? "DNI" : "RUC");

function useProjectCounts() {
  return useQuery({
    queryKey: ["projects", "count-by-client"],
    queryFn: async () => {
      const page = (n: number) => unwrap(api.GET("/api/projects", { params: { query: { page: n, size: 100 } } }));
      const first = await page(0);
      const rest = await Promise.all(Array.from({ length: Math.max(0, (first.totalPages ?? 1) - 1) }, (_, k) => page(k + 1)));
      const counts = new Map<number, number>();
      for (const p of [first, ...rest].flatMap((x) => x.content ?? [])) counts.set(p.clientId!, (counts.get(p.clientId!) ?? 0) + 1);
      return counts;
    },
  });
}

export function ClientsScreen() {
  const queryClient = useQueryClient();
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<Client | "new" | null>(null);
  const [removing, setRemoving] = useState<Client | null>(null);
  const clients = useQuery({
    queryKey: ["clients", q, page],
    placeholderData: (previous) => previous,
    queryFn: () => unwrap(api.GET("/api/clients", { params: { query: { q: q.trim() || undefined, page, size: 50 } } })),
  });
  const counts = useProjectCounts();
  const rows = clients.data?.content ?? [];
  const pages = clients.data?.totalPages ?? 1;

  const refresh = () => Promise.all(["clients", "clients-all"].map((k) => queryClient.invalidateQueries({ queryKey: [k] })));
  const remove = async (c: Client) => {
    try {
      await unwrap(api.DELETE("/api/clients/{id}", { params: { path: { id: c.id! } } }));
      toast.success("Cliente borrado");
      await refresh();
    } catch (e) {
      toastError(e);
    }
  };

  return (
    <>
      <TopBar crumbs={["Clientes"]} />
      <Page>
        <PageHeader
          title="Clientes"
          text="Personas (DNI) o empresas (RUC) para las que se hacen los proyectos."
          actions={
            <Button onClick={() => setEditing("new")}>
              <UserPlus />
              Nuevo cliente
            </Button>
          }
        />
        <Input
          value={q}
          placeholder="Buscar por nombre, DNI o RUC"
          className="h-8 w-[300px] max-w-full text-foreground"
          onChange={(ev) => {
            setQ(ev.target.value);
            setPage(0);
          }}
        />
        {clients.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
        <div className="overflow-x-auto rounded-xl border bg-card">
          <table className="data-table min-w-[760px] text-[13px]">
            <thead>
              <tr>
                <th>Cliente</th>
                <th>Documento</th>
                <th>Correo</th>
                <th>Teléfono</th>
                <th className="num">Proyectos</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {rows.map((c) => {
                const n = counts.data?.get(c.id!) ?? 0;
                return (
                  <tr key={c.id}>
                    <td>
                      <b>{c.name}</b>
                    </td>
                    <td className="font-mono whitespace-nowrap">
                      <Badge>{docType(c.identityDocument)}</Badge> {c.identityDocument}
                    </td>
                    <td className="break-all">{c.email || "—"}</td>
                    <td className="font-mono whitespace-nowrap">{c.phone || "—"}</td>
                    <td className="num">{counts.data ? n : "…"}</td>
                    <td className="num whitespace-nowrap">
                      <Button variant="ghost" size="icon-xs" title="Editar" onClick={() => setEditing(c)}>
                        <Pencil />
                      </Button>
                      <Button
                        variant="ghost"
                        size="icon-xs"
                        title={n ? "No se borra: tiene proyectos" : "Borrar"}
                        disabled={!counts.data || n > 0}
                        onClick={() => setRemoving(c)}
                      >
                        <Trash2 />
                      </Button>
                    </td>
                  </tr>
                );
              })}
              {clients.data && !rows.length && (
                <tr>
                  <td colSpan={6} className="py-8 text-center text-subtle">
                    {q ? "Ningún cliente con esa búsqueda" : "Todavía no hay clientes"}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
          <div className="flex items-center justify-end gap-2 border-t px-3 py-2 text-xs text-subtle">
            {clients.data?.totalElements ?? 0} clientes · página {page + 1} de {Math.max(1, pages)}
            <Button variant="outline" size="xs" disabled={page === 0} onClick={() => setPage((n) => n - 1)}>
              Anterior
            </Button>
            <Button variant="outline" size="xs" disabled={page + 1 >= pages} onClick={() => setPage((n) => n + 1)}>
              Siguiente
            </Button>
          </div>
        </div>
      </Page>
      {editing && (
        <ClientDialog
          client={editing === "new" ? undefined : editing}
          onClose={() => setEditing(null)}
          onSaved={async () => {
            setEditing(null);
            await refresh();
          }}
        />
      )}
      <AlertDialog open={removing != null} onOpenChange={(open) => !open && setRemoving(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Borrar «{removing?.name}»?</AlertDialogTitle>
            <AlertDialogDescription>No tiene proyectos, así que no se pierde nada más.</AlertDialogDescription>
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

function ClientDialog({ client, onClose, onSaved }: { client?: Client; onClose: () => void; onSaved: () => void }) {
  const [type, setType] = useState<DocType>(docType(client?.identityDocument));
  const [number, setNumber] = useState(client?.identityDocument ?? "");
  const [name, setName] = useState(client?.name ?? "");
  const [email, setEmail] = useState(client?.email ?? "");
  const [phone, setPhone] = useState(client?.phone ?? "");
  const [busy, setBusy] = useState(false);

  const n = number.trim();
  const docOk = type === "DNI" ? /^\d{8}$/.test(n) : validRuc(n);
  const docHelp = !n ? undefined : docOk ? (type === "RUC" ? "RUC válido" : "DNI válido") : type === "DNI" ? "El DNI tiene 8 dígitos" : "El RUC tiene 11 dígitos y su dígito verificador debe coincidir";
  const emailOk = !email.trim() || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim());
  const problem = !docOk ? "Revisa el documento" : !name.trim() ? "Escribe el nombre" : !emailOk ? "El correo no es válido" : null;

  const save = async () => {
    setBusy(true);
    try {
      const body = { name: name.trim(), identityDocument: n, email: email.trim() || undefined, phone: phone.trim() || undefined };
      if (client) await unwrap(api.PUT("/api/clients/{id}", { params: { path: { id: client.id! } }, body }));
      else await unwrap(api.POST("/api/clients", { body }));
      toast.success(client ? "Cliente guardado" : "Cliente creado");
      onSaved();
    } catch (e) {
      toastError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader title={client ? "Editar cliente" : "Nuevo cliente"} />
        <DialogBody>
          <div className="grid grid-cols-[120px_minmax(0,1fr)] gap-3">
            <Field label="Documento">
              <select className={selectClass} value={type} onChange={(ev) => setType(ev.target.value as DocType)}>
                <option>RUC</option>
                <option>DNI</option>
              </select>
            </Field>
            <Field label="Número" help={docHelp} error={!docOk}>
              <Input
                autoFocus
                value={number}
                inputMode="numeric"
                maxLength={type === "DNI" ? 8 : 11}
                aria-invalid={!!n && !docOk}
                className="font-mono text-foreground"
                onChange={(ev) => setNumber(ev.target.value.replace(/\D/g, ""))}
              />
            </Field>
          </div>
          <Field label="Nombre o razón social">
            <Input value={name} maxLength={150} placeholder="Nombre del cliente" className="text-foreground" onChange={(ev) => setName(ev.target.value)} />
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Correo" help={emailOk ? undefined : "El correo no es válido"} error>
              <Input value={email} maxLength={254} aria-invalid={!emailOk} className="text-foreground" onChange={(ev) => setEmail(ev.target.value)} />
            </Field>
            <Field label="Teléfono">
              <Input value={phone} maxLength={20} className="font-mono text-foreground" onChange={(ev) => setPhone(ev.target.value)} />
            </Field>
          </div>
        </DialogBody>
        <DialogFooter>
          {problem && <span className="mr-auto self-center text-xs text-subtle">{problem}</span>}
          <DialogClose asChild>
            <Button variant="outline">Cancelar</Button>
          </DialogClose>
          <Button disabled={!!problem || busy} onClick={() => void save()}>
            {busy && <LoaderCircle className="animate-spin" />}
            {client ? "Guardar" : "Crear cliente"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
