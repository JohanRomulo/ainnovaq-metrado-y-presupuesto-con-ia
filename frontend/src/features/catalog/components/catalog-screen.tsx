"use client";

import { useQueryClient } from "@tanstack/react-query";
import { FileUp, Pencil, Plus, Power } from "lucide-react";
import Link from "next/link";
import { useMemo, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";
import { useSession } from "@/lib/session";
import { cn } from "@/lib/utils";

import { byCode, codeOf, refreshCatalog, useGroups, useUnitCosts, useWorkItems, type WorkItem } from "../data";
import { CostDialog } from "./cost-dialog";
import { WorkItemDialog } from "./work-item-dialog";

const field = "h-8 rounded-md border bg-background px-2 text-[13px] text-foreground";
const SHOWN = 300;

type State = "" | "active" | "inactive";

export function CatalogScreen() {
  const queryClient = useQueryClient();
  const { isAdmin } = useSession();
  const items = useWorkItems();
  const groups = useGroups();
  const [group, setGroup] = useState<string | null>(null);
  const [q, setQ] = useState("");
  const [state, setState] = useState<State>("");
  const [chosenId, setChosenId] = useState<number | null>(null);
  const [dialog, setDialog] = useState<"new" | "edit" | "cost" | null>(null);

  const all = useMemo(() => items.data ?? [], [items.data]);
  const groupNames = useMemo(() => new Map((groups.data ?? []).map((g) => [g.code, g.name])), [groups.data]);
  const groupCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const w of all) counts.set(w.groupCode, (counts.get(w.groupCode) ?? 0) + 1);
    return [...counts].sort((a, b) => byCode(a[0], b[0]));
  }, [all]);

  const text = q.trim().toLowerCase();
  const list = all
    .filter(
      (w) =>
        (!group || w.groupCode === group) &&
        (state === "" || w.active === (state === "active")) &&
        (!text || w.name.toLowerCase().includes(text) || codeOf(w).toLowerCase().includes(text)),
    )
    .sort((a, b) => byCode(codeOf(a), codeOf(b)));
  const chosen = all.find((w) => w.id === chosenId) ?? list[0];

  const toggle = async (w: WorkItem) => {
    try {
      const path = { params: { path: { id: w.id } } };
      await unwrap(w.active ? api.POST("/api/catalog/work-items/{id}/deactivate", path) : api.POST("/api/catalog/work-items/{id}/activate", path));
      await refreshCatalog(queryClient, w.id);
      toast.success(w.active ? "Partida desactivada: ya no se ofrece al presupuestar" : "Partida activada");
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };

  const groupSelect = (
    <select className={`${field} w-[260px] max-w-full min-[1251px]:hidden`} value={group ?? ""} onChange={(ev) => setGroup(ev.target.value || null)}>
      <option value="">Todos los grupos ({all.length})</option>
      {groupCounts.map(([code, n]) => (
        <option key={code} value={code}>
          {code} · {groupNames.get(code) ?? ""} ({n})
        </option>
      ))}
    </select>
  );

  return (
    <>
      <TopBar crumbs={["Catálogo", "Partidas y costos"]} />
      <Page>
        <PageHeader
          title="Partidas y costos"
          text="Catálogo de partidas de la Norma y sus costos unitarios con historial."
          actions={
            isAdmin && (
              <>
                <Button variant="outline" asChild>
                  <Link href="/catalogo/importar">
                    <FileUp />
                    Importar suplemento
                  </Link>
                </Button>
                <Button onClick={() => setDialog("new")} disabled={!items.data || !groups.data}>
                  <Plus />
                  Nueva partida
                </Button>
              </>
            )
          }
        />
        {(items.isError || groups.isError) && <Notice tone="error">{errorMessage(undefined)}</Notice>}
        <div className="grid grid-cols-[210px_minmax(0,1fr)_360px] items-start gap-3.5 max-[1250px]:grid-cols-[minmax(0,1fr)_340px] max-[860px]:grid-cols-[minmax(0,1fr)]">
          <nav className="flex max-h-[68vh] flex-col gap-0.5 overflow-auto rounded-xl border bg-card p-2 max-[1250px]:hidden" aria-label="Grupos">
            <GroupLink active={!group} onClick={() => setGroup(null)} label="Todos" count={all.length} />
            {groupCounts.map(([code, n]) => (
              <GroupLink key={code} active={group === code} onClick={() => setGroup(code)} label={code} title={groupNames.get(code)} count={n} mono />
            ))}
          </nav>
          <div className="min-w-0 overflow-hidden rounded-xl border bg-card">
            <div className="flex flex-wrap gap-2 border-b p-2.5">
              <Input value={q} placeholder="Buscar por código o nombre" className="h-8 min-w-[200px] flex-1 text-foreground" onChange={(ev) => setQ(ev.target.value)} />
              {groupSelect}
              <select className={`${field} w-[130px]`} value={state} onChange={(ev) => setState(ev.target.value as State)}>
                <option value="">Todas</option>
                <option value="active">Activas</option>
                <option value="inactive">Inactivas</option>
              </select>
            </div>
            <div className="max-h-[62vh] overflow-auto">
              <table className="data-table text-[13px]">
                <thead className="sticky top-0 z-[1] bg-card">
                  <tr>
                    <th>Código</th>
                    <th>Partida</th>
                    <th>Und</th>
                    <th className="num">Costo</th>
                    <th>Estado</th>
                  </tr>
                </thead>
                <tbody>
                  {list.slice(0, SHOWN).map((w) => (
                    <tr key={w.id} className={cn("row", w.id === chosen?.id && "chosen")} onClick={() => setChosenId(w.id)}>
                      <td className="font-mono whitespace-nowrap text-subtle">{codeOf(w)}</td>
                      <td>{w.name}</td>
                      <td className="font-mono">{w.unit}</td>
                      <td className="num font-mono whitespace-nowrap">{w.cost == null ? <Badge tone="danger">sin costo</Badge> : n2(w.cost)}</td>
                      <td>{w.active ? <Badge tone="success">Activa</Badge> : <Badge>Inactiva</Badge>}</td>
                    </tr>
                  ))}
                  {items.data && !list.length && (
                    <tr>
                      <td colSpan={5} className="py-8 text-center text-subtle">
                        Ninguna partida con esos filtros
                      </td>
                    </tr>
                  )}
                  {!items.data && !items.isError && (
                    <tr>
                      <td colSpan={5} className="py-8 text-center text-subtle">
                        Cargando el catálogo…
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
            <div className="border-t px-3 py-2 text-xs text-subtle">
              {list.length > SHOWN ? `Se muestran ${SHOWN} de ${list.length} partidas; busca para acotar` : `${list.length} ${list.length === 1 ? "partida" : "partidas"}`}
            </div>
          </div>
          <div className="min-w-0 rounded-xl border bg-card p-4">
            {chosen ? (
              <Detail item={chosen} groupName={groupNames.get(chosen.groupCode)} admin={isAdmin} onCost={() => setDialog("cost")} onEdit={() => setDialog("edit")} onToggle={() => void toggle(chosen)} />
            ) : (
              <div className="py-6 text-center text-subtle">{items.data ? "Elige una partida" : "…"}</div>
            )}
          </div>
        </div>
      </Page>
      {(dialog === "new" || (dialog === "edit" && chosen)) && (
        <WorkItemDialog
          item={dialog === "edit" ? chosen : undefined}
          items={all}
          groups={groups.data ?? []}
          initialGroup={group}
          onClose={() => setDialog(null)}
          onSaved={(id) => {
            setDialog(null);
            setChosenId(id);
            setQ("");
          }}
        />
      )}
      {dialog === "cost" && chosen && <CostDialogFor item={chosen} onClose={() => setDialog(null)} />}
    </>
  );
}

function GroupLink({ active, onClick, label, title, count, mono }: { active: boolean; onClick: () => void; label: string; title?: string; count: number; mono?: boolean }) {
  return (
    <button
      type="button"
      title={title}
      onClick={onClick}
      className={cn(
        "flex items-center justify-between gap-2 rounded-md px-2.5 py-1.5 text-left hover:bg-elevated",
        active && "bg-elevated font-medium text-foreground",
        !active && "text-muted-foreground",
      )}
    >
      <span className={cn("truncate", mono && "font-mono text-xs")}>{label}</span>
      <span className="text-xs text-subtle">{count}</span>
    </button>
  );
}

function CostDialogFor({ item, onClose }: { item: WorkItem; onClose: () => void }) {
  const costs = useUnitCosts(item.id);
  if (!costs.data) return null;
  return <CostDialog item={item} latest={costs.data.at(-1)} onClose={onClose} />;
}

function Detail({
  item,
  groupName,
  admin,
  onCost,
  onEdit,
  onToggle,
}: {
  item: WorkItem;
  groupName?: string;
  admin: boolean;
  onCost: () => void;
  onEdit: () => void;
  onToggle: () => void;
}) {
  const costs = useUnitCosts(item.id);
  const history = [...(costs.data ?? [])].reverse();
  const current = history.find((c) => c.date === item.costDate) ?? history[0];
  return (
    <div className="flex flex-col gap-3">
      <div>
        <div className="flex flex-wrap gap-1.5">
          <Badge className="font-mono">{codeOf(item)}</Badge>
          {!item.active && <Badge>Inactiva</Badge>}
          {item.catalogCode == null && <Badge tone="violet">Propia de AINNOVAQ</Badge>}
        </div>
        <h2 className="mt-2 text-[15px] font-semibold">{item.name}</h2>
        <div className="text-xs text-subtle">
          Grupo {item.groupCode}
          {groupName ? ` · ${groupName}` : ""} · unidad {item.unit}
        </div>
      </div>
      {costs.isLoading && <div className="text-subtle">…</div>}
      {costs.data && !history.length && <Notice tone="warning">Sin costo unitario: no se puede agregar a un presupuesto hasta que tenga uno.</Notice>}
      {current && (
        <dl className="grid grid-cols-[1fr_auto] gap-x-3 gap-y-1">
          <dt className="text-muted-foreground">Mano de obra</dt>
          <dd className="num font-mono">{n2(current.labor)}</dd>
          <dt className="text-muted-foreground">Materiales</dt>
          <dd className="num font-mono">{n2(current.materials)}</dd>
          <dt className="text-muted-foreground">Equipo</dt>
          <dd className="num font-mono">{n2(current.equipment)}</dd>
          <dt className="border-t pt-1 font-semibold">Total</dt>
          <dd className="num border-t pt-1 font-mono font-semibold">{n2(current.total)}</dd>
          <dt className="col-span-2 text-xs text-subtle">
            Vigente desde {current.date}
            {current.source ? ` · ${current.source}` : ""}
          </dt>
        </dl>
      )}
      {history.length > 0 && (
        <div>
          <div className="mb-1.5 text-xs font-semibold tracking-wide text-muted-foreground uppercase">Historial de precios</div>
          <div className="max-h-[260px] overflow-auto rounded-lg border">
            <table className="data-table text-[12.5px]">
              <thead>
                <tr>
                  <th>Desde</th>
                  <th>Fuente</th>
                  <th className="num">Total</th>
                </tr>
              </thead>
              <tbody>
                {history.map((c) => (
                  <tr key={c.id} className={cn(c === current && "chosen")}>
                    <td className="font-mono whitespace-nowrap">{c.date}</td>
                    <td className="break-words">{c.source || "—"}</td>
                    <td className="num font-mono">{n2(c.total)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
      {admin && (
        <div className="flex flex-wrap gap-1.5">
          <Button size="sm" variant="outline" onClick={onCost} disabled={!costs.data}>
            <Plus />
            Nuevo precio
          </Button>
          <Button size="sm" variant="outline" onClick={onEdit}>
            <Pencil />
            Editar
          </Button>
          <Button size="sm" variant="outline" onClick={onToggle}>
            <Power />
            {item.active ? "Desactivar" : "Activar"}
          </Button>
        </div>
      )}
    </div>
  );
}
