"use client";

import { ArrowDown, ArrowUp, FolderPlus, Hand, ListTree, Merge, MousePointerClick, OctagonAlert, Sparkles, Split, Trash2, TriangleAlert } from "lucide-react";
import Link from "next/link";
import { useState } from "react";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { className } from "@/lib/classes";
import { money, n2, n4 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useBudgetActions } from "../actions";
import { costBySpecialty, countItems, ORIGINS, share, SPECIALTIES } from "../rules";
import { SOURCE_TEXTS, useSuggestionRules, useUnitCosts } from "../sources";
import { useBudgetStore } from "../store";
import { alertText } from "../texts";
import type { Budget, BudgetChapter, BudgetContext, BudgetIndex, BudgetItem, BudgetOrigin } from "../types";
import { FloorTab } from "./floor-summary";
import { ItemMenu, mergeMarked } from "./row-menus";
import { useStep } from "./sheet-dnd";

const Title = ({ children }: { children: React.ReactNode }) => (
  <div className="mb-1.5 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">{children}</div>
);

const Data = ({ children }: { children: React.ReactNode }) => (
  <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-[5px] text-[12.5px] [&_dd]:text-right [&_dt]:text-subtle">{children}</dl>
);

export function BudgetDetail({ b, index, context }: { b: Budget; index: BudgetIndex; context: BudgetContext }) {
  const { item: itemId, chapter: chapterId, clear } = useBudgetStore();
  const item = itemId != null ? index.items.get(itemId) : undefined;
  const chapter = !item && chapterId != null ? index.chapters.get(chapterId) : undefined;
  return (
    <div className="flex h-full min-h-0 flex-col bg-panel">
      <div className="flex h-[38px] shrink-0 items-center gap-2 border-b pr-2 pl-3">
        <span className="flex-1 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">{item ? "Partida" : chapter ? "Capítulo" : "Resumen"}</span>
        {(item || chapter) && (
          <Button variant="ghost" size="xs" title="Volver al resumen del presupuesto (Esc)" onClick={clear}>
            <ListTree />
            Resumen
          </Button>
        )}
      </div>
      <div className="min-h-0 flex-1 overflow-y-auto">
        <div className="flex flex-col gap-3.5 p-3">
          {item ? (
            <ItemDetail b={b} index={index} context={context} i={item} />
          ) : chapter ? (
            <ChapterDetail b={b} index={index} c={chapter} />
          ) : (
            <SummaryTabs b={b} index={index} />
          )}
        </div>
      </div>
    </div>
  );
}

function Summary({ b, index }: { b: Budget; index: BudgetIndex }) {
  const bySpecialty = costBySpecialty(b, index);
  const byOrigin: Record<BudgetOrigin, number> = { TAKEOFF: 0, SUGGESTED: 0, MANUAL: 0 };
  for (const i of index.items.values()) byOrigin[i.origin] += i.subtotal;
  return (
    <>
      <div>
        <h2 className="text-lg font-semibold">{money(b.total)}</h2>
        <div className="text-xs text-subtle">Total con IGV · {index.items.size} partidas</div>
      </div>
      {b.alerts.map((a) => (
        <Notice key={a.code + a.message} tone={a.level === "ERROR" ? "error" : "warning"} icon={a.level === "ERROR" ? OctagonAlert : TriangleAlert}>
          {alertText(a, b)}
        </Notice>
      ))}
      <div>
        <Title>Costo directo por especialidad</Title>
        {bySpecialty.map(([s, v]) => (
          <div key={s} className="mb-2">
            <div className="flex justify-between gap-2 text-[12.5px]">
              <span className="inline-flex items-center gap-1.5">
                <i className="inline-block size-2 rounded-full" style={{ background: SPECIALTIES[s].color }} />
                {SPECIALTIES[s].name}
              </span>
              <span className="font-mono">{money(v)}</span>
            </div>
            <div className="mt-1 h-[5px] overflow-hidden rounded-full bg-elevated">
              <span className="block h-full rounded-full" style={{ width: `${share(b, v)}%`, background: SPECIALTIES[s].color }} />
            </div>
          </div>
        ))}
      </div>
      <div>
        <Title>Por origen</Title>
        <Data>
          {(Object.keys(ORIGINS) as BudgetOrigin[]).map((o) => (
            <div key={o} className="contents">
              <dt>
                <Badge tone={ORIGINS[o].tone}>{ORIGINS[o].label}</Badge>
              </dt>
              <dd className="font-mono">{money(byOrigin[o])}</dd>
            </div>
          ))}
        </Data>
      </div>
      <Notice tone="info" icon={MousePointerClick}>
        Elige una fila para ver su costo unitario, de qué partidas del metrado sale y sus elementos en el plano pequeño.
      </Notice>
    </>
  );
}

