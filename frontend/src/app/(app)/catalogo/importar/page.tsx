import type { Metadata } from "next";

import { ImportScreen } from "@/features/catalog/components/import-screen";

export const metadata: Metadata = { title: "Importar suplemento · AINNOVAQ" };

export default function CatalogImportPage() {
  return <ImportScreen />;
}
