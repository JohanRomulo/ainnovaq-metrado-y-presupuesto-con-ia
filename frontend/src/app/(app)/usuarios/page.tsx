import type { Metadata } from "next";

import { UsersScreen } from "@/features/settings/components/users-screen";

export const metadata: Metadata = { title: "Usuarios · AINNOVAQ" };

export default function Page() {
  return <UsersScreen />;
}
