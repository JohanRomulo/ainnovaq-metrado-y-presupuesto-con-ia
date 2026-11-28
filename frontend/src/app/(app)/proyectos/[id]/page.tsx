import type { Metadata } from "next";

import { ProjectDetail } from "@/features/projects/components/project-detail";

export const metadata: Metadata = { title: "Proyecto · AINNOVAQ" };

export default async function ProyectoPage({ params }: PageProps<"/proyectos/[id]">) {
  const { id } = await params;
  return <ProjectDetail projectId={Number(id)} />;
}
