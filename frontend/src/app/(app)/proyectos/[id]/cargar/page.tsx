import type { Metadata } from "next";

import { type Step, UploadWizard } from "@/features/upload/components/upload-wizard";

export const metadata: Metadata = { title: "Cargar planos · AINNOVAQ" };

export default async function UploadPage({ params, searchParams }: PageProps<"/proyectos/[id]/cargar">) {
  const { id } = await params;
  const { juego, paso } = await searchParams;
  const setId = Number(juego);
  const step = Math.min(4, Math.max(1, Number(paso) || 1)) as Step;
  return <UploadWizard projectId={Number(id)} setId={Number.isFinite(setId) && setId > 0 ? setId : null} step={step} />;
}
