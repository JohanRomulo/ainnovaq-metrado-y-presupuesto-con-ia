"use client";

import { useQueryClient } from "@tanstack/react-query";
import { Ban, Check, Circle, CircleCheckBig, LoaderCircle, OctagonAlert, RefreshCw, Ruler, Square } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { toast } from "sonner";

import { Notice } from "@/components/notice";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";
import { Button } from "@/components/ui/button";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

import { statusKey, useProcessing, useResult } from "../data";
import { LegendBlocks } from "./legend-blocks";

const PHASES = [
  { label: "Leyendo el DXF y las capas", phase: "READING" },
  { label: "Identificando los elementos (IA)", phase: "IDENTIFYING" },
  { label: "Ubicando cada elemento en su vista", phase: "LOCATING" },
  { label: "Apartando cortes, detalles y otras especialidades", phase: "LOCATING" },
  { label: "Calculando el metrado", phase: "CALCULATING" },
  { label: "Validando con el RNE", phase: "CALCULATING" },
] as const;
const ORDER = ["READING", "IDENTIFYING", "LOCATING", "CALCULATING"];

function progressOf(phase: string, done: number, total: number): number {
  const files = total ? done / total : 0;
  switch (phase) {
    case "READING":
      return 3;
    case "IDENTIFYING":
      return 5 + files * 75;
    case "LOCATING":
      return 5 + files * 75 + 5;
    case "CALCULATING":
      return 90;
    default:
      return 0;
  }
}

