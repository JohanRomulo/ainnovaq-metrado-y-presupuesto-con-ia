"use client";

import { useQueryClient } from "@tanstack/react-query";
import { Info, LoaderCircle } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Dialog, DialogBody, DialogClose, DialogContent, DialogFooter, DialogHeader } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import { amount, codeOf, refreshCatalog, type UnitCost, type WorkItem } from "../data";

const today = () => new Date().toLocaleDateString("en-CA");

export function CostDialog({ item, latest, onClose }: { item: WorkItem; latest?: UnitCost; onClose: () => void }) {
  const queryClient = useQueryClient();
  const [labor, setLabor] = useState(latest ? String(latest.labor) : "");
  const [materials, setMaterials] = useState(latest ? String(latest.materials) : "");
  const [equipment, setEquipment] = useState(latest ? String(latest.equipment) : "");
  const [date, setDate] = useState(today());
  const [source, setSource] = useState("Revista Costos");
  const [busy, setBusy] = useState(false);

  const parts = [amount(labor), amount(materials), amount(equipment)];
  const total = parts.every((p) => p != null) ? parts.reduce((a, b) => a! + b!, 0)! : null;
  const problem = total == null ? "Mano de obra, materiales y equipo: números de 0 en adelante" : !date ? "Elige la fecha" : null;

  const save = async () => {
    setBusy(true);
    try {
      await unwrap(
        api.POST("/api/catalog/work-items/{id}/unit-costs", {
          params: { path: { id: item.id } },
          body: { date, source: source.trim() || undefined, laborCost: parts[0]!, materialsCost: parts[1]!, equipmentCost: parts[2]! },
        }),
      );
      await refreshCatalog(queryClient, item.id);
      toast.success(`Nuevo precio de ${codeOf(item)}: ${n2(total)}`);
      onClose();
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader title="Nuevo costo unitario" description={`${codeOf(item)} · ${item.name} · ${item.unit}`} />
        <DialogBody>
          <div className="grid grid-cols-3 gap-3">
            <Amount label="Mano de obra" value={labor} onChange={setLabor} autoFocus />
            <Amount label="Materiales" value={materials} onChange={setMaterials} />
            <Amount label="Equipo" value={equipment} onChange={setEquipment} />
          </div>
          <div className="flex items-baseline justify-between rounded-lg border bg-panel px-3 py-2">
            <span className="text-muted-foreground">Total</span>
            <b className="font-mono text-[15px]">{n2(total)}</b>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <label className="flex flex-col gap-1 text-xs text-subtle">
              Vigente desde
              <Input type="date" value={date} className="font-mono text-foreground" onChange={(ev) => setDate(ev.target.value)} />
            </label>
            <label className="flex flex-col gap-1 text-xs text-subtle">
              Fuente
              <Input value={source} maxLength={150} className="text-foreground" onChange={(ev) => setSource(ev.target.value)} />
            </label>
          </div>
          <Notice tone="info" icon={Info}>
            El precio anterior queda en el historial; los presupuestos ya generados no cambian.
          </Notice>
        </DialogBody>
        <DialogFooter>
          {problem && <span className="mr-auto self-center text-xs text-subtle">{problem}</span>}
          <DialogClose asChild>
            <Button variant="outline">Cancelar</Button>
          </DialogClose>
          <Button disabled={!!problem || busy} onClick={() => void save()}>
            {busy && <LoaderCircle className="animate-spin" />}
            Guardar precio
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function Amount({ label, value, onChange, autoFocus }: { label: string; value: string; onChange: (v: string) => void; autoFocus?: boolean }) {
  return (
    <label className="flex flex-col gap-1 text-xs text-subtle">
      {label}
      <Input
        autoFocus={autoFocus}
        value={value}
        inputMode="decimal"
        aria-invalid={value.trim() !== "" && amount(value) == null}
        className="text-right font-mono text-foreground"
        onChange={(ev) => onChange(ev.target.value)}
      />
    </label>
  );
}
