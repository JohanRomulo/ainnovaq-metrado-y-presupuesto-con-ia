"use client";

import { ShieldAlert, ShieldCheck } from "lucide-react";
import { useRef, useState } from "react";

import { money, n2 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useBudgetActions } from "../actions";
import { costBySpecialty, share, SPECIALTIES } from "../rules";
import type { Budget, BudgetIndex } from "../types";

const MARGIN_SCALE = 30;

export function BudgetTotals({ b, index, readOnly }: { b: Budget; index: BudgetIndex; readOnly: boolean }) {
  const actions = useBudgetActions(b, readOnly);
  const bySpecialty = costBySpecialty(b, index);
  const ok = b.withinMargin;

  const save = (field: "overheadPercentage" | "profitPercentage", value: number) => {
    if (value === b[field]) return;
    if (field === "overheadPercentage") void actions.percentages(value, b.profitPercentage);
    else void actions.percentages(b.overheadPercentage, value);
  };

  return (
    <section className="budget-totals" aria-label="Totales del presupuesto">
      <div className="cells">
        <div className="cell">
          <small>Costo directo</small>
          <b>{money(b.directCost)}</b>
        </div>
        <div className="cell">
          <small>
            Gastos generales
            <Percentage value={b.overheadPercentage} disabled={readOnly || actions.busy} onSave={(v) => save("overheadPercentage", v)} label="Gastos generales" /> %
          </small>
          <b>{money(b.overheadAmount)}</b>
        </div>
        <div className="cell">
          <small>
            Utilidad
            <Percentage value={b.profitPercentage} disabled={readOnly || actions.busy} onSave={(v) => save("profitPercentage", v)} label="Utilidad" danger={!ok} /> %
          </small>
          <b>{money(b.profitAmount)}</b>
        </div>
        <div className="cell margin">
          <small>
            {ok ? (
              <>
                <ShieldCheck className="size-3.5 text-success" />
                Margen suficiente
              </>
            ) : (
              <>
                <ShieldAlert className="size-3.5 text-danger" />
                <b className="font-sans! text-[11.5px]! font-semibold! text-danger">Margen insuficiente</b>
              </>
            )}{" "}
            · mínima {n2(b.minProfitPercentage)} %
          </small>
          <div className="relative h-1.5 w-full min-w-[120px] rounded-full bg-elevated">
            <span
              className={cn("block h-full rounded-full", ok ? "bg-success" : "bg-danger")}
              style={{ width: `${Math.min(100, (b.profitPercentage / MARGIN_SCALE) * 100)}%` }}
            />
            <i
              className="absolute -top-[3px] h-3 w-0.5 bg-muted-foreground"
              style={{ left: `${Math.min(100, (b.minProfitPercentage / MARGIN_SCALE) * 100)}%` }}
              title="Utilidad mínima"
            />
          </div>
        </div>
        <div className="cell">
          <small>Subtotal</small>
          <b>{money(b.subtotal)}</b>
        </div>
        <div className="cell">
          <small>IGV {n2(b.vatPercentage)} %</small>
          <b>{money(b.vatAmount)}</b>
        </div>
        <div className="cell specialties">
          <small>Costo directo por especialidad</small>
          <div className="flex h-2.5 overflow-hidden rounded-full bg-elevated">
            {bySpecialty.map(([s, v]) => (
              <span key={s} className="block h-full" style={{ width: `${share(b, v)}%`, background: SPECIALTIES[s].color }} title={`${SPECIALTIES[s].name}: ${money(v)}`} />
            ))}
          </div>
          <div className="flex flex-wrap gap-2.5 text-[11px] text-muted-foreground">
            {bySpecialty.map(([s, v]) => (
              <span key={s} className="inline-flex items-center gap-1 whitespace-nowrap">
                <i className="inline-block size-2 rounded-full" style={{ background: SPECIALTIES[s].color }} />
                {SPECIALTIES[s].short} {n2(share(b, v))} %
              </span>
            ))}
          </div>
        </div>
      </div>
      <div className="cell total">
        <small>Total</small>
        <b>{money(b.total)}</b>
      </div>
    </section>
  );
}

function Percentage({ value, onSave, disabled, label, danger }: { value: number; onSave: (v: number) => void; disabled: boolean; label: string; danger?: boolean }) {
  const [text, setText] = useState<string | null>(null);
  const cancelled = useRef(false);
  const shown = text ?? n2(value);
  const commit = () => {
    if (text == null || cancelled.current) {
      cancelled.current = false;
      setText(null);
      return;
    }
    const v = parseFloat(text.replace(",", "."));
    setText(null);
    if (Number.isFinite(v) && v >= 0 && v <= 100) onSave(Math.round(v * 100) / 100);
  };
  return (
    <input
      aria-label={`${label} en porcentaje`}
      className={cn("rounded-md border bg-background", danger && "border-danger-border text-danger")}
      value={shown}
      disabled={disabled}
      inputMode="decimal"
      onFocus={(ev) => ev.target.select()}
      onChange={(ev) => setText(ev.target.value)}
      onBlur={commit}
      onKeyDown={(ev) => {
        if (ev.key === "Enter") ev.currentTarget.blur();
        if (ev.key === "Escape") {
          cancelled.current = true;
          ev.currentTarget.blur();
        }
      }}
    />
  );
}
