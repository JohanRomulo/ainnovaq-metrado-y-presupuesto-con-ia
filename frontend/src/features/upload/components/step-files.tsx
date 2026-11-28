"use client";

import { ArrowRight, Copy, FileCheck2, FileWarning, Info, LoaderCircle, Trash2, UploadCloud, X } from "lucide-react";
import { useRef, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { ApiError } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

import { acceptedName, prepare, type PreparedFile, size, upload } from "../files";
import { WizardFooter } from "./upload-wizard";

export function StepFiles({ projectId, onUploaded }: { projectId: number; onUploaded: (setId: number) => void }) {
  const [files, setFiles] = useState<PreparedFile[]>([]);
  const [over, setOver] = useState(false);
  const [progress, setProgress] = useState<number | null>(null);
  const input = useRef<HTMLInputElement>(null);

  const add = (list: FileList | null) => {
    for (const file of [...(list ?? [])]) {
      const key = `${file.name}-${file.size}-${file.lastModified}-${Math.random()}`;
      if (!acceptedName(file.name)) {
        setFiles((f) => [...f, { key, name: file.name, size: file.size, blob: null, hash: null, state: "error", error: "Solo se aceptan archivos .dxf o .dxf.gz" }]);
        continue;
      }
      setFiles((f) => [...f, { key, name: file.name, size: file.size, blob: null, hash: null, state: "preparing" }]);
      prepare(file)
        .then((p) => setFiles((f) => f.map((x) => (x.key === key ? { ...x, ...p, state: "ready" } : x))))
        .catch(() => setFiles((f) => f.map((x) => (x.key === key ? { ...x, state: "error", error: "No se pudo leer el archivo (¿está dañado?)" } : x))));
    }
  };

  const firstOf = new Map<string, string>();
  for (const f of files) if (f.hash && !firstOf.has(f.hash)) firstOf.set(f.hash, f.key);
  const repeatedOf = (f: PreparedFile) => (f.hash && firstOf.get(f.hash) !== f.key ? files.find((x) => x.key === firstOf.get(f.hash!)) : undefined);
  const repeated = files.filter((f) => repeatedOf(f));
  const ready = files.filter((f) => f.state === "ready" && !repeatedOf(f));
  const preparing = files.some((f) => f.state === "preparing");
  const failed = files.some((f) => f.state === "error");

  const reason = !files.length
    ? "Agrega al menos un DXF"
    : preparing
      ? "Preparando los archivos…"
      : repeated.length
        ? "Quita el archivo repetido"
        : failed
          ? "Quita los archivos con error"
          : undefined;

  const send = async () => {
    setProgress(0);
    try {
      const set = await upload(projectId, ready, "", setProgress);
      onUploaded(set.id!);
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
      setProgress(null);
    }
  };

  const original = ready.reduce((n, f) => n + f.size, 0);
  const compressed = ready.reduce((n, f) => n + (f.blob?.size ?? 0), 0);

  return (
    <>
      <div className="rounded-xl border bg-card p-4">
        <label
          className={cn("drop-zone", over && "over")}
          onDragOver={(ev) => {
            ev.preventDefault();
            setOver(true);
          }}
          onDragLeave={() => setOver(false)}
          onDrop={(ev) => {
            ev.preventDefault();
            setOver(false);
            add(ev.dataTransfer.files);
          }}
        >
          <UploadCloud className="size-7.5" />
          <b>Arrastra aquí los DXF del juego de planos</b>
          <span className="text-[12.5px] text-subtle">o haz clic para elegirlos · .dxf o .dxf.gz · varios a la vez · se comprimen antes de subir</span>
          <input
            ref={input}
            type="file"
            multiple
            accept=".dxf,.gz"
            hidden
            onChange={(ev) => {
              add(ev.target.files);
              ev.target.value = "";
            }}
          />
        </label>
        {files.length > 0 && (
          <div className="mt-3.5 flex flex-col gap-2">
            {files.map((f) => {
              const twin = repeatedOf(f);
              return (
                <div
                  key={f.key}
                  className={cn(
                    "flex items-center gap-3 rounded-lg border bg-panel px-3 py-2.5",
                    (twin || f.state === "error") && "border-warning-border bg-warning-bg",
                  )}
                >
                  {f.state === "preparing" ? (
                    <LoaderCircle className="spinning size-5 shrink-0 text-info" />
                  ) : twin ? (
                    <Copy className="size-5 shrink-0 text-warning" />
                  ) : f.state === "error" ? (
                    <FileWarning className="size-5 shrink-0 text-warning" />
                  ) : (
                    <FileCheck2 className="size-5 shrink-0 text-success" />
                  )}
                  <div className="min-w-0 flex-1">
                    <b className="block truncate">{f.name}</b>
                    <div className={cn("text-xs", twin || f.state === "error" ? "text-warning" : "text-subtle")}>
                      {twin
                        ? `Tiene el mismo contenido que ${twin.name}: no se sube dos veces.`
                        : f.state === "error"
                          ? f.error
                          : f.state === "preparing"
                            ? `${size(f.size)} · preparando…`
                            : `${size(f.size)} · comprimido en ${size(f.blob!.size)}`}
                    </div>
                    {progress != null && f.state === "ready" && !twin && (
                      <div className="mt-1.5 h-[5px] overflow-hidden rounded-full bg-elevated">
                        <span className="block h-full rounded-full bg-info" style={{ width: `${progress * 100}%` }} />
                      </div>
                    )}
                  </div>
                  {twin ? (
                    <Badge tone="warning">Repetido</Badge>
                  ) : f.state === "ready" ? (
                    <Badge tone={progress === 1 ? "success" : undefined}>{progress === 1 ? "Subido" : progress != null ? "Subiendo" : "Listo"}</Badge>
                  ) : null}
                  {progress == null &&
                    (twin ? (
                      <Button variant="outline" size="sm" onClick={() => setFiles((list) => list.filter((x) => x.key !== f.key))}>
                        <Trash2 />
                        Quitar
                      </Button>
                    ) : (
                      <Button variant="ghost" size="icon-xs" title="Quitar" onClick={() => setFiles((list) => list.filter((x) => x.key !== f.key))}>
                        <X />
                      </Button>
                    ))}
                </div>
              );
            })}
            {ready.length > 0 && !preparing && (
              <div className="text-xs text-subtle">
                {ready.length} {ready.length === 1 ? "archivo" : "archivos"} · {size(original)} en total, se envían {size(compressed)} comprimidos
              </div>
            )}
          </div>
        )}
        <Notice tone="info" icon={Info} className="mt-3">
          Sube todas las láminas del juego (arquitectura, estructuras, instalaciones) en uno o varios archivos. Si un archivo ya está en otra versión del
          proyecto, se avisa en el paso siguiente. Al subir una versión nueva, el metrado conserva las correcciones de la anterior y muestra lo que
          cambió.
        </Notice>
      </div>
      <WizardFooter
        reason={reason}
        next={
          <Button disabled={!!reason || progress != null} onClick={() => void send()}>
            {progress != null ? <LoaderCircle className="spinning" /> : null}
            {progress != null ? `Subiendo ${Math.round(progress * 100)} %` : "Subir y seguir"}
            {progress == null && <ArrowRight />}
          </Button>
        }
      />
    </>
  );
}
