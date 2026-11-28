import { Fragment } from "react";

import { ThemeToggle } from "@/components/theme-toggle";

export function TopBar({ crumbs, actions }: { crumbs: string[]; actions?: React.ReactNode }) {
  return (
    <header className="flex h-[52px] shrink-0 items-center gap-2.5 border-b px-[18px]">
      <span className="min-w-0 truncate font-medium text-muted-foreground">
        {crumbs.map((crumb, i) => (
          <Fragment key={i}>
            {i > 0 && " / "}
            {i === crumbs.length - 1 ? <b className="text-foreground">{crumb}</b> : crumb}
          </Fragment>
        ))}
      </span>
      <span className="flex-1" />
      {actions}
      <ThemeToggle />
    </header>
  );
}

export function Page({ children }: { children: React.ReactNode }) {
  return <div className="flex flex-col gap-[18px] px-[26px] pt-[22px] pb-10">{children}</div>;
}

export function PageHeader({ title, text, actions }: { title: string; text?: string; actions?: React.ReactNode }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-3">
      <div className="min-w-0">
        <h1 className="text-xl font-semibold tracking-tight">{title}</h1>
        {text && <p className="mt-1 text-muted-foreground">{text}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
    </div>
  );
}
