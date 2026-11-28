import { cn } from "@/lib/utils";

const TONES = {
  warning: "border-warning-border bg-warning-bg text-warning",
  danger: "border-danger-border bg-danger-bg text-danger",
  success: "border-success-border bg-success-bg text-success",
  info: "border-info-border bg-info-bg text-info",
  violet: "border-violet-border bg-violet-bg text-violet",
} as const;

export type BadgeTone = keyof typeof TONES;

export function Badge({ children, tone, title, className }: { children: React.ReactNode; tone?: BadgeTone; title?: string; className?: string }) {
  return (
    <span
      title={title}
      className={cn(
        "inline-flex h-[18px] shrink-0 items-center gap-1 rounded-full border px-1.5 text-[11px] font-medium whitespace-nowrap [&_svg]:size-3!",
        tone ? TONES[tone] : "border-border text-muted-foreground",
        className,
      )}
    >
      {children}
    </span>
  );
}
