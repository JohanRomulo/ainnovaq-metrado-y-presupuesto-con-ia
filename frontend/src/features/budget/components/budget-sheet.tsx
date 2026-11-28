"use client";

import { ChevronRight, ChevronsDownUp, ChevronsUpDown, CircleSlash, FolderPlus, Layers, RotateCcw, TriangleAlert } from "lucide-react";
import { useState } from "react";

import { Badge } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { money, n2, n4 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useBudgetActions } from "../actions";
import { hasMatch, matches, ORIGINS, share, SHEET_VIEWS, SPECIALTIES, specialtyOf } from "../rules";
import { useBudgetStore } from "../store";
import { exclusionText } from "../texts";
import type { Budget, BudgetChapter, BudgetContext, BudgetIndex, BudgetItem } from "../types";
import { ChapterMenu, ItemMenu, PendingMenu } from "./row-menus";
import { useSheetRow } from "./sheet-dnd";

const COLUMNS = 8;

export function BudgetSheet({ b, index, context }: { b: Budget; index: BudgetIndex; context: BudgetContext }) {
  const { view, closed } = useBudgetStore();
  const search = useBudgetStore((s) => s.search.trim());
  const rows: React.ReactNode[] = [];

  const chapter = (c: BudgetChapter) => {
    if (search && !hasMatch(c, search)) return;
    const open = !closed.has(c.id) || !!search;
    rows.push(<ChapterRow key={`c${c.id}`} b={b} index={index} c={c} open={open} />);
    if (!open) return;
    c.chapters.forEach(chapter);
    for (const i of c.items) if (matches(i, search)) rows.push(<ItemRow key={`i${i.id}`} b={b} index={index} i={i} />);
  };
  for (const c of b.chapters) if (view === "all" || specialtyOf(index, c) === view) chapter(c);

  return (
    <div className="flex h-full min-h-0 flex-col bg-background @container">
      <SheetBar b={b} index={index} />
      <div className="min-h-0 flex-1 overflow-auto">
        <table className="budget-sheet">
          <colgroup>
            <col style={{ width: 150 }} />
            <col />
            <col style={{ width: 54 }} />
            <col style={{ width: 106 }} />
            <col style={{ width: 92 }} />
            <col style={{ width: 124 }} />
            <col style={{ width: 86 }} />
            <col style={{ width: 52 }} />
          </colgroup>
          <thead>
            <tr>
              <th>Ítem</th>
              <th>Descripción</th>
              <th className="num">Und</th>
              <th className="num">Metrado</th>
              <th className="num">P. unit.</th>
              <th className="num">Parcial (S/)</th>
              <th className="num">Origen</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {rows}
            {view === "all" && <PendingRows b={b} />}
            {view === "all" && <ExcludedRows b={b} context={context} />}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function SheetBar({ b, index }: { b: Budget; index: BudgetIndex }) {
  const { view, setView, search, setSearch, closed, setClosed, readOnly, rename, setCenter } = useBudgetStore();
  const actions = useBudgetActions(b, readOnly);
  const folded = closed.size > 0;
  return (
    <div className="flex flex-wrap items-center gap-2 gap-y-1.5 border-b bg-panel px-3 py-2">
      <div className="inline-flex shrink-0 gap-0.5 rounded-lg bg-elevated p-0.5">
        {(["all", ...SHEET_VIEWS] as const).map((v) => (
          <button
            key={v}
            type="button"
            onClick={() => setView(v)}
            className={cn(
              "h-6 rounded-md px-2.5 text-xs font-medium whitespace-nowrap text-muted-foreground",
              view === v && "bg-panel text-foreground shadow-sm",
            )}
          >
            {v === "all" ? "Todo" : SPECIALTIES[v].short}
          </button>
        ))}
      </div>
      <Button
        variant="ghost"
        size="sm"
        title="Plegar o desplegar los capítulos"
        onClick={() => setClosed(folded ? [] : [...index.chapters.values()].filter((c) => c.level >= 2).map((c) => c.id))}
      >
        {folded ? <ChevronsUpDown /> : <ChevronsDownUp />}
        <span className="@max-[900px]:hidden">{folded ? "Desplegar todo" : "Plegar todo"}</span>
      </Button>
      {!readOnly && (
        <Button
          variant="ghost"
          size="sm"
          title="Nuevo capítulo al final"
          disabled={actions.busy}
          onClick={async () => {
            const id = await actions.addChapter(null);
            if (id != null) rename(id);
          }}
        >
          <FolderPlus />
          <span className="@max-[900px]:hidden">Capítulo</span>
        </Button>
      )}
      <Button variant="ghost" size="sm" title="El costo directo de cada piso por capítulo (M.O., MAT., EQU.)" onClick={() => setCenter("floors")}>
        <Layers />
        <span className="@max-[900px]:hidden">Resumen por pisos</span>
      </Button>
      <span className="flex-1" />
      <span className="inline-flex shrink-0 items-center gap-1.5 text-[11.5px] whitespace-nowrap text-subtle @max-[900px]:hidden">
        Origen:
        {Object.values(ORIGINS).map((o) => (
          <Badge key={o.label} tone={o.tone} title={o.title}>
            {o.label}
          </Badge>
        ))}
      </span>
      <Input
        value={search}
        onChange={(ev) => setSearch(ev.target.value)}
        placeholder="Buscar en la hoja"
        className="h-7 w-[170px] min-w-[110px] shrink text-[12.5px]"
      />
    </div>
  );
}

function ChapterRow({ b, index, c, open }: { b: Budget; index: BudgetIndex; c: BudgetChapter; open: boolean }) {
  const { chapter, chooseChapter, toggleClosed, readOnly } = useBudgetStore();
  const { ref: rowRef, handle, zone, dragging } = useSheetRow({ kind: "chapter", id: c.id }, `${c.number} ${c.name}`, readOnly);
  const pct = share(b, c.subtotal);
  return (
    <tr
      ref={rowRef}
      data-key={`chapter:${c.id}`}
      className={cn(
        "chapter",
        `n${Math.min(c.level, 5)}`,
        open && "open",
        chapter === c.id && "chosen",
        zone && `drop-${zone}`,
        dragging && "dragging",
      )}
      onClick={(ev) => {
        if ((ev.target as Element).closest(".actions")) return;
        if ((ev.target as Element).closest(".chevron") || chapter === c.id) toggleClosed(c.id);
        chooseChapter(c.id);
      }}
    >
      <td className="number">
        {handle}
        {c.number}
      </td>
      <td className="name" colSpan={4} title={c.code ? `Código: ${c.code}` : undefined}>
        <ChevronRight className="chevron" />
        {c.name}
      </td>
      <td className="num font-mono">{money(c.subtotal)}</td>
      <td className="num text-[11.5px] font-normal! text-subtle">{pct >= 0.05 ? `${n2(pct)} %` : ""}</td>
      <td className="actions num">{!readOnly && <ChapterMenu b={b} index={index} c={c} />}</td>
    </tr>
  );
}

function ItemRow({ b, index, i }: { b: Budget; index: BudgetIndex; i: BudgetItem }) {
  const { item, marked, chooseItem, toggleMarked, readOnly } = useBudgetStore();
  const { ref: rowRef, handle, zone, dragging } = useSheetRow({ kind: "item", id: i.id }, `${i.number} ${i.name}`, readOnly);
  const origin = ORIGINS[i.origin];
  return (
    <tr
      ref={rowRef}
      data-item={i.id}
      data-key={`item:${i.id}`}
      className={cn("item", item === i.id && "chosen", marked.has(i.id) && "marked", zone && `drop-${zone}`, dragging && "dragging")}
      onClick={(ev) => {
        if ((ev.target as Element).closest(".actions")) return;
        if (ev.ctrlKey || ev.metaKey) toggleMarked(i.id);
        else chooseItem(item === i.id ? null : i.id);
      }}
    >
      <td className="number">
        {handle}
        {i.number}
      </td>
      <td className="name">
        {i.name}
        <span className="code">{i.catalogCode}</span>
      </td>
      <td className="num font-mono">{i.unit}</td>
      <td className="num font-mono">
        <QuantityCell b={b} i={i} />
      </td>
      <td className="num font-mono">{n2(i.unitCost)}</td>
      <td className="num font-mono">{n2(i.subtotal)}</td>
      <td className="num">
        <Badge tone={origin.tone} title={origin.title}>
          {origin.label}
        </Badge>
      </td>
      <td className="actions num">{!readOnly && <ItemMenu b={b} index={index} i={i} />}</td>
    </tr>
  );
}

function QuantityCell({ b, i }: { b: Budget; i: BudgetItem }) {
  const readOnly = useBudgetStore((s) => s.readOnly);
  const editing = useBudgetStore((s) => s.editing === i.id);
  const actions = useBudgetActions(b, readOnly);
  const [typed, setText] = useState<string | null>(null);
  const text = typed ?? (editing ? String(i.quantity).replace(".", ",") : null);
  if (readOnly || i.origin === "TAKEOFF") {
    return <span title={i.origin === "TAKEOFF" ? `${n4(i.quantity)} · sale del metrado aprobado` : n4(i.quantity)}>{n2(i.quantity)}</span>;
  }
  if (text == null) {
    return (
      <button
        type="button"
        className={cn("quantity", i.quantity === 0 && "missing")}
        title={i.quantity === 0 ? "Falta la cantidad: clic para ponerla" : "Clic para cambiar la cantidad"}
        onClick={(ev) => {
          ev.stopPropagation();
          setText(String(i.quantity).replace(".", ","));
        }}
      >
        {n2(i.quantity)}
      </button>
    );
  }
  const commit = (save: boolean) => {
    const value = parseFloat(text.replace(",", "."));
    setText(null);
    if (editing) useBudgetStore.getState().setEditing(null);
    if (save && Number.isFinite(value) && value >= 0 && value !== i.quantity) void actions.quantity(i, value);
  };
  return (
    <input
      autoFocus
      aria-label="Cantidad"
      className="quantity-input"
      value={text}
      inputMode="decimal"
      onClick={(ev) => ev.stopPropagation()}
      onFocus={(ev) => ev.target.select()}
      onChange={(ev) => setText(ev.target.value)}
      onBlur={() => commit(true)}
      onKeyDown={(ev) => {
        if (ev.key === "Enter") commit(true);
        if (ev.key === "Escape") {
          ev.stopPropagation();
          commit(false);
        }
      }}
    />
  );
}

function SectionTitle({ icon, title, count, tone, children }: { icon: React.ReactNode; title: string; count: number; tone?: "warning"; children: React.ReactNode }) {
  return (
    <tr className="section">
      <td colSpan={COLUMNS}>
        <div className="flex flex-wrap items-center gap-2 text-[13px] font-semibold">
          {icon}
          {title}
          <Badge tone={tone}>{count}</Badge>
          <span className="text-xs font-normal text-subtle">{children}</span>
        </div>
      </td>
    </tr>
  );
}

function PendingRows({ b }: { b: Budget }) {
  const readOnly = useBudgetStore((s) => s.readOnly);
  if (!b.pendingSuggestions.length) return null;
  return (
    <>
      <SectionTitle icon={<TriangleAlert className="size-4 text-warning" />} title="Sugerencias pendientes" count={b.pendingSuggestions.length} tone="warning">
        El sistema las propone pero no hay partida en el catálogo o le falta el costo: elige una o descártala.
      </SectionTitle>
      {b.pendingSuggestions.map((s) => (
        <tr key={s.suggestionRuleId} className="pending">
          <td className="number text-subtle" title="Capítulo de la Norma">
            {s.chapterCode}
          </td>
          <td className="name">
            {s.description}
            <span className="text-[11.5px] text-muted-foreground"> · {s.reason === "NOT_IN_CATALOG" ? "no está en el catálogo" : "sin costo unitario"}</span>
          </td>
          <td className="num font-mono">{s.unit}</td>
          <td className="num font-mono">{n2(s.quantity)}</td>
          <td className="num text-subtle">—</td>
          <td className="num text-subtle">—</td>
          <td />
          <td className="actions num">{!readOnly && <PendingMenu b={b} s={s} />}</td>
        </tr>
      ))}
    </>
  );
}

function ExcludedRows({ b, context }: { b: Budget; context: BudgetContext }) {
  const readOnly = useBudgetStore((s) => s.readOnly);
  const actions = useBudgetActions(b, readOnly);
  return (
    <>
      <SectionTitle icon={<CircleSlash className="size-4 text-subtle" />} title="Excluidas" count={b.exclusions.length}>
        {b.exclusions.length ? "No suman al presupuesto; se pueden devolver." : "Ninguna partida excluida. Excluir pide un motivo."}
      </SectionTitle>
      {b.exclusions.map((x) => (
        <tr key={x.id} className="excluded">
          <td className="number">—</td>
          <td className="name" colSpan={6}>
            <span>{exclusionText(x, context)}</span>
            <span className="block text-[11.5px] text-muted-foreground">{x.reason}</span>
          </td>
          <td className="actions num">
            {!readOnly && (
              <Button variant="ghost" size="icon-xs" title="Devolver al presupuesto" disabled={actions.busy} onClick={() => void actions.restore(x)}>
                <RotateCcw />
              </Button>
            )}
          </td>
        </tr>
      ))}
    </>
  );
}
