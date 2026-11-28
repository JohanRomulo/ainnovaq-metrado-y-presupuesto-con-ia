"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Info, LoaderCircle, Plus } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { RoleGate } from "@/components/shell/role-gate";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
import { Button } from "@/components/ui/button";
import { Dialog, DialogBody, DialogClose, DialogContent, DialogFooter, DialogHeader } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { decimal, Field, toastError } from "../form";

type Parameters = components["schemas"]["BudgetParameterResponse"];
type Key = "overheadPercentage" | "profitPercentage" | "minProfitPercentage" | "vatPercentage" | "wastePercentage";

const FIELDS: { key: Key; label: string; text: string }[] = [
  { key: "overheadPercentage", label: "Gastos generales", text: "sobre el costo directo" },
  { key: "profitPercentage", label: "Utilidad", text: "sobre el costo directo" },
  { key: "minProfitPercentage", label: "Utilidad mínima", text: "debajo, el presupuesto avisa y no se entrega" },
  { key: "vatPercentage", label: "IGV", text: "sobre el subtotal" },
];

const today = () => new Date().toLocaleDateString("en-CA");

export function ParametersScreen() {
  const [creating, setCreating] = useState(false);
  const history = useQuery({ queryKey: ["budget-parameters"], queryFn: () => unwrap(api.GET("/api/catalog/budget-parameters")) });
  const list = history.data ?? [];
  const current = list.find((p) => (p.effectiveFrom ?? "") <= today());
  return (
    <>
      <TopBar crumbs={["Catálogo", "Parámetros"]} />
      <Page>
        <RoleGate roles={["ADMINISTRATOR"]}>
          <PageHeader
            title="Parámetros del presupuesto"
            text="Se aplican a los presupuestos que se generen desde la fecha de vigencia."
            actions={
              <Button onClick={() => setCreating(true)} disabled={!history.data}>
                <Plus />
                Nueva vigencia
              </Button>
            }
          />
          {history.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
          {history.data && !current && <Notice tone="warning">{errorMessage("NO_BUDGET_PARAMETERS")}</Notice>}
          <div className="grid grid-cols-4 gap-3.5 max-[1100px]:grid-cols-2">
            {FIELDS.map((f) => (
              <div key={f.key} className="rounded-xl border bg-card p-4">
                <span className="text-muted-foreground">{f.label}</span>
                <div className="mt-1.5 text-[28px] font-semibold tracking-tight">{current ? `${n2(current[f.key])} %` : "…"}</div>
                <span className="text-xs text-subtle">{f.text}</span>
              </div>
            ))}
          </div>
          <section className="rounded-xl border bg-card">
            <div className="border-b px-4 py-3">
              <h2 className="text-[15px] font-semibold">Desperdicio</h2>
            </div>
            <div className="flex flex-wrap items-center gap-2.5 p-4">
              <b className="font-mono text-xl">{current ? `${n2(current.wastePercentage)} %` : "…"}</b>
              <span className="text-muted-foreground">se suma a las partidas del metrado medidas por volumen, área o largo (no a las que se cuentan por unidad)</span>
            </div>
          </section>
          <div className="overflow-x-auto rounded-xl border bg-card">
            <table className="data-table min-w-[760px] text-[13px]">
              <thead>
                <tr>
                  <th>Vigente desde</th>
                  <th className="num">Gastos generales</th>
                  <th className="num">Utilidad</th>
                  <th className="num">Utilidad mínima</th>
                  <th className="num">IGV</th>
                  <th className="num">Desperdicio</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {list.map((p) => (
                  <tr key={p.id}>
                    <td className="font-mono">{p.effectiveFrom}</td>
                    {(["overheadPercentage", "profitPercentage", "minProfitPercentage", "vatPercentage", "wastePercentage"] as Key[]).map((k) => (
                      <td key={k} className="num font-mono">
                        {n2(p[k])} %
                      </td>
                    ))}
                    <td>
                      {p === current ? (
                        <Badge tone="success">Vigente</Badge>
                      ) : (p.effectiveFrom ?? "") > today() ? (
                        <Badge tone="info">Desde {p.effectiveFrom}</Badge>
                      ) : (
                        <Badge>Anterior</Badge>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </RoleGate>
      </Page>
      {creating && <ParametersDialog from={current ?? list[0]} onClose={() => setCreating(false)} />}
    </>
  );
}

function ParametersDialog({ from, onClose }: { from?: Parameters; onClose: () => void }) {
  const queryClient = useQueryClient();
  const [values, setValues] = useState<Record<Key, string>>(() => ({
    overheadPercentage: String(from?.overheadPercentage ?? ""),
    profitPercentage: String(from?.profitPercentage ?? ""),
    minProfitPercentage: String(from?.minProfitPercentage ?? ""),
    vatPercentage: String(from?.vatPercentage ?? ""),
    wastePercentage: String(from?.wastePercentage ?? ""),
  }));
  const [date, setDate] = useState(today());
  const [busy, setBusy] = useState(false);

  const parsed = Object.fromEntries(Object.entries(values).map(([k, v]) => [k, decimal(v)])) as Record<Key, number | null>;
  const bad = (k: Key) => parsed[k] == null || parsed[k]! < 0 || parsed[k]! > 100;
  const keys = Object.keys(values) as Key[];
  const problem = keys.some(bad)
    ? "Cada porcentaje va de 0 a 100"
    : parsed.minProfitPercentage! > parsed.profitPercentage!
      ? "La utilidad mínima no puede ser mayor que la utilidad"
      : !date
        ? "Elige la fecha"
        : null;

  const save = async () => {
    setBusy(true);
    try {
      await unwrap(
        api.POST("/api/catalog/budget-parameters", {
          body: {
            overheadPercentage: parsed.overheadPercentage!,
            profitPercentage: parsed.profitPercentage!,
            minProfitPercentage: parsed.minProfitPercentage!,
            vatPercentage: parsed.vatPercentage!,
            wastePercentage: parsed.wastePercentage!,
            effectiveFrom: date,
          },
        }),
      );
      await queryClient.invalidateQueries({ queryKey: ["budget-parameters"] });
      toast.success(`Parámetros vigentes desde ${date}`);
      onClose();
    } catch (e) {
      toastError(e);
    } finally {
      setBusy(false);
    }
  };

  const input = (k: Key, label: string) => (
    <Field label={`${label} (%)`}>
      <Input
        value={values[k]}
        inputMode="decimal"
        aria-invalid={bad(k)}
        className="text-right font-mono text-foreground"
        onChange={(ev) => setValues((v) => ({ ...v, [k]: ev.target.value }))}
      />
    </Field>
  );

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader title="Nueva vigencia de parámetros" />
        <DialogBody>
          <div className="grid grid-cols-2 gap-3">
            {input("overheadPercentage", "Gastos generales")}
            {input("profitPercentage", "Utilidad")}
            {input("minProfitPercentage", "Utilidad mínima")}
            {input("vatPercentage", "IGV")}
            {input("wastePercentage", "Desperdicio")}
            <Field label="Vigente desde">
              <Input type="date" value={date} className="font-mono text-foreground" onChange={(ev) => setDate(ev.target.value)} />
            </Field>
          </div>
          <Notice tone="info" icon={Info}>
            Los presupuestos ya generados no cambian; los nuevos toman estos valores desde esa fecha.
          </Notice>
        </DialogBody>
        <DialogFooter>
          {problem && <span className="mr-auto self-center text-xs text-subtle">{problem}</span>}
          <DialogClose asChild>
            <Button variant="outline">Cancelar</Button>
          </DialogClose>
          <Button disabled={!!problem || busy} onClick={() => void save()}>
            {busy && <LoaderCircle className="animate-spin" />}
            Guardar
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
