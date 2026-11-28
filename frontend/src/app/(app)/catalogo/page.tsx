import type { Metadata } from "next";

import { CatalogScreen } from "@/features/catalog/components/catalog-screen";

export const metadata: Metadata = { title: "Partidas y costos · AINNOVAQ" };

export default function CatalogPage() {
  return <CatalogScreen />;
}
