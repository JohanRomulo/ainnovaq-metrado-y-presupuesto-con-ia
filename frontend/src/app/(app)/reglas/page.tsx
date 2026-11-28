import type { Metadata } from "next";

import { RulesScreen } from "@/features/settings/components/rules-screen";
import { RULES_TABS, type RulesTab } from "@/features/settings/rules-tabs";

export const metadata: Metadata = { title: "Reglas · AINNOVAQ" };

export default async function ReglasPage({ searchParams }: PageProps<"/reglas">) {
  const { tipo } = await searchParams;
  const tab = RULES_TABS.includes(tipo as RulesTab) ? (tipo as RulesTab) : "metrado";
  return <RulesScreen initialTab={tab} />;
}
