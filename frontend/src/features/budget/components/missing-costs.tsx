"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowLeft, Calculator, FileUp, OctagonAlert, Plus, RefreshCw } from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";

import { Notice } from "@/components/notice";
import { ThemeToggle } from "@/components/theme-toggle";
import { Button } from "@/components/ui/button";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { generateBudget } from "../generate";
import { useCatalog } from "../sources";

type Line = { workItemId: number; catalogCode: string; name: string; unit: string; quantity: number };

function useTakeoff(takeoffId: number) {
  return useQuery({
    queryKey: ["budget-to-generate", takeoffId],
    queryFn: async () => {
      const takeoff = await unwrap(api.GET("/api/takeoffs/{id}", { params: { path: { id: takeoffId } } }));
      const set = await unwrap(api.GET("/api/drawing-sets/{id}", { params: { path: { id: takeoff.drawingSetId! } } }));
      const project = await unwrap(api.GET("/api/projects/{id}", { params: { path: { id: set.projectId! } } }));
      const existing = await api.GET("/api/takeoffs/{id}/budget", { params: { path: { id: takeoffId } } });
      const lines = new Map<number, Line>();
      for (const s of takeoff.sections ?? []) {
        for (const l of s.lines ?? []) {
          const id = l.workItemId ?? 0;
          const before = lines.get(id);
          lines.set(id, {
            workItemId: id,
            catalogCode: l.catalogCode ?? "",
            name: l.workItemName ?? "",
            unit: l.unit ?? "",
            quantity: (before?.quantity ?? 0) + (l.quantity ?? 0),
          });
        }
      }
      return {
        drawingSetId: takeoff.drawingSetId ?? 0,
        projectName: project.name ?? "",
        approved: takeoff.status === "APPROVED",
        budgetId: existing.response.ok ? (existing.data?.id ?? null) : null,
        lines: [...lines.values()],
      };
    },
  });
}

export function MissingCosts({ takeoffId }: { takeoffId: number }) {
  const router = useRouter();
  const takeoff = useTakeoff(takeoffId);
  const catalog = useCatalog(true);
  const [busy, setBusy] = useState(false);

  const existing = takeoff.data?.budgetId;
  useEffect(() => {
    if (existing != null) router.replace(`/presupuestos/${existing}`);
  }, [existing, router]);

  const error = takeoff.error ?? catalog.error;
  if (error) {
    return (
      <div className="grid h-screen place-items-center p-6">
        <Notice tone="error">{error instanceof ApiError ? error.message : errorMessage(undefined)}</Notice>
      </div>
    );
  }
  if (!takeoff.data || !catalog.data) return <div className="grid h-screen place-items-center text-muted-foreground">Revisando los costos…</div>;

  const withCost = new Set(catalog.data.items.filter((w) => w.cost != null).map((w) => w.id));
  const missing = takeoff.data.lines.filter((l) => !withCost.has(l.workItemId));
  const takeoffPath = `/juegos/${takeoff.data.drawingSetId}/metrado`;

  return (
    <div className="grid h-screen grid-rows-[52px_minmax(0,1fr)] overflow-hidden">
      <header className="flex h-[52px] min-w-0 items-center gap-2 border-b bg-panel px-3">
        <Button variant="ghost" size="icon" title="Volver al metrado" asChild>
          <Link href={takeoffPath}>
            <ArrowLeft />
          </Link>
        </Button>
        <div className="flex shrink-0 items-center border-r pr-2.5">
          <Image src="/logo-white.png" alt="AINNOVAQ" width={26} height={26} className="hidden dark:block" />
          <Image src="/logo-black.png" alt="AINNOVAQ" width={26} height={26} className="dark:hidden" />
        </div>
        <div className="flex min-w-0 flex-col">
          <b className="truncate text-[13.5px]">{takeoff.data.projectName}</b>
          <span className="truncate text-[11.5px] text-subtle">Presupuesto · del metrado aprobado</span>
        </div>
        <span className="flex-1" />
        <ThemeToggle />
      </header>
      <div className="overflow-y-auto">
        <div className="mx-auto my-10 flex max-w-[720px] flex-col gap-3.5 px-4">
          <div className="flex flex-col gap-2.5 rounded-xl border bg-card p-4">
            <div className="flex items-center gap-2.5">
              <OctagonAlert className="size-5.5 text-danger" />
              <h2 className="text-[17px] font-semibold">{missing.length ? "No se puede generar el presupuesto" : "Ya se puede generar el presupuesto"}</h2>
            </div>
            {missing.length ? (
              <p className="text-[13px] text-muted-foreground">
                {missing.length === 1 ? "1 partida del metrado aprobado no tiene" : `${missing.length} partidas del metrado aprobado no tienen`} costo unitario vigente. Agrega el costo en el
                catálogo (o importa el suplemento del mes) y vuelve a generar.
              </p>
            ) : (
              <p className="text-[13px] text-muted-foreground">Todas las partidas del metrado aprobado tienen costo unitario.</p>
            )}
            {missing.length > 0 && (
              <table className="data-table text-[13px]">
                <thead>
                  <tr>
                    <th>Código</th>
                    <th>Partida</th>
                    <th className="num">Und</th>
                    <th className="num">Metrado</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {missing.map((l) => (
                    <tr key={l.workItemId}>
                      <td className="font-mono text-subtle">{l.catalogCode}</td>
                      <td>{l.name}</td>
                      <td className="num font-mono">{l.unit}</td>
                      <td className="num font-mono">{n2(l.quantity)}</td>
                      <td className="num">
                        <Button variant="outline" size="sm" asChild>
                          <Link href={`/catalogo?buscar=${encodeURIComponent(l.catalogCode)}`}>
                            <Plus />
                            Costo
                          </Link>
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
            <div className="flex flex-wrap justify-end gap-2">
              <Button variant="ghost" disabled={catalog.isFetching} onClick={() => void catalog.refetch()}>
                <RefreshCw />
                Revisar de nuevo
              </Button>
              <Button variant="outline" asChild>
                <Link href="/catalogo/importar">
                  <FileUp />
                  Importar suplemento
                </Link>
              </Button>
              <Button
                disabled={missing.length > 0 || busy || !takeoff.data.approved}
                title={missing.length ? "Faltan costos unitarios" : "Generar el presupuesto"}
                onClick={async () => {
                  setBusy(true);
                  await generateBudget(takeoffId, (path) => router.replace(path));
                  setBusy(false);
                }}
              >
                <Calculator />
                Generar presupuesto
              </Button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
