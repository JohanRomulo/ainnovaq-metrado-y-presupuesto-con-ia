import { Suspense } from "react";

import { Sidebar } from "@/components/shell/sidebar";
import { SessionProvider } from "@/lib/session";

export default function AppLayout({ children }: LayoutProps<"/">) {
  return (
    <Suspense>
      <SessionProvider>
        <div className="grid h-screen grid-cols-[240px_minmax(0,1fr)] max-[900px]:grid-cols-[60px_minmax(0,1fr)]">
          <Sidebar />
          <div className="flex min-w-0 flex-col overflow-auto">{children}</div>
        </div>
      </SessionProvider>
    </Suspense>
  );
}
