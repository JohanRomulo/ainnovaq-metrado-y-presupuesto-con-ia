"use client";

import { useQueryClient } from "@tanstack/react-query";
import { ChevronDown, LoaderCircle, Trash2 } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { toast } from "sonner";

import {
  AlertDialog,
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
  DropdownMenuSub,
  DropdownMenuSubContent,
  DropdownMenuSubTrigger,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { api, unwrap } from "@/lib/api/client";
import { DISCIPLINES } from "@/lib/classes";

import { VIEW_ROLES } from "../takeoff/labels";
import { type Discipline, type SheetDetails, sheetsKey, type ViewDetails, type ViewRole } from "./data";
import { elementsIn } from "./sheet-actions";

const SURE = 0.9;

type Marks = { sheets: Set<number>; views: Set<number> };
type Kind = "sheet" | "view";

const empty = (): Marks => ({ sheets: new Set(), views: new Set() });

export type SheetMark = "none" | "some" | "all";

export function useSheetSelection(sheets: SheetDetails[]) {
  const [stored, setMarks] = useState<Marks>(empty);
  const anchor = useRef<{ kind: Kind; id: number } | null>(null);

  const viewsOf = (s: SheetDetails) => (s.views ?? []).map((v) => v.id!);
  const sheetIds = sheets.map((s) => s.id!);
  const viewIds = sheets.flatMap(viewsOf);
  const sheetOfView = new Map(sheets.flatMap((s) => viewsOf(s).map((v) => [v, s] as const)));

  const liveSheets = new Set(sheetIds);
  const liveViews = new Set(viewIds);
  const marks: Marks = {
    sheets: new Set([...stored.sheets].filter((id) => liveSheets.has(id))),
    views: new Set([...stored.views].filter((id) => liveViews.has(id))),
  };

  const sheetMark = (s: SheetDetails): SheetMark => {
    if (marks.sheets.has(s.id!)) return "all";
    return viewsOf(s).some((v) => marks.views.has(v)) ? "some" : "none";
  };

  const apply = (m: Marks, kind: Kind, id: number, on: boolean) => {
    if (kind === "sheet") {
      const s = sheets.find((x) => x.id === id);
      if (!s) return;
      if (on) m.sheets.add(id);
      else m.sheets.delete(id);
      viewsOf(s).forEach((v) => (on ? m.views.add(v) : m.views.delete(v)));
      return;
    }
    if (on) m.views.add(id);
    else {
      m.views.delete(id);
      const s = sheetOfView.get(id);
      if (s) m.sheets.delete(s.id!);
    }
  };

  const toggle = (kind: Kind, id: number, range: boolean) => {
    const on = kind === "sheet" ? !marks.sheets.has(id) : !marks.views.has(id);
    const next = { sheets: new Set(marks.sheets), views: new Set(marks.views) };
    const list = kind === "sheet" ? sheetIds : viewIds;
    const from = range && anchor.current?.kind === kind ? list.indexOf(anchor.current.id) : -1;
    const to = list.indexOf(id);
    if (from >= 0 && to >= 0) {
      for (let i = Math.min(from, to); i <= Math.max(from, to); i++) apply(next, kind, list[i], on);
    } else apply(next, kind, id, on);
    anchor.current = { kind, id };
    setMarks(next);
  };

  const addViews = (pass: (v: ViewDetails, s: SheetDetails) => boolean) => {
    const next = { sheets: new Set(marks.sheets), views: new Set(marks.views) };
    sheets.forEach((s) => (s.views ?? []).forEach((v) => pass(v, s) && next.views.add(v.id!)));
    setMarks(next);
  };

  const all = () => {
    const next = empty();
    sheets.forEach((s) => apply(next, "sheet", s.id!, true));
    setMarks(next);
  };

  const invert = () => {
    const next = empty();
    sheets.forEach((s) => {
      const mark = sheetMark(s);
      if (mark === "none") apply(next, "sheet", s.id!, true);
      else if (mark === "some") viewsOf(s).forEach((v) => !marks.views.has(v) && next.views.add(v));
    });
    setMarks(next);
  };

  const removedSheets = sheets.filter((s) => marks.sheets.has(s.id!));
  const removedViews = sheets.filter((s) => !marks.sheets.has(s.id!)).flatMap((s) => (s.views ?? []).filter((v) => marks.views.has(v.id!)));
  const viewsWithSheets = removedSheets.reduce((n, s) => n + (s.views?.length ?? 0), 0);
  const elements = removedSheets.reduce((n, s) => n + elementsIn(s), 0) + removedViews.reduce((n, v) => n + elementsIn(v), 0);

  return {
    sheetMark,
    viewMarked: (id: number) => marks.views.has(id),
    toggle,
    all,
    none: () => setMarks(empty()),
    invert,
    doubtful: () => addViews((v) => v.confidence != null && v.confidence < SURE),
    byRole: (role: ViewRole) => addViews((v) => (v.role ?? "OTHER") === role),
    byDiscipline: (discipline: Discipline) => {
      const next = { sheets: new Set(marks.sheets), views: new Set(marks.views) };
      sheets.filter((s) => s.discipline === discipline).forEach((s) => apply(next, "sheet", s.id!, true));
      setMarks(next);
    },
    removedSheets,
    removedViews,
    viewsWithSheets,
    elements,
    count: removedSheets.length + removedViews.length,
    total: { sheets: sheetIds.length, views: viewIds.length },
  };
}

export type SheetSelection = ReturnType<typeof useSheetSelection>;

export function MarkBox({ mark, label, onToggle }: { mark: SheetMark | boolean; label: string; onToggle: (range: boolean) => void }) {
  const ref = useRef<HTMLInputElement>(null);
  const state = mark === true ? "all" : mark === false ? "none" : mark;
  useEffect(() => {
    if (ref.current) ref.current.indeterminate = state === "some";
  }, [state]);
  return (
    <input
      ref={ref}
      type="checkbox"
      className="size-4 shrink-0 cursor-pointer accent-destructive"
      aria-label={label}
      title={`${label} (Shift + clic para un rango)`}
      checked={state === "all"}
      onChange={() => {}}
      onClick={(ev) => {
        ev.stopPropagation();
        onToggle(ev.shiftKey);
      }}
    />
  );
}

const plural = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`;

export function SelectionBar({ setId, selection, onRemoved }: { setId: number; selection: SheetSelection; onRemoved: () => void }) {
  const queryClient = useQueryClient();
  const [asking, setAsking] = useState(false);
  const [busy, setBusy] = useState(false);
  const s = selection;
  const everything = s.removedSheets.length === s.total.sheets && s.total.sheets > 0;

  const what = [
    s.removedSheets.length ? plural(s.removedSheets.length, "lámina", "láminas") : "",
    s.removedViews.length ? plural(s.removedViews.length, "vista", "vistas") : "",
  ]
    .filter(Boolean)
    .join(" y ");

  const remove = async () => {
    setBusy(true);
    const withElements = s.elements > 0;
    const failed: string[] = [];
    for (const sheet of s.removedSheets) {
      try {
        await unwrap(api.DELETE("/api/sheets/{id}", { params: { path: { id: sheet.id! }, query: { withElements } } }));
      } catch {
        failed.push(sheet.code || sheet.name || `lámina ${sheet.id}`);
      }
    }
    for (const view of s.removedViews) {
      try {
        await unwrap(api.DELETE("/api/drawing-views/{id}", { params: { path: { id: view.id! }, query: { withElements } } }));
      } catch {
        failed.push(view.title || `vista ${view.id}`);
      }
    }
    await queryClient.invalidateQueries({ queryKey: sheetsKey(setId) });
    setBusy(false);
    setAsking(false);
    const done = s.count - failed.length;
    if (failed.length) toast.error(`No se pudieron quitar ${failed.length} de ${s.count}: ${failed.slice(0, 5).join(", ")}${failed.length > 5 ? "…" : ""}`);
    else toast.success(`Se quitaron ${what}`);
    if (done > 0 && withElements) toast.info("Se quitaron sus elementos procesados: procesa de nuevo al confirmar las láminas");
    s.none();
    onRemoved();
  };

  return (
    <div className="sticky top-0 z-10 flex flex-wrap items-center gap-2 rounded-xl border bg-card/95 px-3 py-2 backdrop-blur">
      <label className="flex cursor-pointer items-center gap-2 text-[13px]">
        <MarkBox mark={everything ? "all" : s.count ? "some" : "none"} label="Marcar todas las láminas" onToggle={() => (everything ? s.none() : s.all())} />
        Todas
      </label>
      <Button variant="ghost" size="sm" onClick={s.invert} disabled={!s.total.sheets} title="Lo marcado se conserva y se marca lo demás">
        Invertir
      </Button>
      <Button variant="ghost" size="sm" onClick={s.none} disabled={!s.count}>
        Ninguna
      </Button>
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="ghost" size="sm" disabled={!s.total.sheets}>
            Seleccionar…
            <ChevronDown />
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="start" className="min-w-[240px]">
          <DropdownMenuLabel className="text-xs text-subtle">Se suman a lo marcado</DropdownMenuLabel>
          <DropdownMenuItem onSelect={s.doubtful}>Vistas con confianza menor a 90 %</DropdownMenuItem>
          <DropdownMenuSub>
            <DropdownMenuSubTrigger>Vistas de un rol</DropdownMenuSubTrigger>
            <DropdownMenuSubContent>
              {Object.entries(VIEW_ROLES).map(([k, v]) => (
                <DropdownMenuItem key={k} onSelect={() => s.byRole(k as ViewRole)}>
                  {v}
                </DropdownMenuItem>
              ))}
            </DropdownMenuSubContent>
          </DropdownMenuSub>
          <DropdownMenuSub>
            <DropdownMenuSubTrigger>Láminas de una especialidad</DropdownMenuSubTrigger>
            <DropdownMenuSubContent>
              {Object.entries(DISCIPLINES).map(([k, v]) => (
                <DropdownMenuItem key={k} onSelect={() => s.byDiscipline(k as Discipline)}>
                  {v}
                </DropdownMenuItem>
              ))}
            </DropdownMenuSubContent>
          </DropdownMenuSub>
          <DropdownMenuSeparator />
          <DropdownMenuItem onSelect={s.invert}>Invertir la selección</DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
      <span className="min-w-0 flex-1 text-[12.5px] text-subtle">
        {s.count ? `Para quitar: ${what}` : `Marca lo que la IA encontró de más: ${s.total.sheets} láminas, ${s.total.views} vistas`}
      </span>
      <Button variant="destructive" size="sm" disabled={!s.count || busy} onClick={() => setAsking(true)}>
        {busy ? <LoaderCircle className="spinning" /> : <Trash2 />}
        Quitar seleccionadas
      </Button>
      <AlertDialog open={asking} onOpenChange={(open) => !busy && setAsking(open)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Quitar {what}?</AlertDialogTitle>
            <AlertDialogDescription>
              {s.viewsWithSheets > 0 && `Con las láminas se van también sus ${plural(s.viewsWithSheets, "vista", "vistas")}. `}
              {everything && "No queda ninguna lámina: el plano se procesará como una sola vista. "}
              {s.elements > 0
                ? `Tienen ${s.elements} elementos ya procesados: se borran y el metrado se recalcula. Procesa de nuevo para que la IA los ubique en las láminas corregidas.`
                : "Todavía no tienen elementos procesados."}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={busy}>Cancelar</AlertDialogCancel>
            <Button variant="destructive" disabled={busy} onClick={() => void remove()}>
              {busy && <LoaderCircle className="spinning" />}
              Quitar
            </Button>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}