function ChapterDetail({ b, index, c }: { b: Budget; index: BudgetIndex; c: BudgetChapter }) {
  const readOnly = useBudgetStore((s) => s.readOnly);
  return (
    <>
      <div>
        <div className="flex flex-wrap gap-1.5">
          <Badge className="font-mono">Ítem {c.number}</Badge>
          {c.code && <Badge className="font-mono">Código {c.code}</Badge>}
        </div>
        <h2 className="mt-2 text-base font-semibold [overflow-wrap:anywhere]">{c.name}</h2>
      </div>
      <Data>
        <dt>Subtotal</dt>
        <dd className="font-mono">
          <b>{money(c.subtotal)}</b>
        </dd>
        <dt>Del costo directo</dt>
        <dd className="font-mono">{n2(share(b, c.subtotal))} %</dd>
        <dt>Partidas</dt>
        <dd className="font-mono">{countItems(c)}</dd>
      </Data>
      {!readOnly && <ChapterEditor key={`${c.id}:${c.code}:${c.name}`} b={b} index={index} c={c} />}
    </>
  );
}

function ChapterEditor({ b, index, c }: { b: Budget; index: BudgetIndex; c: BudgetChapter }) {
  const actions = useBudgetActions(b);
  const step = useStep(b, index);
  const { renaming, rename, open } = useBudgetStore();
  const [code, setCode] = useState(c.code ?? "");
  const [name, setName] = useState(c.name);
  const empty = !c.items.length && !c.chapters.length;
  const save = () => {
    const nextCode = code.trim();
    const nextName = name.trim().toUpperCase();
    if (!nextCode || !nextName) {
      setCode(c.code ?? "");
      setName(c.name);
      return;
    }
    if (nextCode !== (c.code ?? "") || nextName !== c.name) void actions.renameChapter(c, nextCode, nextName);
  };
  const keys = (ev: React.KeyboardEvent<HTMLInputElement>) => {
    if (ev.key === "Enter") ev.currentTarget.blur();
    if (ev.key === "Escape") {
      setCode(c.code ?? "");
      setName(c.name);
    }
  };
  return (
    <>
      <div className="grid grid-cols-[90px_1fr] gap-2">
        <label className="flex flex-col gap-1 text-xs text-subtle">
          Código
          <Input value={code} maxLength={30} className="h-8 font-mono text-foreground" onChange={(ev) => setCode(ev.target.value)} onBlur={save} onKeyDown={keys} />
        </label>
        <label className="flex flex-col gap-1 text-xs text-subtle">
          Nombre
          <Input
            value={name}
            maxLength={255}
            className="h-8 text-foreground"
            autoFocus={renaming === c.id}
            onFocus={(ev) => renaming === c.id && ev.target.select()}
            onChange={(ev) => setName(ev.target.value)}
            onBlur={() => {
              rename(null);
              save();
            }}
            onKeyDown={keys}
          />
        </label>
      </div>
      <div className="flex flex-wrap gap-1.5">
        <UpDown onStep={(delta) => step({ kind: "chapter", id: c.id }, delta)} />
        <Button
          variant="outline"
          size="sm"
          disabled={actions.busy}
          onClick={async () => {
            const id = await actions.addChapter(c);
            if (id != null) {
              open([c.id]);
              rename(id);
            }
          }}
        >
          <FolderPlus />
          Subcapítulo
        </Button>
        {empty ? (
          <Button
            variant="destructive"
            size="sm"
            disabled={actions.busy}
            onClick={async () => {
              if (await actions.deleteChapter(c)) useBudgetStore.getState().chooseChapter(null);
            }}
          >
            <Trash2 />
            Borrar
          </Button>
        ) : (
          <span className="self-center text-[11.5px] text-subtle">Solo se borra vacío</span>
        )}
      </div>
    </>
  );
}

