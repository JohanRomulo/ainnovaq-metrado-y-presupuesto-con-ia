import type { Metadata } from "next";

import { AccountScreen } from "@/features/settings/components/account-screen";

export const metadata: Metadata = { title: "Mi cuenta · AINNOVAQ" };

export default function Page() {
  return <AccountScreen />;
}
