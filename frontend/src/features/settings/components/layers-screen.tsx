"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Download, LoaderCircle, Pencil, Plus, Trash2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { RoleGate } from "@/components/shell/role-gate";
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
import { download } from "@/lib/download";
import { errorMessage } from "@/lib/messages";

import { ClassLabel, ClassSelect } from "../classes";
import { Field, selectClass, toastError } from "../form";

type Mapping = components["schemas"]["MappingResponse"];
type Scope = NonNullable<Mapping["appliesTo"]>;

const SCOPES: Record<Scope, string> = { LAYER: "Capa", BLOCK: "Bloque", BOTH: "Capa o bloque" };
const KEY = ["layer-block-mappings"];

export function LayersScreen() {
  const queryClient = useQueryClient();
  const mappings = useQuery({ queryKey: KEY, queryFn: () => unwrap(api.GET("/api/catalog/layer-block-mappings")) });
  const [q, setQ] = useState("");
  const [elementClass, setElementClass] = useState("");
  const [editing, setEditing] = useState<Mapping | "new" | null>(null);
  const [removing, setRemoving] = useState<Mapping | null>(null);

  const all = [...(mappings.data ?? [])].sort((a, b) => (a.name ?? "").localeCompare(b.name ?? ""));
  const text = q.trim().toUpperCase();
  const list = all.filter((m) => (!text || (m.name ?? "").toUpperCase().includes(text)) && (!elementClass || m.elementType === elementClass));

  const remove = async (m: Mapping) => {
    try {
      await unwrap(api.DELETE("/api/catalog/layer-block-mappings/{id}", { params: { path: { id: m.id! } } }));
      toast.success(`Patrón ${m.name} borrado`);
      await queryClient.invalidateQueries({ queryKey: KEY });
    } catch (e) {
      toastError(e);
    }
  };

  const exportCsv = async () => {
    try {
      await download("/api/catalog/layer-block-mappings/export", "layer_block_mappings.csv");
    } catch (e) {
      toastError(e);
    }
  };

  return (
    <>
      <TopBar crumbs={["Configuración", "Capas y bloques"]} />
      <Page>
        <RoleGate roles={["ADMINISTRATOR"]}>
          <PageHeader
            title="Capas y bloques"
            text="Si el nombre de la capa o del bloque contiene el patrón, la IA toma esa clase como pista (y como etiqueta para reentrenar)."
            actions={
              <>
                <Button variant="outline" onClick={() => void exportCsv()}>
                  <Download />
                  Exportar CSV para la IA
                </Button>
                <Button onClick={() => setEditing("new")}>
                  <Plus />
                  Nuevo patrón
                </Button>
              </>
            }
          />
          <div className="flex flex-wrap items-center gap-2">
            <Input value={q} placeholder="Buscar patrón" className="h-8 w-[240px] max-w-full text-foreground" onChange={(ev) => setQ(ev.target.value)} />
            <ClassSelect value={elementClass} onChange={setElementClass} empty="Todas las clases" withOther className="w-[220px]!" />
            <span className="text-xs text-subtle">
              {list.length === all.length ? `${all.length} patrones` : `${list.length} de ${all.length} patrones`}
            </span>
          </div>
          {mappings.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
          <div className="overflow-hidden rounded-xl border bg-card">
            <div className="max-h-[64vh] overflow-auto">
              <table className="data-table min-w-[560px] text-[13px]">
                <thead className="sticky top-0 z-[1] bg-card">
                  <tr>
                    <th>Patrón</th>
                    <th>Clase</th>
                    <th>Se busca en</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {list.map((m) => (
                    <tr key={m.id}>
                      <td className="font-mono">
                        <b>{m.name}</b>
                      </td>
                      <td>
                        <ClassLabel code={m.elementType ?? "OTHER"} />
                      </td>
                      <td>
                        <Badge>{SCOPES[m.appliesTo ?? "BOTH"]}</Badge>
                      </td>
                      <td className="num whitespace-nowrap">
                        <Button variant="ghost" size="icon-xs" title="Editar" onClick={() => setEditing(m)}>
                          <Pencil />
                        </Button>
                        <Button variant="ghost" size="icon-xs" title="Borrar" onClick={() => setRemoving(m)}>
                          <Trash2 />
                        </Button>
                      </td>
                    </tr>
                  ))}
                  {mappings.data && !list.length && (
                    <tr>
                      <td colSpan={4} className="py-8 text-center text-subtle">
                        Ningún patrón con esos filtros
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </RoleGate>
      </Page>
      {editing && <MappingDialog mapping={editing === "new" ? undefined : editing} all={all} onClose={() => setEditing(null)} />}
      <AlertDialog open={removing != null} onOpenChange={(open) => !open && setRemoving(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Borrar el patrón {removing?.name}?</AlertDialogTitle>
            <AlertDialogDescription>Los planos que se procesen después ya no tendrán esta pista. Si ya se usó en elementos identificados, no se borra.</AlertDialogDescription>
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

function MappingDialog({ mapping, all, onClose }: { mapping?: Mapping; all: Mapping[]; onClose: () => void }) {
  const queryClient = useQueryClient();
  const [name, setName] = useState(mapping?.name ?? "");
  const [elementType, setElementType] = useState(mapping?.elementType ?? "WALL");
  const [appliesTo, setAppliesTo] = useState<Scope>(mapping?.appliesTo ?? "BOTH");
  const [busy, setBusy] = useState(false);

  const pattern = name.trim().toUpperCase();
  const repeated = all.find((m) => m.id !== mapping?.id && (m.name ?? "").toUpperCase() === pattern);
  const problem = !pattern ? "Escribe el patrón" : repeated ? `Ya existe el patrón ${repeated.name}` : null;

  const save = async () => {
    setBusy(true);
    try {
      const body = { name: pattern, elementType, appliesTo, workItemId: mapping?.workItemId };
      if (mapping) await unwrap(api.PUT("/api/catalog/layer-block-mappings/{id}", { params: { path: { id: mapping.id! } }, body }));
      else await unwrap(api.POST("/api/catalog/layer-block-mappings", { body }));
      await queryClient.invalidateQueries({ queryKey: KEY });
      toast.success(mapping ? "Patrón guardado" : "Patrón creado");
      onClose();
    } catch (e) {
      toastError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader title={mapping ? "Editar patrón" : "Nuevo patrón"} />
        <DialogBody>
          <Field label="Patrón (parte del nombre de la capa o del bloque)" help={repeated && problem} error>
            <Input autoFocus value={name} maxLength={100} placeholder="A-MURO" aria-invalid={!!repeated} className="font-mono text-foreground" onChange={(ev) => setName(ev.target.value)} />
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Clase">
              <ClassSelect value={elementType} onChange={setElementType} withOther />
            </Field>
            <Field label="Se busca en">
              <select className={selectClass} value={appliesTo} onChange={(ev) => setAppliesTo(ev.target.value as Scope)}>
                {Object.entries(SCOPES).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v}
                  </option>
                ))}
              </select>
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
            {mapping ? "Guardar" : "Crear patrón"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
