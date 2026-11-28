"use client";

import { useDraggable } from "@dnd-kit/core";
import { Check, CornerDownRight, Plus, Search, X } from "lucide-react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { n2 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { reveal } from "../reveal";
import { type CatalogItem, useCatalog } from "../sources";
import { useBudgetStore } from "../store";
import type { Budget, BudgetIndex, BudgetItem } from "../types";
import { useAddFromCatalog } from "../use-add";

const SHOWN_PER_GROUP = 6;
const SHOWN_SEARCHING = 40;

const groupOf = (code: string) => code.split(".").slice(0, 3).join(".");

export function CatalogPanel({ b, index }: { b: Budget; index: BudgetIndex }) {
  const catalog = useCatalog();
  const { catalogSearch, setCatalogSearch, replacing, setReplacing, readOnly } = useBudgetStore();
  const add = useAddFromCatalog(b, index);
  const inBudget = new Map<number, BudgetItem>();
  for (const i of index.items.values()) if (!inBudget.has(i.workItemId)) inBudget.set(i.workItemId, i);

  const q = catalogSearch.trim().toLowerCase();
  const list = (catalog.data?.items ?? []).filter((w) => !q || w.name.toLowerCase().includes(q) || w.catalogCode.toLowerCase().includes(q));
  const groups = new Map<string, CatalogItem[]>();
  for (const w of list) {
    const g = groupOf(w.catalogCode);
    groups.set(g, [...(groups.get(g) ?? []), w]);
  }

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <div className="flex h-[38px] shrink-0 items-center gap-2 border-b pr-9 pl-3 min-[1151px]:pr-2">
        <span className="flex-1 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">Catálogo de partidas</span>
        <span className="text-[11px] text-subtle">{catalog.data ? `${catalog.data.items.length} partidas` : ""}</span>
      </div>
      <div className="border-b px-2.5 py-2">
        <Input data-catalog-search value={catalogSearch} onChange={(ev) => setCatalogSearch(ev.target.value)} placeholder="Buscar por código o nombre" className="h-8 text-[12.5px]" />
        {replacing ? (
          <div className="mt-2 flex items-start gap-2 rounded-md border border-warning-border bg-warning-bg px-2 py-1.5 text-[11.5px]">
            <Search className="mt-0.5 size-3.5 shrink-0" />
            <span className="flex-1">
              Elige la partida para <b>{replacing.description}</b> ({n2(replacing.quantity)} {replacing.unit.toLowerCase()}): con <Plus className="inline size-3" /> o
              arrastrándola a la hoja.
            </span>
            <Button variant="ghost" size="icon-xs" title="Cancelar" onClick={() => setReplacing(null)}>
              <X />
            </Button>
          </div>
        ) : (
          <div className="mt-1.5 text-[11px] text-subtle">
            Arrastra una partida a la hoja y suéltala entre dos filas para dejarla ahí. Las que ya están en el presupuesto no se repiten.
          </div>
        )}
      </div>
      <div className="min-h-0 flex-1 overflow-y-auto px-1.5 pt-1 pb-2">
        {catalog.isLoading && <div className="p-5 text-center text-subtle">Cargando el catálogo…</div>}
        {catalog.data && !list.length && <div className="p-5 text-center text-subtle">Nada con «{catalogSearch}»</div>}
        {[...groups].map(([g, items]) => (
          <div key={g}>
            <div className="px-1.5 pt-2.5 pb-1 text-[11px] font-semibold tracking-[.04em] text-subtle uppercase">{catalog.data?.groupNames.get(g) || g}</div>
            {items.slice(0, q ? SHOWN_SEARCHING : SHOWN_PER_GROUP).map((w) => (
              <CatalogRow key={w.id} b={b} w={w} used={inBudget.get(w.id)} readOnly={readOnly} onAdd={() => void add(w, null)} />
            ))}
            {items.length > (q ? SHOWN_SEARCHING : SHOWN_PER_GROUP) && (
              <div className="px-2 pt-0.5 pb-1.5 text-[11.5px] text-subtle">
                y {items.length - (q ? SHOWN_SEARCHING : SHOWN_PER_GROUP)} más · busca para verlas
              </div>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}

function CatalogRow({ b, w, used, readOnly, onAdd }: { b: Budget; w: CatalogItem; used: BudgetItem | undefined; readOnly: boolean; onAdd: () => void }) {
  const canAdd = !used && w.cost != null && !readOnly;
  const { setNodeRef, listeners, attributes, isDragging } = useDraggable({
    id: `catalog:${w.id}`,
    data: { dragged: { kind: "catalog", workItemId: w.id }, label: `${w.catalogCode} ${w.name}`, item: w },
    disabled: !canAdd,
  });
  return (
    <div
      ref={setNodeRef}
      {...(canAdd ? { ...listeners, ...attributes } : {})}
      title={used ? "Ya está en el presupuesto" : w.cost == null ? "Sin costo unitario: no se puede presupuestar" : "Arrastra a la hoja"}
      className={cn(
        "grid grid-cols-[minmax(0,1fr)_auto] gap-x-2 gap-y-0.5 rounded-md border border-transparent py-1.5 pr-1.5 pl-2",
        canAdd && "cursor-grab hover:border-border hover:bg-elevated",
        used && "opacity-75",
        isDragging && "opacity-40",
      )}
    >
      <span className="font-mono text-[11px] text-subtle">{w.catalogCode}</span>
      <span className="col-start-2 row-span-2 row-start-1 flex flex-col items-end gap-0.5">
        <span className={cn("font-mono text-[11.5px] whitespace-nowrap text-muted-foreground", w.cost == null && "text-danger")}>
          {w.cost == null ? "sin costo" : `${n2(w.cost)} / ${w.unit.toLowerCase()}`}
        </span>
        {used ? (
          <Button variant="ghost" size="icon-xs" title="Ir a la partida" onClick={() => reveal(b, { kind: "item", id: used.id })}>
            <CornerDownRight />
          </Button>
        ) : (
          canAdd && (
            <Button variant="ghost" size="icon-xs" title="Agregar al capítulo elegido (al inicio) o después de la fila elegida" onClick={onAdd}>
              <Plus />
            </Button>
          )
        )}
      </span>
      <span className="col-start-1 text-[12.5px] leading-snug [overflow-wrap:anywhere]">{w.name}</span>
      {used && (
        <span className="col-start-1 inline-flex items-center gap-1 text-[11px] text-success">
          <Check className="size-3" /> En el presupuesto · ítem {used.number}
        </span>
      )}
    </div>
  );
}
