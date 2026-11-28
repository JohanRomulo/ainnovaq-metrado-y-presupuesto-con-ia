import type { LucideIcon } from "lucide-react";

import { cn } from "@/lib/utils";

const TONES = {
  warning: "bg-warning-bg border-warning-border",
  error: "bg-danger-bg border-danger-border",
  info: "bg-elevated border-border",
} as const;

export function Notice({
  tone = "warning",
  icon: Icon,
  children,
  className,
}: {
  tone?: keyof typeof TONES;
  icon?: LucideIcon;
  children: React.ReactNode;
  className?: string;
}) {
  return (
    <div role={tone === "error" ? "alert" : "status"} className={cn("flex gap-2 rounded-lg border px-2.5 py-2 text-[12.5px]", TONES[tone], className)}>
      {Icon && <Icon className="mt-px" />}
      <div>{children}</div>
    </div>
  );
}
