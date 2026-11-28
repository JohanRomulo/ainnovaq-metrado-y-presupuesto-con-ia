"use client";

import { Check, X } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect } from "react";

import { Notice } from "@/components/notice";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

import { useDrawingSet, useProcessing, useProjectVersions } from "../data";
import { StepFiles } from "./step-files";
import { StepProcess } from "./step-process";
import { StepSheets } from "./step-sheets";
import { StepUnits } from "./step-units";

import "../upload.css";

export type Step = 1 | 2 | 3 | 4;

const STEPS: { title: string; text: string }[] = [
  { title: "Archivos", text: "Sube los DXF" },
  { title: "Unidades y escala", text: "Confirma cómo se lee" },
  { title: "Láminas y vistas", text: "Revisa lo que encontró la IA" },
  { title: "Procesar", text: "La IA identifica y metra" },
];

export function WizardFooter({
  onBack,
  reason,
  next,
}: {
  onBack?: () => void;
  reason?: string;
  next?: React.ReactNode;
}) {
  return (
    <div className="flex flex-wrap items-center gap-2.5 pt-1">
      {onBack && (
        <Button variant="outline" onClick={onBack}>
          Atrás
        </Button>
      )}
      <span className="flex-1" />
      {reason && <span className="text-[12.5px] text-subtle">{reason}</span>}
      {next}
    </div>
  );
}

export function UploadWizard({ projectId, setId, step }: { projectId: number; setId: number | null; step: Step }) {
  const router = useRouter();
  const project = useProjectVersions(projectId);
  const set = useDrawingSet(setId);
  const go = (next: Step, set = setId) => router.replace(`/proyectos/${projectId}/cargar?${set ? `juego=${set}&` : ""}paso=${next}`);
  const current: Step = setId == null ? 1 : step;
  const job = useProcessing(setId ?? 0, false, setId != null && current < 4);
  const processing = setId != null && current < 4 && job.data?.status === "RUNNING";
  useEffect(() => {
    if (processing) router.replace(`/proyectos/${projectId}/cargar?juego=${setId}&paso=4`);
  }, [processing, router, projectId, setId]);
  const version = setId != null ? set.data?.version : Math.max(0, ...(project.data?.sets ?? []).map((s) => s.version ?? 0)) + 1;

  return (
    <>
      <TopBar crumbs={["Proyectos", project.data?.name ?? "…", "Cargar planos"]} />
      <Page>
        <div className="mx-auto flex w-full max-w-[1240px] flex-col gap-[18px]">
          <PageHeader
            title="Cargar planos"
            text={project.data ? `Versión ${version ?? ""} del juego de planos · ${project.data.name}` : undefined}
            actions={
              <Button variant="ghost" asChild>
                <Link href={`/proyectos/${projectId}`}>
                  <X />
                  {current === 4 ? "Cerrar" : "Cancelar"}
                </Link>
              </Button>
            }
          />
          {project.isError && <Notice tone="error">{project.error instanceof Error ? project.error.message : errorMessage(undefined)}</Notice>}
          <ol className="grid grid-cols-4 gap-2.5 max-[900px]:grid-cols-2">
            {STEPS.map((s, i) => {
              const n = (i + 1) as Step;
              const state = n < current ? "done" : n === current ? "current" : "next";
              const open = state === "done" && n > 1 && current < 4;
              return (
                <li
                  key={s.title}
                  onClick={open ? () => go(n) : undefined}
                  className={cn(
                    "flex items-center gap-2.5 rounded-lg border bg-panel px-3.5 py-3",
                    state === "current" && "border-muted-foreground bg-card",
                    open && "cursor-pointer hover:bg-elevated",
                  )}
                >
                  <span
                    className={cn(
                      "grid size-[26px] shrink-0 place-items-center rounded-full border border-border-strong text-xs font-semibold",
                      state === "done" && "border-success-border bg-success-bg text-success",
                      state === "current" && "border-foreground bg-foreground text-background",
                    )}
                  >
                    {state === "done" ? <Check className="size-3.5" /> : n}
                  </span>
                  <div className="min-w-0">
                    <b className="block truncate">{s.title}</b>
                    <small className="block truncate text-[11.5px] text-subtle">{s.text}</small>
                  </div>
                </li>
              );
            })}
          </ol>
          {current === 1 && <StepFiles projectId={projectId} onUploaded={(id) => go(2, id)} />}
          {current === 2 && setId != null && <StepUnits setId={setId} onBack={undefined} onNext={() => go(3)} />}
          {current === 3 && setId != null && <StepSheets setId={setId} onBack={() => go(2)} onNext={() => go(4)} />}
          {current === 4 && setId != null && <StepProcess projectId={projectId} setId={setId} />}
        </div>
      </Page>
    </>
  );
}
