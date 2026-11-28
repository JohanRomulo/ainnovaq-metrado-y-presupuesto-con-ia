"use client";

import { ArrowDown, ArrowUp, CircleSlash, CopyX, Ellipsis, FolderPlus, Info, Merge, Pencil, Search, Split, Trash2 } from "lucide-react";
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
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { Notice } from "@/components/notice";
import { Input } from "@/components/ui/input";
import { n2 } from "@/lib/format";

import { type BudgetActions, useBudgetActions } from "../actions";
import { reveal } from "../reveal";
import { useBudgetStore } from "../store";
import type { Budget, BudgetChapter, BudgetIndex, BudgetItem, PendingSuggestion } from "../types";
import { useStep } from "./sheet-dnd";

export const REASONS = ["Lo provee el cliente", "No va en esta obra", "Se contrata aparte", "Ya está en otra partida"];

export function mergeProblem(rows: BudgetItem[]): string | null {
  if (rows.length < 2) return "Marca con Ctrl + clic al menos dos filas";
  if (rows.some((r) => r.origin !== "TAKEOFF")) return "Solo se juntan filas que vienen del metrado";
  if (new Set(rows.map((r) => r.workItemId)).size > 1) return "Solo se juntan filas de la misma partida del catálogo";
  return null;
}

export function markedRows(index: BudgetIndex): BudgetItem[] {
  return [...useBudgetStore.getState().marked].map((id) => index.items.get(id)).filter((i): i is BudgetItem => !!i);
}

export async function mergeMarked(actions: BudgetActions, index: BudgetIndex) {
  const { item, marked } = useBudgetStore.getState();
  const rows = markedRows(index);
  if (item != null && marked.has(item)) rows.sort((a) => (a.id === item ? -1 : 0));
  const problem = mergeProblem(rows);
  if (problem) {
    toast.info(problem);
    return;
  }
  const after = await actions.merge(rows);
  if (after) {
    useBudgetStore.setState({ marked: new Set() });
    useBudgetStore.getState().chooseItem(rows[0].id);
  }
}

