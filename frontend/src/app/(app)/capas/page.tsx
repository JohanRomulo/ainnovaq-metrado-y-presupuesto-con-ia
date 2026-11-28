import type { Metadata } from "next";

import { LayersScreen } from "@/features/settings/components/layers-screen";

export const metadata: Metadata = { title: "Capas y bloques · AINNOVAQ" };

export default function Page() {
  return <LayersScreen />;
}
