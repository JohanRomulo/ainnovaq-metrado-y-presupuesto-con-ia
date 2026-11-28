"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { BookMarked } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { className } from "@/lib/classes";
import { errorMessage } from "@/lib/messages";
import { useSession } from "@/lib/session";

const FROM_LEGEND = "Según la leyenda del plano";

type LegendBlock = { name: string; elementClass: string; count: number; description: string };

function useLegendBlocks(setId: number, enabled: boolean) {
  return useQuery({
    queryKey: ["legend-blocks", setId],
    enabled,
    queryFn: async (): Promise<LegendBlock[]> => {
      const [elements, mappings] = await Promise.all([
        unwrap(api.GET("/api/drawing-sets/{id}/elements", { params: { path: { id: setId } } })),
        unwrap(api.GET("/api/catalog/layer-block-mappings")),
      ]);
      const known = new Set(mappings.map((m) => (m.name ?? "").trim().toUpperCase()));
      const byBlock = new Map<string, LegendBlock>();
      for (const e of elements) {
        if (!e.blockName || !e.warning?.startsWith(FROM_LEGEND) || !e.elementClass || e.elementClass === "OTHER") continue;
        if (known.has(e.blockName.trim().toUpperCase())) continue;
        const current = byBlock.get(e.blockName);
        if (current) current.count++;
        else byBlock.set(e.blockName, { name: e.blockName, elementClass: e.elementClass, count: 1, description: e.warning.match(/«(.*)»/)?.[1] ?? "" });
      }
      return [...byBlock.values()].sort((a, b) => b.count - a.count);
    },
  });
}

export function LegendBlocks({ setId, enabled }: { setId: number; enabled: boolean }) {
  const { isAdmin } = useSession();
  const queryClient = useQueryClient();
  const blocks = useLegendBlocks(setId, enabled);
  const [skipped, setSkipped] = useState<Set<string>>(new Set());
  const [saving, setSaving] = useState(false);
  const list = blocks.data ?? [];
  if (!list.length) return null;
  const chosen = list.filter((b) => !skipped.has(b.name));

  const save = async () => {
    setSaving(true);
    let saved = 0;
    try {
      for (const b of chosen) {
        await unwrap(api.POST("/api/catalog/layer-block-mappings", { body: { name: b.name, elementType: b.elementClass, appliesTo: "BLOCK" } }));
        saved++;
      }
      toast.success(`${saved} ${saved === 1 ? "bloque guardado" : "bloques guardados"} como equivalencias: se reconocerán en los otros proyectos`);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
    setSaving(false);
    await queryClient.invalidateQueries({ queryKey: ["legend-blocks", setId] });
  };

  return (
    <div className="mt-4 rounded-lg border bg-panel p-3">
      <div className="flex items-start gap-2">
        <BookMarked className="mt-0.5 size-4 shrink-0 text-info" />
        <div className="flex-1 text-[13px]">
          <b>La leyenda de los planos explica {list.length} {list.length === 1 ? "bloque" : "bloques"}</b> que la empresa todavía no tiene en sus
          equivalencias. Guardados, se reconocen en los otros proyectos aunque no traigan leyenda.
        </div>
      </div>
      <ul className="mt-2 max-h-56 overflow-y-auto">
        {list.map((b) => (
          <li key={b.name} className="flex items-center gap-2 border-t py-1 text-[12.5px]">
            <input
              type="checkbox"
              aria-label={`Guardar el bloque ${b.name}`}
              checked={!skipped.has(b.name)}
              disabled={!isAdmin}
              onChange={(ev) => {
                const next = new Set(skipped);
                if (ev.target.checked) next.delete(b.name);
                else next.add(b.name);
                setSkipped(next);
              }}
            />
            <span className="w-36 truncate font-mono" title={b.name}>
              {b.name}
            </span>
            <span className="w-40 truncate font-medium">{className(b.elementClass)}</span>
            <span className="min-w-0 flex-1 truncate text-subtle" title={b.description}>
              {b.description}
            </span>
            <span className="text-subtle">{b.count} en el plano</span>
          </li>
        ))}
      </ul>
      <div className="mt-2 flex items-center justify-end gap-2">
        {!isAdmin && <span className="text-[12px] text-subtle">Solo un administrador guarda equivalencias.</span>}
        <Button size="sm" disabled={!isAdmin || saving || !chosen.length} onClick={() => void save()}>
          Guardar {chosen.length} como equivalencias
        </Button>
      </div>
    </div>
  );
}
