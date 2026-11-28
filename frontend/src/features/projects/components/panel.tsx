"use client";

import { BadgeCheck, Calculator, ChevronRight, FileUp, FolderOpen, FolderPlus, Plus, Ruler, Upload } from "lucide-react";
import Link from "next/link";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/messages";
import { useSession } from "@/lib/session";

import { type Movement, movementText, STATUSES, type ShownStatus, useDashboard, when } from "../data";

const KPIS: { status: ShownStatus; icon: typeof Ruler; color: string; key: "inTakeoff" | "inBudget" | "delivered" | "withoutDrawings" }[] = [
  { status: "IN_TAKEOFF", icon: Ruler, color: "var(--warning)", key: "inTakeoff" },
  { status: "IN_BUDGET", icon: Calculator, color: "var(--info)", key: "inBudget" },
  { status: "DELIVERED", icon: BadgeCheck, color: "var(--success)", key: "delivered" },
  { status: "WITHOUT_DRAWINGS", icon: FolderOpen, color: "var(--muted-foreground)", key: "withoutDrawings" },
];

const ICONS: Record<string, { icon: typeof Ruler; color: string }> = {
  PROJECT_CREATED: { icon: FolderPlus, color: "var(--muted-foreground)" },
  DRAWING_SET_UPLOADED: { icon: Upload, color: "var(--violet)" },
  TAKEOFF_APPROVED: { icon: BadgeCheck, color: "var(--success)" },
  BUDGET_GENERATED: { icon: Calculator, color: "var(--info)" },
  CATALOG_IMPORTED: { icon: FileUp, color: "var(--muted-foreground)" },
};

const greeting = () => {
  const h = new Date().getHours();
  return h < 12 ? "Buenos días" : h < 19 ? "Buenas tardes" : "Buenas noches";
};

export function Panel() {
  const dashboard = useDashboard();
  const session = useSession();
  const d = dashboard.data;
  return (
    <>
      <TopBar crumbs={["Panel"]} />
      <Page>
        <PageHeader
          title={`${greeting()}${session.user ? `, ${session.user.name.split(" ")[0]}` : ""}`}
          text="Lo que está en curso y lo que espera tu revisión."
          actions={
            <Button asChild>
              <Link href="/proyectos?nuevo=1">
                <Plus />
                Nuevo proyecto
              </Link>
            </Button>
          }
        />
        {dashboard.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
        <div className="grid grid-cols-4 gap-3.5 max-[1100px]:grid-cols-2">
          {KPIS.map((k) => (
            <Link key={k.status} href={`/proyectos?estado=${k.status}`} className="rounded-xl border bg-card p-4 transition-colors hover:bg-elevated">
              <div className="flex justify-between">
                <span className="text-muted-foreground">{STATUSES[k.status].label}</span>
                <span className="grid size-9 place-items-center rounded-lg border">
                  <k.icon className="size-4.5" style={{ color: k.color }} />
                </span>
              </div>
              <div className="mt-1.5 text-[28px] font-semibold tracking-tight">{d ? d.projects?.[k.key] ?? 0 : "…"}</div>
              <span className="text-xs text-subtle">proyectos</span>
            </Link>
          ))}
        </div>
        <div className="grid grid-cols-2 gap-3.5 max-[1100px]:grid-cols-1">
          <section className="rounded-xl border bg-card">
            <div className="flex flex-wrap items-baseline gap-2 border-b px-4 py-3">
              <h2 className="text-[15px] font-semibold">Pendientes de revisión</h2>
              <span className="text-xs text-subtle">elementos que la IA marcó para revisar</span>
            </div>
            <div className="p-2">
              {d && !d.pendingReview?.length && <div className="p-6 text-center text-subtle">Nada espera revisión.</div>}
              {(d?.pendingReview ?? []).map((p) => (
                <Link
                  key={p.drawingSetId}
                  href={`/juegos/${p.drawingSetId}/metrado`}
                  className="flex items-center gap-3 rounded-lg px-2.5 py-2 hover:bg-elevated"
                >
                  <div className="min-w-0 flex-1">
                    <b className="block truncate">{p.projectName}</b>
                    <span className="text-xs text-subtle">
                      {p.clientName} · planos v{p.drawingSetVersion}
                    </span>
                  </div>
                  <Badge tone={STATUSES[(p.status as ShownStatus) ?? "IN_TAKEOFF"]?.tone}>{STATUSES[(p.status as ShownStatus) ?? "IN_TAKEOFF"]?.label}</Badge>
                  <Badge tone="warning">{p.pendingElements} por revisar</Badge>
                  <ChevronRight className="size-4 text-subtle" />
                </Link>
              ))}
            </div>
          </section>
          <section className="rounded-xl border bg-card">
            <div className="border-b px-4 py-3">
              <h2 className="text-[15px] font-semibold">Últimos movimientos</h2>
            </div>
            <Timeline movements={d?.movements ?? []} empty={d ? "Todavía no hay movimientos." : "…"} link />
          </section>
        </div>
      </Page>
    </>
  );
}

export function Timeline({ movements, empty, link }: { movements: Movement[]; empty: string; link?: boolean }) {
  if (!movements.length) return <div className="p-6 text-center text-subtle">{empty}</div>;
  return (
    <ul className="flex flex-col p-2">
      {movements.map((m, i) => {
        const { title, detail } = movementText(m);
        const { icon: Icon, color } = ICONS[m.type ?? ""] ?? ICONS.PROJECT_CREATED;
        const body = (
          <>
            <span className="grid size-8 shrink-0 place-items-center rounded-full border bg-panel">
              <Icon className="size-4" style={{ color }} />
            </span>
            <div className="min-w-0 flex-1">
              <b className="block">{title}</b>
              <span className="block truncate text-xs text-subtle">{detail}</span>
            </div>
            <span className="text-xs whitespace-nowrap text-subtle">{when(m.at)}</span>
          </>
        );
        return (
          <li key={`${m.type}-${m.at}-${i}`}>
            {link && m.projectId ? (
              <Link href={`/proyectos/${m.projectId}`} className="flex items-center gap-3 rounded-lg px-2.5 py-2 hover:bg-elevated">
                {body}
              </Link>
            ) : (
              <div className="flex items-center gap-3 px-2.5 py-2">{body}</div>
            )}
          </li>
        );
      })}
    </ul>
  );
}
