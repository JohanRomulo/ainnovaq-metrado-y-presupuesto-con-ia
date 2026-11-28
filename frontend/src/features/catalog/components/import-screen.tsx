"use client";

import { useQueryClient } from "@tanstack/react-query";
import { Check, FileText, Info, LoaderCircle, Pencil, Upload, X } from "lucide-react";
import Link from "next/link";
import { useRef, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { RoleGate } from "@/components/shell/role-gate";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

import { longDate } from "../../projects/data";
import { amount, refreshCatalog } from "../data";
import {
  type CatalogImport,
  FILTERS,
  type ImportRow,
  importsKey,
  previewKey,
  ROW_KINDS,
  rowDetail,
  type RowKind,
  rowKind,
  rowsKey,
  useImports,
  usePreview,
  useRows,
} from "../imports";

const today = () => new Date().toLocaleDateString("en-CA");

export function ImportScreen() {
  const imports = useImports();
  const [doneId, setDoneId] = useState<number | null>(null);
  const pending = imports.data?.find((i) => i.status === "PREVIEW");
  const done = imports.data?.find((i) => i.id === doneId);
  return (
    <>
      <TopBar crumbs={["Catálogo", "Importar suplemento"]} />
      <Page>
        <RoleGate roles={["ADMINISTRATOR"]}>
          <PageHeader title="Importar suplemento de costos" text="Sube el PDF del suplemento del mes; revisa la vista previa antes de confirmar." />
          {imports.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
          {done?.status === "CONFIRMED" && <Result i={done} onClose={() => setDoneId(null)} />}
          {pending ? <Preview key={pending.id} id={pending.id!} onConfirmed={setDoneId} /> : imports.data && <UploadCard />}
          {imports.data && <History imports={imports.data.filter((i) => i.status === "CONFIRMED")} />}
        </RoleGate>
      </Page>
    </>
  );
}

function UploadCard() {
  const queryClient = useQueryClient();
  const input = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [costDate, setCostDate] = useState(today());
  const [source, setSource] = useState("");
  const [busy, setBusy] = useState(false);
  const [over, setOver] = useState(false);

  const choose = (f: File | undefined) => {
    if (!f) return;
    if (!f.name.toLowerCase().endsWith(".pdf")) {
      toast.error("Elige el PDF del suplemento");
      return;
    }
    setFile(f);
  };

  const upload = async () => {
    if (!file) return;
    setBusy(true);
    try {
      const form = new FormData();
      form.append("file", file);
      await unwrap(
        api.POST("/api/catalog/imports", {
          params: { query: { costDate, source: source.trim() || undefined } },
          body: {} as never,
          bodySerializer: () => form,
        }),
      );
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      await queryClient.invalidateQueries({ queryKey: importsKey });
      setBusy(false);
    }
  };

  return (
    <section className="flex flex-col gap-3 rounded-xl border bg-card p-4">
      <button
        type="button"
        disabled={busy}
        onClick={() => input.current?.click()}
        onDragOver={(ev) => {
          ev.preventDefault();
          setOver(true);
        }}
        onDragLeave={() => setOver(false)}
        onDrop={(ev) => {
          ev.preventDefault();
          setOver(false);
          choose(ev.dataTransfer.files[0]);
        }}
        className={cn(
          "flex flex-col items-center gap-2 rounded-xl border-2 border-dashed px-4 py-8 text-center text-muted-foreground transition-colors hover:bg-elevated",
          over && "border-info bg-info-bg",
        )}
      >
        <FileText className="size-7 text-danger" />
        {file ? (
          <span>
            <b className="text-foreground">{file.name}</b> · {(file.size / 1_048_576).toLocaleString("es-PE", { maximumFractionDigits: 1 })} MB
          </span>
        ) : (
          <span>
            Arrastra aquí el PDF del suplemento o <b className="text-info">elige el archivo</b>
          </span>
        )}
      </button>
      <input ref={input} type="file" accept=".pdf,application/pdf" hidden onChange={(ev) => choose(ev.target.files?.[0])} />
      <div className="grid grid-cols-[180px_minmax(0,1fr)] gap-3 max-[640px]:grid-cols-1">
        <label className="flex flex-col gap-1 text-xs text-subtle">
          Fecha de los costos
          <Input type="date" value={costDate} className="font-mono text-foreground" onChange={(ev) => setCostDate(ev.target.value)} />
        </label>
        <label className="flex flex-col gap-1 text-xs text-subtle">
          Fuente
          <Input value={source} maxLength={150} placeholder={`Revista Costos — ${file?.name ?? "nombre del archivo"}`} className="text-foreground" onChange={(ev) => setSource(ev.target.value)} />
        </label>
      </div>
      <Notice tone="info" icon={Info}>
        Se incluyen las partidas de edificaciones (familia OE); las demás quedan excluidas y se pueden incluir una por una. Nada llega al catálogo hasta
        confirmar.
      </Notice>
      <div className="flex items-center justify-end gap-2">
        {busy && <span className="text-xs text-subtle">Leyendo el PDF, puede tardar un minuto…</span>}
        <Button disabled={!file || !costDate || busy} onClick={() => void upload()}>
          {busy ? <LoaderCircle className="animate-spin" /> : <Upload />}
          Subir y ver la vista previa
        </Button>
      </div>
    </section>
  );
}

function Preview({ id, onConfirmed }: { id: number; onConfirmed: (id: number) => void }) {
  const queryClient = useQueryClient();
  const preview = usePreview(id);
  const rows = useRows(id);
  const [filter, setFilter] = useState<RowKind | "">("");
  const [q, setQ] = useState("");
  const [editing, setEditing] = useState<Set<number>>(new Set());
  const [confirm, setConfirm] = useState<"confirm" | "discard" | null>(null);
  const [busy, setBusy] = useState(false);

  const i = preview.data?.catalogImport;
  const s = preview.data?.summary;
  const all = rows.data ?? [];
  const kinds = new Map(all.map((r) => [r.id!, rowKind(r)]));
  const count = (of: RowKind[]) => all.filter((r) => of.includes(kinds.get(r.id!)!)).length;
  const errors = count(["ERROR"]);
  const of = FILTERS.find((f) => f.key === filter)!.of;
  const text = q.trim().toLowerCase();
  const list = all.filter(
    (r) => (!of.length || of.includes(kinds.get(r.id!)!)) && (!text || (r.name ?? "").toLowerCase().includes(text) || (r.code ?? r.rawCode ?? "").toLowerCase().includes(text)),
  );

  const refresh = () => Promise.all([queryClient.invalidateQueries({ queryKey: previewKey(id) }), queryClient.invalidateQueries({ queryKey: rowsKey(id) })]);

  const save = async (r: ImportRow, patch: Partial<ImportRow>) => {
    const v = { ...r, ...patch };
    try {
      await unwrap(
        api.PUT("/api/catalog/imports/{id}/rows/{rowId}", {
          params: { path: { id, rowId: r.id! } },
          body: {
            code: v.code?.trim() || undefined,
            kind: v.kind ?? "WORK_ITEM",
            name: v.name,
            unit: v.unit?.trim() || undefined,
            totalCost: v.totalCost,
            laborCost: v.laborCost,
            materialsCost: v.materialsCost,
            equipmentCost: v.equipmentCost,
            included: v.included ?? true,
          },
        }),
      );
      await refresh();
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  };

  const finish = async () => {
    setBusy(true);
    try {
      if (confirm === "confirm") {
        await unwrap(api.POST("/api/catalog/imports/{id}/confirm", { params: { path: { id } } }));
        await refreshCatalog(queryClient);
        onConfirmed(id);
      } else {
        await unwrap(api.DELETE("/api/catalog/imports/{id}", { params: { path: { id } } }));
        toast.success("Importación descartada: el catálogo no cambió");
      }
      await queryClient.invalidateQueries({ queryKey: importsKey });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      setBusy(false);
      setConfirm(null);
    }
  };

  return (
    <>
      <section className="flex flex-wrap items-center gap-3.5 rounded-xl border bg-card p-4">
        <FileText className="size-7 shrink-0 text-danger" />
        <div className="min-w-0 flex-1">
          <b className="break-all">{i?.fileName ?? "…"}</b>
          <div className="text-xs text-subtle">
            {i?.pageCount ?? 0} páginas · {s?.rowCount ?? 0} filas leídas ({s?.groupCount ?? 0} grupos, {s?.workItemCount ?? 0} partidas) · costos al {i?.costDate} · {i?.source}
          </div>
        </div>
        <Button variant="outline" onClick={() => setConfirm("discard")}>
          <X />
          Descartar
        </Button>
        <Button disabled={!s || errors > 0} title={errors ? "Corrige los errores para confirmar" : undefined} onClick={() => setConfirm("confirm")}>
          <Check />
          Confirmar importación
        </Button>
      </section>
      {(s?.earlierImportsOfTheSameFile?.length ?? 0) > 0 && (
        <Notice tone="warning" icon={Info}>
          Este archivo ya se importó antes (importación {s!.earlierImportsOfTheSameFile!.map((n) => `n.º ${n}`).join(", ")}). Si lo confirmas, solo cambia lo que
          sea distinto.
        </Notice>
      )}
      <div className="flex flex-wrap items-center gap-1.5">
        {FILTERS.map((f) => (
          <Button key={f.key} size="sm" variant={filter === f.key ? "secondary" : "outline"} onClick={() => setFilter(f.key)}>
            {f.label}
            <Badge tone={f.key ? ROW_KINDS[f.key].tone : undefined}>{f.of.length ? count(f.of) : all.length}</Badge>
          </Button>
        ))}
        <Input value={q} placeholder="Buscar por código o nombre" className="h-8 w-[220px] max-w-full text-foreground" onChange={(ev) => setQ(ev.target.value)} />
        <span className="ml-auto text-xs text-subtle">
          {errors ? `${errors} ${errors === 1 ? "error impide" : "errores impiden"} confirmar · corrige la celda o excluye la fila` : "Sin errores: se puede confirmar"}
        </span>
      </div>
      {rows.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
      <div className="overflow-hidden rounded-xl border bg-card">
        <div className="max-h-[60vh] overflow-auto">
          <table className="data-table min-w-[980px] text-[13px]">
            <thead className="sticky top-0 z-[1] bg-card">
              <tr>
                <th title="Se importa">Incl.</th>
                <th className="num">Pág.</th>
                <th>Código</th>
                <th>Partida</th>
                <th>Und</th>
                <th className="num">Precio actual</th>
                <th className="num">Precio nuevo</th>
                <th>Estado</th>
                <th>Detalle</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {list.map((r) => (
                <PreviewRow
                  key={r.id}
                  r={r}
                  kind={kinds.get(r.id!)!}
                  editing={kinds.get(r.id!) === "ERROR" || editing.has(r.id!)}
                  onEdit={() => setEditing((e) => new Set(e).add(r.id!))}
                  onSave={(patch) => save(r, patch)}
                />
              ))}
              {rows.data && !list.length && (
                <tr>
                  <td colSpan={10} className="py-8 text-center text-subtle">
                    Ninguna fila con ese filtro
                  </td>
                </tr>
              )}
              {!rows.data && !rows.isError && (
                <tr>
                  <td colSpan={10} className="py-8 text-center text-subtle">
                    Cargando la vista previa…
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
      <AlertDialog open={confirm != null} onOpenChange={(open) => !open && !busy && setConfirm(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{confirm === "confirm" ? "Confirmar la importación" : "Descartar la importación"}</AlertDialogTitle>
            <AlertDialogDescription>
              {confirm === "confirm"
                ? `Entran al catálogo ${s?.newGroups ?? 0} grupos nuevos, ${s?.newItems ?? 0} partidas nuevas, ${s?.updatedItems ?? 0} partidas que cambian y ${s?.costChanges ?? 0} precios nuevos con fecha ${i?.costDate}. Los presupuestos ya generados no cambian.`
                : "Se borra la vista previa y lo corregido en ella; el catálogo no cambia."}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={busy}>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              variant={confirm === "discard" ? "destructive" : "default"}
              disabled={busy}
              onClick={(ev) => {
                ev.preventDefault();
                void finish();
              }}
            >
              {busy && <LoaderCircle className="animate-spin" />}
              {confirm === "confirm" ? "Confirmar" : "Descartar"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}

function PreviewRow({
  r,
  kind,
  editing,
  onEdit,
  onSave,
}: {
  r: ImportRow;
  kind: RowKind;
  editing: boolean;
  onEdit: () => void;
  onSave: (patch: Partial<ImportRow>) => Promise<void>;
}) {
  const group = r.kind === "GROUP";
  const detail = rowDetail(r);
  return (
    <tr className={cn(kind === "ERROR" && "bg-danger-bg/40", !r.included && "text-subtle")}>
      <td>
        <input type="checkbox" checked={!!r.included} title={r.included ? "Excluir la fila" : "Incluir la fila"} onChange={(ev) => void onSave({ included: ev.target.checked })} />
      </td>
      <td className="num text-subtle">{r.page}</td>
      <td className="font-mono whitespace-nowrap">
        {editing ? <Cell value={r.code ?? r.rawCode ?? ""} width="w-[120px]" mono onCommit={(code) => onSave({ code })} /> : <span className="text-subtle">{r.code ?? r.rawCode}</span>}
      </td>
      <td>
        {editing ? (
          <div className="flex gap-1">
            <select
              className="h-7 rounded-md border bg-background px-1 text-xs"
              value={r.kind}
              title="Grupo o partida"
              onChange={(ev) => void onSave({ kind: ev.target.value as ImportRow["kind"] })}
            >
              <option value="GROUP">Grupo</option>
              <option value="WORK_ITEM">Partida</option>
            </select>
            <Cell value={r.name ?? ""} width="min-w-[240px] flex-1" onCommit={(name) => onSave({ name })} />
          </div>
        ) : group ? (
          <b>{r.name}</b>
        ) : (
          r.name
        )}
      </td>
      <td className="font-mono">{editing && !group ? <Cell value={r.unit ?? ""} width="w-[64px]" mono onCommit={(unit) => onSave({ unit })} /> : r.unit}</td>
      <td className="num font-mono">{group ? "" : n2(r.previousTotalCost)}</td>
      <td className="num font-mono">
        {editing && !group ? (
          <Cell
            value={r.totalCost == null ? "" : String(r.totalCost)}
            width="w-[90px]"
            mono
            right
            onCommit={async (text) => {
              const total = amount(text);
              if (total == null) toast.error("El precio es un número de 0 en adelante");
              else await onSave({ totalCost: total });
            }}
          />
        ) : group ? (
          ""
        ) : (
          n2(r.totalCost)
        )}
      </td>
      <td>
        <Badge tone={ROW_KINDS[kind].tone}>{group && kind === "NEW" ? "Grupo nuevo" : ROW_KINDS[kind].label}</Badge>
      </td>
      <td className="text-xs text-subtle">
        {detail.map((d, k) => (
          <div key={k}>{d}</div>
        ))}
        {r.suggestedCode && (
          <Button size="xs" variant="outline" className="mt-1" onClick={() => void onSave({ code: r.suggestedCode })}>
            Usar {r.suggestedCode}
          </Button>
        )}
      </td>
      <td>
        {!editing && (
          <Button size="icon-xs" variant="ghost" title="Corregir la fila" onClick={onEdit}>
            <Pencil />
          </Button>
        )}
      </td>
    </tr>
  );
}

function Cell({ value, width, mono, right, onCommit }: { value: string; width: string; mono?: boolean; right?: boolean; onCommit: (v: string) => Promise<void> }) {
  const [draft, setDraft] = useState(value);
  const [seen, setSeen] = useState(value);
  if (value !== seen) {
    setSeen(value);
    setDraft(value);
  }
  const commit = () => {
    if (draft.trim() !== value.trim()) void onCommit(draft.trim());
  };
  return (
    <Input
      value={draft}
      className={cn("h-7 px-1.5 text-[12.5px] text-foreground", width, mono && "font-mono", right && "text-right")}
      onChange={(ev) => setDraft(ev.target.value)}
      onBlur={commit}
      onKeyDown={(ev) => {
        if (ev.key === "Enter") ev.currentTarget.blur();
        if (ev.key === "Escape") {
          setDraft(value);
          ev.currentTarget.blur();
        }
      }}
    />
  );
}

function Result({ i, onClose }: { i: CatalogImport; onClose: () => void }) {
  const r = i.result;
  return (
    <Notice tone="info" icon={Check} className="items-center">
      <div className="flex flex-wrap items-center gap-3">
        <span>
          <b>Importación confirmada.</b> {r?.createdGroups ?? 0} grupos nuevos, {r?.updatedGroups ?? 0} grupos cambiados, {r?.createdItems ?? 0} partidas nuevas,{" "}
          {r?.updatedItems ?? 0} partidas cambiadas y {r?.createdCosts ?? 0} precios nuevos.
        </span>
        <Button size="xs" variant="outline" asChild>
          <Link href="/catalogo">Ver el catálogo</Link>
        </Button>
        <Button size="xs" variant="ghost" onClick={onClose}>
          Cerrar
        </Button>
      </div>
    </Notice>
  );
}

function History({ imports }: { imports: CatalogImport[] }) {
  if (!imports.length) return null;
  return (
    <section className="overflow-hidden rounded-xl border bg-card">
      <div className="border-b px-4 py-3">
        <h2 className="text-[15px] font-semibold">Importaciones anteriores</h2>
      </div>
      <div className="overflow-x-auto">
        <table className="data-table min-w-[760px] text-[13px]">
          <thead>
            <tr>
              <th>Archivo</th>
              <th>Costos al</th>
              <th>Confirmada</th>
              <th className="num">Partidas nuevas</th>
              <th className="num">Partidas cambiadas</th>
              <th className="num">Precios nuevos</th>
            </tr>
          </thead>
          <tbody>
            {imports.map((i) => (
              <tr key={i.id}>
                <td>
                  <b className="break-all">{i.fileName}</b>
                  <div className="text-xs text-subtle">{i.source}</div>
                </td>
                <td className="font-mono">{i.costDate}</td>
                <td>{longDate(i.confirmedAt)}</td>
                <td className="num font-mono">{i.result?.createdItems ?? 0}</td>
                <td className="num font-mono">{i.result?.updatedItems ?? 0}</td>
                <td className="num font-mono">{i.result?.createdCosts ?? 0}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
