import type { Metadata } from "next";

import { BudgetWorkspace } from "@/features/budget/components/budget-workspace";

export const metadata: Metadata = { title: "Presupuesto · AINNOVAQ" };

export default async function BudgetPage({ params }: PageProps<"/presupuestos/[id]">) {
  const { id } = await params;
  return <BudgetWorkspace budgetId={Number(id)} />;
}