function ItemDetail({ b, index, context, i }: { b: Budget; index: BudgetIndex; context: BudgetContext; i: BudgetItem }) {
  const readOnly = useBudgetStore((s) => s.readOnly);
  const origin = ORIGINS[i.origin];
  const chapter = index.chapterOfItem.get(i.id);
  return (
    <>
      <div>
        <div className="flex flex-wrap items-center gap-1.5">
          <Badge className="font-mono">Ítem {i.number}</Badge>
          <Badge tone={origin.tone}>{origin.label}</Badge>
        </div>
        <h2 className="mt-2 text-base font-semibold [overflow-wrap:anywhere]">{i.name}</h2>
        <div className="text-xs text-subtle">
          <span className="font-mono">{i.catalogCode}</span> · {chapter?.name}
        </div>
      </div>
      <Data>
        <dt>Metrado</dt>
        <dd className="font-mono">
          {n4(i.quantity)} {i.unit.toLowerCase()}
        </dd>
        <dt>Precio unitario</dt>
        <dd className="font-mono">{money(i.unitCost)}</dd>
        <dt>Parcial</dt>
        <dd className="font-mono">
          <b>{money(i.subtotal)}</b>
        </dd>
        <dt>Del costo directo</dt>
        <dd className="font-mono">{n2(share(b, i.subtotal))} %</dd>
      </Data>
      <CostSection i={i} />
      <OriginSection context={context} i={i} />
      {i.origin !== "TAKEOFF" && i.quantity === 0 && (
        <Notice icon={TriangleAlert}>Falta la cantidad: haz clic en el metrado de la fila para ponerla.</Notice>
      )}
      {!readOnly && <ItemButtons b={b} index={index} i={i} />}
    </>
  );
}

function ItemButtons({ b, index, i }: { b: Budget; index: BudgetIndex; i: BudgetItem }) {
  const actions = useBudgetActions(b);
  const step = useStep(b, index);
  const marked = useBudgetStore((s) => s.marked);
  return (
    <>
      <div className="flex flex-wrap gap-1.5">
        <UpDown onStep={(delta) => step({ kind: "item", id: i.id }, delta)} />
        {i.takeoffItemIds.length > 1 && (
          <Button variant="outline" size="sm" disabled={actions.busy} title="Una fila por cada partida del metrado de la que sale" onClick={() => void actions.split(i)}>
            <Split />
            Separar
          </Button>
        )}
        {marked.size > 1 && (
          <Button variant="outline" size="sm" disabled={actions.busy} onClick={() => void mergeMarked(actions, index)}>
            <Merge />
            Juntar {marked.size}
          </Button>
        )}
        <ItemMenu b={b} index={index} i={i} onlyExclude />
        {i.origin === "MANUAL" && (
          <Button variant="destructive" size="sm" disabled={actions.busy} onClick={() => void actions.remove(i)}>
            <Trash2 />
            Quitar
          </Button>
        )}
      </div>
      <div className="text-[11.5px] text-subtle">
        Arrastra la fila por su asa para llevarla a otro lugar (<kbd>Alt</kbd> + flechas la sube o baja) · <kbd>Ctrl</kbd> + clic marca varias filas
        de la misma partida del metrado para <b>juntarlas</b> · <kbd>Ctrl</kbd> + <kbd>Z</kbd> deshace.
      </div>
    </>
  );
}

function UpDown({ onStep }: { onStep: (delta: -1 | 1) => void }) {
  return (
    <>
      <Button variant="outline" size="icon-sm" title="Subir (Alt + ↑)" onClick={() => onStep(-1)}>
        <ArrowUp />
      </Button>
      <Button variant="outline" size="icon-sm" title="Bajar (Alt + ↓)" onClick={() => onStep(1)}>
        <ArrowDown />
      </Button>
    </>
  );
}

const COST_COLORS = { labor: "#60a5fa", materials: "#f59e0b", equipment: "#a78bfa" };

