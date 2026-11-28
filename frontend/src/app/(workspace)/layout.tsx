import { Suspense } from "react";

import { SessionProvider } from "@/lib/session";

export default function WorkspaceLayout({ children }: LayoutProps<"/">) {
  return (
    <Suspense>
      <SessionProvider>{children}</SessionProvider>
    </Suspense>
  );
}
