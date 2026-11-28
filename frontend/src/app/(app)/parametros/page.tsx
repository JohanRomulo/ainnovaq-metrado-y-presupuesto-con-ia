import type { Metadata } from "next";

import { ParametersScreen } from "@/features/settings/components/parameters-screen";

export const metadata: Metadata = { title: "Parámetros · AINNOVAQ" };

export default function Page() {
  return <ParametersScreen />;
}