export function ReasonDialog({ open, onOpenChange, title, onConfirm }: { open: boolean; onOpenChange: (open: boolean) => void; title: string; onConfirm: (reason: string) => void }) {
  const [reason, setReason] = useState("");
  const ok = reason.trim().length > 0;
  const confirm = () => {
    if (!ok) return;
    onConfirm(reason.trim());
    setReason("");
    onOpenChange(false);
  };
  return (
    <AlertDialog open={open} onOpenChange={onOpenChange}>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>{title}</AlertDialogTitle>
          <AlertDialogDescription>Queda registrado con la partida y se puede devolver al presupuesto.</AlertDialogDescription>
        </AlertDialogHeader>
        <Input
          autoFocus
          maxLength={500}
          value={reason}
          placeholder="Motivo"
          onChange={(ev) => setReason(ev.target.value)}
          onKeyDown={(ev) => ev.key === "Enter" && confirm()}
        />
        <AlertDialogFooter>
          <AlertDialogCancel>Cancelar</AlertDialogCancel>
          <AlertDialogAction
            disabled={!ok}
            onClick={(ev) => {
              ev.preventDefault();
              confirm();
            }}
          >
            Excluir
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}

function ReasonItems({ onReason, onOther }: { onReason: (reason: string) => void; onOther: () => void }) {
  return (
    <>
      {REASONS.map((r) => (
        <DropdownMenuItem key={r} onSelect={() => onReason(r)}>
          <CircleSlash />
          {r}
        </DropdownMenuItem>
      ))}
      <DropdownMenuItem onSelect={onOther}>
        <Pencil />
        Otro motivo…
      </DropdownMenuItem>
    </>
  );
}

const Trigger = ({ title, label }: { title: string; label?: string }) => (
  <DropdownMenuTrigger asChild>
    {label ? (
      <Button variant="outline" size="sm" title={title} onClick={(ev) => ev.stopPropagation()}>
        <CircleSlash />
        {label}
      </Button>
    ) : (
      <Button variant="ghost" size="icon-xs" title={title} onClick={(ev) => ev.stopPropagation()}>
        <Ellipsis />
      </Button>
    )}
  </DropdownMenuTrigger>
);

export function ItemMenu({ b, index, i, onlyExclude }: { b: Budget; index: BudgetIndex; i: BudgetItem; onlyExclude?: boolean }) {
  const actions = useBudgetActions(b);
  const step = useStep(b, index);
  const marked = useBudgetStore((s) => s.marked);
  const [other, setOther] = useState(false);
  const canExclude = i.origin !== "MANUAL";
  if (onlyExclude && !canExclude) return null;
  return (
    <>
      <DropdownMenu>
        <Trigger title={onlyExclude ? "Excluir con motivo" : "Acciones de la partida"} label={onlyExclude ? "Excluir…" : undefined} />
        <DropdownMenuContent align="end" className="min-w-[250px]" onClick={(ev) => ev.stopPropagation()}>
          {!onlyExclude && (
            <>
              <DropdownMenuItem onSelect={() => step({ kind: "item", id: i.id }, -1)}>
                <ArrowUp />
                Subir
              </DropdownMenuItem>
              <DropdownMenuItem onSelect={() => step({ kind: "item", id: i.id }, 1)}>
                <ArrowDown />
                Bajar
              </DropdownMenuItem>
              <DropdownMenuSeparator />
            </>
          )}
          {!onlyExclude && i.takeoffItemIds.length > 1 && (
            <DropdownMenuItem onSelect={() => void actions.split(i)}>
              <Split />
              Separar en {i.takeoffItemIds.length} filas
            </DropdownMenuItem>
          )}
          {!onlyExclude && marked.size > 1 && (
            <DropdownMenuItem onSelect={() => void mergeMarked(actions, index)}>
              <Merge />
              Juntar las {marked.size} marcadas
            </DropdownMenuItem>
          )}
          {canExclude && (
            <>
              {!onlyExclude && (i.takeoffItemIds.length > 1 || marked.size > 1) && <DropdownMenuSeparator />}
              <DropdownMenuLabel className="text-xs text-subtle">Excluir con motivo</DropdownMenuLabel>
              <ReasonItems onReason={(r) => void actions.exclude(i, r)} onOther={() => setOther(true)} />
            </>
          )}
          {i.origin === "MANUAL" && (
            <DropdownMenuItem variant="destructive" onSelect={() => void actions.remove(i)}>
              <Trash2 />
              Quitar
            </DropdownMenuItem>
          )}
        </DropdownMenuContent>
      </DropdownMenu>
      <ReasonDialog open={other} onOpenChange={setOther} title="¿Por qué se excluye?" onConfirm={(r) => void actions.exclude(i, r)} />
    </>
  );
}

export function ChapterMenu({ b, index, c }: { b: Budget; index: BudgetIndex; c: BudgetChapter }) {
  const actions = useBudgetActions(b);
  const step = useStep(b, index);
  const { open, chooseChapter, rename } = useBudgetStore();
  const empty = !c.items.length && !c.chapters.length;
  return (
    <DropdownMenu>
      <Trigger title="Acciones del capítulo" />
      <DropdownMenuContent align="end" className="min-w-[230px]" onClick={(ev) => ev.stopPropagation()}>
        <DropdownMenuItem onSelect={() => step({ kind: "chapter", id: c.id }, -1)}>
          <ArrowUp />
          Subir
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={() => step({ kind: "chapter", id: c.id }, 1)}>
          <ArrowDown />
          Bajar
        </DropdownMenuItem>
        <DropdownMenuSeparator />
        <DropdownMenuItem
          onSelect={async () => {
            const id = await actions.addChapter(c);
            if (id != null) {
              open([c.id]);
              rename(id);
            }
          }}
        >
          <FolderPlus />
          Agregar subcapítulo
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={() => rename(c.id)}>
          <Pencil />
          Renombrar
        </DropdownMenuItem>
        <DropdownMenuSeparator />
        <DropdownMenuItem
          variant="destructive"
          disabled={!empty}
          title={empty ? undefined : "Solo se borra un capítulo vacío"}
          onSelect={async () => {
            if (await actions.deleteChapter(c)) chooseChapter(null);
          }}
        >
          <Trash2 />
          {empty ? "Borrar" : "Borrar (tiene partidas)"}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

export function PendingMenu({ b, s }: { b: Budget; s: PendingSuggestion }) {
  const actions = useBudgetActions(b);
  const [other, setOther] = useState(false);
  return (
    <>
      <DropdownMenu>
        <Trigger title="Elegir una partida o descartar la sugerencia" />
        <DropdownMenuContent align="end" className="min-w-[250px]">
          <DropdownMenuItem onSelect={() => choosePending(s)}>
            <Search />
            Elegir una partida del catálogo
          </DropdownMenuItem>
          <DropdownMenuSeparator />
          <DropdownMenuLabel className="text-xs text-subtle">Descartar con motivo</DropdownMenuLabel>
          <ReasonItems onReason={(r) => void actions.discard(s, r)} onOther={() => setOther(true)} />
        </DropdownMenuContent>
      </DropdownMenu>
      <ReasonDialog open={other} onOpenChange={setOther} title="¿Por qué se descarta?" onConfirm={(r) => void actions.discard(s, r)} />
    </>
  );
}

export function choosePending(s: PendingSuggestion) {
  const store = useBudgetStore.getState();
  store.setReplacing(s);
  store.setCatalogSearch(s.description.split(" ")[0] ?? "");
  window.dispatchEvent(new CustomEvent("budget:open-catalog"));
}

export function DuplicateDialog({ b, index }: { b: Budget; index: BudgetIndex }) {
  const { duplicate, setDuplicate } = useBudgetStore();
  const item = duplicate != null ? index.items.get(duplicate) : undefined;
  return (
    <AlertDialog open={item != null} onOpenChange={(open) => !open && setDuplicate(null)}>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle className="flex items-center gap-2">
            <CopyX className="size-5 text-warning" />
            La partida ya está en el presupuesto
          </AlertDialogTitle>
          <AlertDialogDescription asChild>
            <div className="flex flex-col gap-2.5 text-[13px]">
              {item && (
                <p className="text-foreground">
                  <b>{item.name}</b> ya está como ítem <b className="font-mono">{item.number}</b> ({n2(item.quantity)} {item.unit.toLowerCase()}).
                </p>
              )}
              <Notice tone="info" icon={Info}>
                Una partida del catálogo va una sola vez. Para sumar más, cambia su cantidad; si sale del metrado, la cantidad es la del metrado aprobado.
              </Notice>
            </div>
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>Cancelar</AlertDialogCancel>
          <AlertDialogAction
            autoFocus
            onClick={() => {
              if (item) reveal(b, { kind: "item", id: item.id });
              setDuplicate(null);
            }}
          >
            Ir a la partida
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
