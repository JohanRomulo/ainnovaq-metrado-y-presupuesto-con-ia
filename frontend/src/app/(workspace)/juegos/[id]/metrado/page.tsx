import type { Metadata } from "next";

import { TakeoffWorkspace } from "@/features/takeoff/components/takeoff-workspace";

export const metadata: Metadata = { title: "Metrado · AINNOVAQ" };

export default async function TakeoffPage({ params }: PageProps<"/juegos/[id]/metrado">) {
  const { id } = await params;
  return <TakeoffWorkspace drawingSetId={Number(id)} />;
}
