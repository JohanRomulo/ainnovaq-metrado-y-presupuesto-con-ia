import { toast } from "sonner";

import { ApiError } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

export const selectClass = "h-8 w-full rounded-md border bg-background px-2 text-[13px] text-foreground";

export function Field({ label, help, error, className, children }: { label: string; help?: React.ReactNode; error?: boolean; className?: string; children: React.ReactNode }) {
  return (
    <label className={cn("flex min-w-0 flex-col gap-1 text-xs text-subtle", className)}>
      {label}
      {children}
      {help && <span className={cn("text-xs", error ? "text-danger" : "text-subtle")}>{help}</span>}
    </label>
  );
}

export function toastError(e: unknown) {
  toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
}

export function decimal(text: string): number | null {
  const n = Number(text.trim().replace(",", "."));
  return text.trim() !== "" && Number.isFinite(n) ? n : null;
}

export function Switch({ on, disabled, title, onChange }: { on: boolean; disabled?: boolean; title?: string; onChange: (on: boolean) => void }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={on}
      title={title}
      disabled={disabled}
      onClick={() => onChange(!on)}
      className={cn(
        "relative inline-flex h-5 w-9 shrink-0 items-center rounded-full border transition-colors disabled:cursor-not-allowed disabled:opacity-50",
        on ? "border-success-border bg-success" : "bg-elevated",
      )}
    >
      <span className={cn("absolute size-3.5 rounded-full bg-white shadow transition-[left]", on ? "left-[18px]" : "left-[2px]")} />
    </button>
  );
}
