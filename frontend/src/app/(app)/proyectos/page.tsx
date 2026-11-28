import type { Metadata } from "next";

import { ProjectList } from "@/features/projects/components/project-list";
import { STATUSES, type ShownStatus } from "@/features/projects/labels";

export const metadata: Metadata = { title: "Proyectos · AINNOVAQ" };

export default async function ProyectosPage({ searchParams }: PageProps<"/proyectos">) {
  const { estado, nuevo } = await searchParams;
  const status = typeof estado === "string" && estado in STATUSES ? (estado as ShownStatus) : "";
  return <ProjectList initialStatus={status} openNew={nuevo === "1"} />;
}
