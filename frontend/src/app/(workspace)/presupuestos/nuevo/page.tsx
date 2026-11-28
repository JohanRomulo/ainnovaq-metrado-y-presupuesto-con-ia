import type { Metadata } from "next";

import { MissingCosts } from "@/features/budget/components/missing-costs";

export const metadata: Metadata = { title: "Presupuesto · AINNOVAQ" };

export default async function NewBudgetPage({ searchParams }: PageProps<"/presupuestos/nuevo">) {
  const { metrado } = await searchParams;
  return <MissingCosts takeoffId={Number(metrado)} />;
}