function CostSection({ i }: { i: BudgetItem }) {
  const costs = useUnitCosts(i.workItemId);
  const history = costs.data ?? [];
  const today = new Date().toISOString().slice(0, 10);
  const c = [...history].reverse().find((x) => x.date <= today) ?? history.at(-1);
  const part = (v: number) => `${c && c.total ? (v / c.total) * 100 : 0}%`;
  return (
    <div>
      <Title>Costo unitario</Title>
      {costs.isLoading ? (
        <div className="text-xs text-subtle">Cargando…</div>
      ) : c ? (
        <>
          <div className="my-1.5 flex h-2.5 overflow-hidden rounded-full bg-elevated">
            <span style={{ width: part(c.labor), background: COST_COLORS.labor }} />
            <span style={{ width: part(c.materials), background: COST_COLORS.materials }} />
            <span style={{ width: part(c.equipment), background: COST_COLORS.equipment }} />
          </div>
          <Data>
            <dt>
              <Dot color={COST_COLORS.labor} /> Mano de obra
            </dt>
            <dd className="font-mono">{n2(c.labor)}</dd>
            <dt>
              <Dot color={COST_COLORS.materials} /> Materiales
            </dt>
            <dd className="font-mono">{n2(c.materials)}</dd>
            <dt>
              <Dot color={COST_COLORS.equipment} /> Equipo
            </dt>
            <dd className="font-mono">{n2(c.equipment)}</dd>
            <dt>Total</dt>
            <dd className="font-mono">
              <b>{n2(c.total)}</b>
            </dd>
            <dt>Fuente</dt>
            <dd>{c.source}</dd>
            <dt>Vigente desde</dt>
            <dd className="font-mono">{new Date(`${c.date}T00:00:00`).toLocaleDateString("es-PE")}</dd>
          </Data>
          {Math.abs(c.total - i.unitCost) > 0.005 && (
            <Notice className="mt-2" icon={TriangleAlert}>
              La fila usa {n2(i.unitCost)}, el precio vigente cuando se agregó; el catálogo ahora dice {n2(c.total)}.
            </Notice>
          )}
          <div className="mt-1.5 text-[11.5px] text-subtle">
            {history.length > 1 ? `${history.length} precios en el historial` : "Sin cambios de precio desde que se registró"} · el precio se cambia en el{" "}
            <Link href="/catalogo" className="underline underline-offset-2">
              catálogo
            </Link>
          </div>
        </>
      ) : (
        <Notice tone="error" icon={OctagonAlert}>
          Sin costo unitario registrado en el catálogo.
        </Notice>
      )}
    </div>
  );
}

const Dot = ({ color }: { color: string }) => <i className="mr-1 inline-block size-2 rounded-full" style={{ background: color }} />;

function OriginSection({ context, i }: { context: BudgetContext; i: BudgetItem }) {
  const rules = useSuggestionRules();
  const lines = i.takeoffItemIds.map((id) => context.lines.get(id)).filter((l) => l != null);
  const rule = i.suggestionRuleId != null ? rules.data?.get(i.suggestionRuleId) : undefined;
  return (
    <div>
      <Title>De dónde sale la cantidad</Title>
      {i.origin === "TAKEOFF" && (
        <div className="flex flex-col gap-1.5">
          {lines.map((l) => (
            <div key={l.id} className="flex justify-between gap-2 rounded-lg border px-2.5 py-2 text-[12.5px]">
              <span>
                <b>{l.measure}</b> · {className(l.elementClass).toLowerCase()}
                <br />
                <span className="text-subtle">
                  {l.elementIds.length} elementos · desperdicio {n2(l.wasteApplied)} %
                </span>
              </span>
              <span className="text-right">
                <b className="font-mono">{n4(l.quantity)}</b> {l.unit.toLowerCase()}
                <br />
                <Link href={`/juegos/${context.drawingSetId}/metrado#linea=${l.id}`} className="text-info underline-offset-2 hover:underline">
                  ver en el metrado
                </Link>
              </span>
            </div>
          ))}
          <div className="text-[11.5px] text-subtle">La cantidad sale del metrado aprobado y no se cambia aquí; para repartirla, mira el resumen por pisos.</div>
        </div>
      )}
      {i.origin === "SUGGESTED" && (
        <Notice tone="info" icon={Sparkles}>
          La propone la regla «{rule?.description ?? i.suggestionRuleId}» con {rule ? SOURCE_TEXTS[rule.source] : "las cantidades del metrado aprobado"}
          {rule && rule.factor !== 1 ? ` × ${n2(rule.factor)}` : ""}. El plano pequeño muestra esos elementos.
        </Notice>
      )}
      {i.origin === "MANUAL" && (
        <Notice tone="info" icon={Hand}>
          Agregada a mano: la cantidad la pones tú.
        </Notice>
      )}
    </div>
  );
}

function SummaryTabs({ b, index }: { b: Budget; index: BudgetIndex }) {
  const { summaryTab, setSummaryTab } = useBudgetStore();
  return (
    <>
      <div className="inline-flex gap-0.5 self-start rounded-lg bg-elevated p-0.5">
        {(
          [
            ["general", "General"],
            ["floors", "Por pisos"],
          ] as const
        ).map(([tab, label]) => (
          <button
            key={tab}
            type="button"
            onClick={() => setSummaryTab(tab)}
            className={cn("h-6 rounded-md px-2.5 text-xs font-medium text-muted-foreground", summaryTab === tab && "bg-panel text-foreground shadow-sm")}
          >
            {label}
          </button>
        ))}
      </div>
      {summaryTab === "floors" ? <FloorTab b={b} /> : <Summary b={b} index={index} />}
    </>
  );
}