export function StepProcess({ projectId, setId }: { projectId: number; setId: number }) {
  const queryClient = useQueryClient();
  const [running, setRunning] = useState(true);
  const status = useProcessing(setId, running);
  const started = useRef(false);
  const s = status.data;
  const done = s?.status === "DONE";
  const failed = s?.status === "FAILED";
  const stopped = s?.status === "CANCELLED";
  const result = useResult(setId, done);

  const start = async () => {
    try {
      await unwrap(api.POST("/api/drawing-sets/{id}/process", { params: { path: { id: setId } }, body: { onlyKeptViews: status.data?.onlyKeptViews ?? false } }));
      setRunning(true);
      await queryClient.invalidateQueries({ queryKey: statusKey(setId) });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };

  const stop = async () => {
    try {
      await unwrap(api.POST("/api/drawing-sets/{id}/process/cancel", { params: { path: { id: setId } } }));
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
    await queryClient.invalidateQueries({ queryKey: statusKey(setId) });
  };

  useEffect(() => {
    if (started.current || status.isLoading || status.data !== null) return;
    started.current = true;
    void start();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [status.isLoading, status.data]);

  const ended = done || failed || stopped;
  const notified = useRef(false);
  useEffect(() => {
    if (!ended || notified.current) return;
    notified.current = true;
    setRunning(false);
    if (done) toast.success("Planos procesados: ya puedes revisar el metrado");
  }, [ended, done]);

  const phase = s?.phase ?? "READING";
  const percent = done ? 100 : s ? progressOf(phase, s.processedFiles ?? 0, s.totalFiles ?? 1) : 0;
  const current = ORDER.indexOf(phase);

  return (
    <div className="rounded-xl border bg-card p-4">
      <div className="flex items-center gap-3">
        {done ? (
          <CircleCheckBig className="size-5.5 text-success" />
        ) : failed ? (
          <OctagonAlert className="size-5.5 text-danger" />
        ) : stopped ? (
          <Ban className="size-5.5 text-subtle" />
        ) : (
          <LoaderCircle className="spinning size-5.5 text-info" />
        )}
        <div className="flex-1">
          <h2 className="text-base font-semibold">{done ? "Planos procesados" : failed ? "No se pudo procesar" : stopped ? "Procesado detenido" : "Procesando los planos…"}</h2>
          <div className="text-[12.5px] text-subtle">
            {done
              ? "Puedes cerrar esta ventana: el resultado queda guardado en el proyecto."
              : failed
                ? "Revisa el motivo y vuelve a intentar."
                : stopped
                  ? "Lo detuviste. Puedes volver a intentarlo cuando quieras."
                  : `Puedes cerrar esta pestaña o seguir en otra pantalla: el procesado continúa hasta terminar o hasta que lo detengas. ${s ? `${s.processedFiles ?? 0} de ${s.totalFiles ?? 0} archivos con la IA.` : ""}`}
          </div>
        </div>
        <b className="font-mono text-xl">{Math.round(percent)} %</b>
      </div>
      <div className="my-3.5 h-2 overflow-hidden rounded-full bg-elevated">
        <span className={cn("block h-full rounded-full transition-[width] duration-500", done ? "bg-success" : failed ? "bg-danger" : stopped ? "bg-subtle" : "bg-info")} style={{ width: `${percent}%` }} />
      </div>
      <ol className="grid grid-cols-3 gap-x-4 gap-y-2 max-[900px]:grid-cols-1">
        {PHASES.map((p) => {
          const at = ORDER.indexOf(p.phase);
          const state = done || at < current ? "done" : at === current && !failed && !stopped ? "current" : "next";
          return (
            <li
              key={p.label}
              className={cn(
                "flex items-center gap-2 text-[13px] text-subtle",
                state === "done" && "text-muted-foreground",
                state === "current" && "font-medium text-foreground",
              )}
            >
              {state === "done" ? (
                <Check className="size-3.5 text-success" />
              ) : state === "current" ? (
                <LoaderCircle className="spinning size-3.5" />
              ) : (
                <Circle className="size-3.5" />
              )}
              {p.label}
            </li>
          );
        })}
      </ol>
      {s?.status === "RUNNING" && (
        <div className="mt-4 flex justify-end">
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="outline">
                <Square />
                Detener
              </Button>
            </AlertDialogTrigger>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>¿Detener el procesado?</AlertDialogTitle>
                <AlertDialogDescription>La IA dejará de trabajar en estos planos y se perderá lo avanzado. Podrás volver a procesarlos después.</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>Seguir procesando</AlertDialogCancel>
                <AlertDialogAction onClick={() => void stop()}>Detener</AlertDialogAction>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </div>
      )}
      {(failed || stopped) && (
        <div className="mt-4 flex flex-col gap-3">
          {failed && (
            <Notice tone="error" icon={OctagonAlert}>
              {errorMessage(s?.errorCode)}
            </Notice>
          )}
          <div className="flex justify-end">
            <Button
              onClick={() => {
                notified.current = false;
                void start();
              }}
            >
              <RefreshCw />
              Volver a intentar
            </Button>
          </div>
        </div>
      )}
      {done && (
        <>
          <div className="mt-4 grid grid-cols-4 gap-3 max-[900px]:grid-cols-2">
            <Kpi label="Elementos identificados" value={result.data?.elements} />
            <Kpi label="Para revisar" value={result.data?.review} className="text-warning" />
            <Kpi label="Apartados con motivo" value={result.data?.setAside} />
            <Kpi label="Alturas sugeridas" value={result.data?.heights} className="text-info" />
          </div>
          {s?.onlyKeptViews && (
            <div className="mt-3">
              <Notice tone="info">
                Se procesaron solo las vistas que dejaste: <b>{s.leftOutCandidates ?? 0}</b> objetos del dibujo quedaron fuera (también marcos y rótulos) y no se guardaron. Si un elemento
                real falta, revisa el contorno de su vista en el paso 3.
              </Notice>
            </div>
          )}
          <LegendBlocks setId={setId} enabled={done} />
          <div className="mt-4 flex flex-wrap justify-end gap-2">
            <Button variant="outline" asChild>
              <Link href={`/proyectos/${projectId}`}>Volver al proyecto</Link>
            </Button>
            <Button asChild>
              <Link href={`/juegos/${setId}/metrado`}>
                <Ruler />
                Abrir el espacio de metrado
              </Link>
            </Button>
          </div>
        </>
      )}
    </div>
  );
}

function Kpi({ label, value, className }: { label: string; value: number | undefined; className?: string }) {
  return (
    <div className="rounded-lg border bg-panel p-3">
      <span className="text-xs text-subtle">{label}</span>
      <div className={cn("mt-1.5 text-[28px] font-semibold tracking-tight", className)}>{value ?? "…"}</div>
    </div>
  );
}
