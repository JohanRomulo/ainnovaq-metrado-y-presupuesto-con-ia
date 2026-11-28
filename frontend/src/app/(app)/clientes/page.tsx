import type { Metadata } from "next";

import { ClientsScreen } from "@/features/settings/components/clients-screen";

export const metadata: Metadata = { title: "Clientes · AINNOVAQ" };

export default function Page() {
  return <ClientsScreen />;
}
