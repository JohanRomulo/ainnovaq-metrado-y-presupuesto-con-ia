"use client";

import { Check } from "lucide-react";
import { useEffect, useState } from "react";

import { Badge } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { className } from "@/lib/classes";
import { n2 } from "@/lib/format";
import { useSession } from "@/lib/session";
import { cn } from "@/lib/utils";

import { useCatalog } from "../../budget/sources";
import { useElementActions } from "../actions";
import { frameElements } from "../canvas-commands";
import { useTakeoffStore } from "../store";
import type { PendingLine, Workspace } from "../types";

export function PendingLines({ ws }: { ws: Workspace }) {
  if (!ws.pendingLines.length || ws.approved) return null;
  return (
    <>
      <tr className="group">
        <td colSpan={10} className="text-danger">
          Sin partida <span className="font-normal text-subtle">· impiden aprobar: elige la partida de cada una</span>
        </td>
      </tr>
      {ws.pendingLines.map((p) => (
        <PendingRow key={p.takeoffRuleId} ws={ws} p={p} />
      ))}
    </>
  );
}

function PendingRow({ ws, p }: { ws: Workspace; p: PendingLine }) {
  const actions = useElementActions(ws);
  const { isAdmin } = useSession();
  const catalog = useCatalog();
  const [chosen, setChosen] = useState("");
  const [asDefault, setAsDefault] = useState(false);
  const key = `pending:${p.takeoffRuleId}`;
  const on = useTakeoffStore((s) => s.focus?.key === key);
  const target = useTakeoffStore((s) => s.pendingRule === p.takeoffRuleId);
  const unit = p.unit.toUpperCase();
  const fitting = (catalog.data?.items ?? []).filter((w) => w.catalogCode.startsWith(`${p.itemGroupCode}.`) && w.unit.toUpperCase() === unit);
  const item = fitting.find((w) => w.catalogCode === chosen);

  useEffect(() => {
    if (!target) return;
    document.querySelector(`tr[data-pending="${p.takeoffRuleId}"]`)?.scrollIntoView({ block: "center", behavior: "smooth" });
  }, [target, p.takeoffRuleId]);

  const show = () => {
    const store = useTakeoffStore.getState();
    if (on) {
      store.clearFocus();
      return;
    }
    store.setFocus({ ids: p.elementIds, label: `Sin partida · ${p.measure}`, tone: "danger", key });
    frameElements(ws, p.elementIds);
  };
  const choose = async () => {
    if (!item) return;
    if (on) useTakeoffStore.getState().clearFocus();
    const done = await actions.choosePending(p, item.id, item.catalogCode, isAdmin && asDefault);
    if (done !== null) useTakeoffStore.getState().showPending(null);
  };

  return (
    <tr data-pending={p.takeoffRuleId} className={cn("row", (on || target) && "on")} onClick={show}>
      <td className="w-7" />
      <td className="font-mono text-danger">—</td>
      <td onClick={(ev) => ev.stopPropagation()}>
        <div className="flex flex-wrap items-center gap-1.5">
          <select
            className="h-[26px] max-w-[420px] min-w-[220px] flex-1 rounded-sm border bg-panel px-2 text-[12.5px] text-foreground"
            value={chosen}
            aria-label={`Partida de ${p.measure}`}
            onChange={(ev) => setChosen(ev.target.value)}
          >
            <option value="">{catalog.isLoading ? "Cargando el catálogo…" : fitting.length ? `Elegir la partida (${p.itemGroupCode}, ${unit})…` : `No hay partidas de ${p.itemGroupCode} en ${unit}`}</option>
            {fitting.map((w) => (
              <option key={w.id} value={w.catalogCode}>
                {w.catalogCode} · {w.name}
              </option>
            ))}
          </select>
          {isAdmin && (
            <label className="flex items-center gap-1 text-[11.5px] whitespace-nowrap text-subtle" title="Los próximos proyectos ya no la pedirán">
              <input type="checkbox" className="accent-foreground" checked={asDefault} onChange={(ev) => setAsDefault(ev.target.checked)} />
              Usarla también como partida por defecto
            </label>
          )}
          <Button size="xs" variant={item ? "default" : "outline"} disabled={!item} onClick={() => void choose()}>
            <Check />
            Usar
          </Button>
        </div>
      </td>
      <td>
        {p.measure} <span className="text-subtle">· {className(p.elementClass).toLowerCase()}</span>
      </td>
      <td className="num">{unit}</td>
      <td className="num font-mono">{n2(p.quantity)}</td>
      <td className="num">—</td>
      <td className="num font-mono">{p.elementIds.length}</td>
      <td>
        <Badge tone="danger">Sin partida</Badge>
      </td>
      <td className="w-8" />
    </tr>
  );
}
