"use client";

import { useQueryClient } from "@tanstack/react-query";
import { LoaderCircle } from "lucide-react";
import { useMemo, useState } from "react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { Dialog, DialogBody, DialogClose, DialogContent, DialogFooter, DialogHeader } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

import { byCode, codeOf, comparableName, type Group, refreshCatalog, UNITS, type WorkItem } from "../data";

const field = "h-8 w-full rounded-md border bg-background px-2 text-[13px] text-foreground";
const CODE = /^[A-Z]{2,5}(\.[0-9]+)+$/;

export function WorkItemDialog({
  item,
  items,
  groups,
  initialGroup,
  onClose,
  onSaved,
}: {
  item?: WorkItem;
  items: WorkItem[];
  groups: Group[];
  initialGroup?: string | null;
  onClose: () => void;
  onSaved: (id: number) => void;
}) {
  const queryClient = useQueryClient();
  const [code, setCode] = useState(item ? codeOf(item) : initialGroup ? `${initialGroup}.` : "");
  const [name, setName] = useState(item?.name ?? "");
  const [unit, setUnit] = useState(item?.unit ?? "M2");
  const [groupId, setGroupId] = useState<number | "">(item?.groupId ?? groups.find((g) => g.code === initialGroup)?.id ?? "");
  const [busy, setBusy] = useState(false);

  const units = useMemo(() => [...new Set([...UNITS, ...items.map((w) => w.unit)])].filter(Boolean), [items]);
  const sortedGroups = useMemo(() => [...groups].sort((a, b) => byCode(a.code, b.code)), [groups]);
  const others = items.filter((w) => w.id !== item?.id);
  const typed = code.trim().toUpperCase();
  const byTypedCode = typed ? others.find((w) => w.internalCode.toUpperCase() === typed || (w.active && w.catalogCode?.toUpperCase() === typed)) : undefined;
  const key = comparableName(name);
  const byName = key ? others.find((w) => w.unit === unit && comparableName(w.name) === key) : undefined;
  const group = groups.find((g) => g.id === groupId);

  const changeCode = (value: string) => {
    setCode(value);
    const upper = value.trim().toUpperCase();
    const under = groups.filter((g) => upper.startsWith(`${g.code}.`)).sort((a, b) => b.code.length - a.code.length)[0];
    if (under) setGroupId(under.id);
  };

  const codeProblem = !typed
    ? "Escribe el código"
    : !CODE.test(typed)
      ? "Un código como OE.2.3.7 (familia y números)"
      : byTypedCode
        ? `Ya existe: ${byTypedCode.name}`
        : group && !typed.startsWith(`${group.code}.`)
          ? `El código debe empezar con ${group.code}.`
          : null;
  const nameProblem = !name.trim() ? "Escribe el nombre" : byName ? `Ya hay una partida con este nombre y unidad (${codeOf(byName)})` : null;
  const problem = codeProblem ?? nameProblem ?? (groupId === "" ? "Elige el grupo" : null);
  const repeated = !!byTypedCode || !!byName;

  const save = async () => {
    setBusy(true);
    try {
      const body = {
        groupId: groupId as number,
        catalogCode: typed,
        internalCode: item && item.internalCode !== item.catalogCode ? item.internalCode : typed,
        name: name.trim(),
        unit,
      };
      const saved = item
        ? await unwrap(api.PUT("/api/catalog/work-items/{id}", { params: { path: { id: item.id } }, body }))
        : await unwrap(api.POST("/api/catalog/work-items", { body }));
      await refreshCatalog(queryClient, saved.id);
      toast.success(item ? "Partida guardada" : "Partida creada");
      onSaved(saved.id ?? 0);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader title={item ? "Editar partida" : "Nueva partida"} />
        <DialogBody>
          <div className="grid grid-cols-[1fr_120px] gap-3">
            <label className="flex flex-col gap-1 text-xs text-subtle">
              Código
              <Input
                autoFocus
                value={code}
                maxLength={30}
                aria-invalid={!!byTypedCode}
                className="font-mono text-foreground"
                onChange={(ev) => changeCode(ev.target.value)}
              />
              <Help error={!!byTypedCode}>{typed && codeProblem}</Help>
            </label>
            <label className="flex flex-col gap-1 text-xs text-subtle">
              Unidad
              <select className={field} value={unit} onChange={(ev) => setUnit(ev.target.value)}>
                {units.map((u) => (
                  <option key={u}>{u}</option>
                ))}
              </select>
            </label>
          </div>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Nombre
            <Input value={name} maxLength={255} aria-invalid={!!byName} className="text-foreground" onChange={(ev) => setName(ev.target.value)} />
            <Help error={!!byName}>{byName && nameProblem}</Help>
          </label>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Grupo
            <select className={field} value={groupId} onChange={(ev) => setGroupId(ev.target.value ? Number(ev.target.value) : "")}>
              <option value="">Elegir…</option>
              {sortedGroups.map((g) => (
                <option key={g.id} value={g.id}>
                  {g.code} · {g.name}
                </option>
              ))}
            </select>
          </label>
        </DialogBody>
        <DialogFooter>
          {problem && <span className="mr-auto self-center text-xs text-subtle">{repeated ? "Corrige el código o el nombre repetido" : problem}</span>}
          <DialogClose asChild>
            <Button variant="outline">Cancelar</Button>
          </DialogClose>
          <Button disabled={!!problem || busy} onClick={() => void save()}>
            {busy && <LoaderCircle className="animate-spin" />}
            {item ? "Guardar" : "Crear partida"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function Help({ error, children }: { error: boolean; children: React.ReactNode }) {
  if (!children) return null;
  return <span className={cn("text-xs", error ? "text-danger" : "text-subtle")}>{children}</span>;
}
