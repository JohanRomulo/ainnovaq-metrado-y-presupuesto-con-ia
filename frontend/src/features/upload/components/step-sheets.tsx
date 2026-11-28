"use client";

import { useQueryClient } from "@tanstack/react-query";
import { BookOpen, Expand, LoaderCircle, Map as MapIcon, Plus, Sparkles, Trash2, TriangleAlert } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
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
import { DISCIPLINES } from "@/lib/classes";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

import { viewKind } from "../../takeoff/labels";
import { type Discipline, type FloorRead, floorsOfSection, resultKey, type SheetDetails, statusKey, useFloorsRead, useProcessing, useSheets, type ViewDetails } from "../data";
import { elementsIn, type Selected, useRemoval, useSheetActions, type ViewPatch } from "../sheet-actions";
import { MarkBox, SelectionBar, type SheetSelection, useSheetSelection } from "../sheet-selection";
import { DrawingThumb, ThumbDrawings } from "./drawing-thumb";
import { SheetsViewer } from "./sheets-viewer";
import { DisciplineSelect, FloorField, planWarnings, RoleSelect } from "./view-fields";
import { WizardFooter } from "./upload-wizard";

const SURE = 0.9;

const field = "h-7 w-full rounded-md border bg-background px-2 text-[12.5px] text-foreground";

type Viewer = { drawingId: number; tool: "select" | "view" } | null;

export function StepSheets({ setId, onBack, onNext }: { setId: number; onBack: () => void; onNext: () => void }) {
  const queryClient = useQueryClient();
  const sheets = useSheets(setId);
  const floorsRead = useFloorsRead(setId);
  const [warned, setWarned] = useState<string[] | null>(null);
  const actions = useSheetActions(setId);
  const job = useProcessing(setId, false);
  const [chosenOnlyKept, setOnlyKept] = useState<boolean | null>(null);
  const onlyKept = chosenOnlyKept ?? job.data?.onlyKeptViews ?? false;
  const [askAgain, setAskAgain] = useState(false);
  const [busy, setBusy] = useState(false);
  const [selected, setSelected] = useState<Selected>(null);
  const [viewer, setViewer] = useState<Viewer>(null);
  const removal = useRemoval(setId, (kind, id) => {
    if (selected?.kind === kind && selected.id === id) setSelected(null);
  });
  const marking = useSheetSelection((sheets.data ?? []).flatMap((d) => d.sheets ?? []));

  if (sheets.isLoading) return <div className="rounded-xl border bg-card p-6 text-muted-foreground">Cargando las láminas…</div>;
  if (sheets.isError || !sheets.data) return <Notice tone="error">{errorMessage(undefined)}</Notice>;

  const all = sheets.data.flatMap((d) => (d.sheets ?? []).map((s) => ({ drawingId: d.drawingId!, sheet: s })));
  const views = all.reduce((n, x) => n + (x.sheet.views?.length ?? 0), 0);
  const processed = all.reduce((n, x) => n + elementsIn(x.sheet), 0);
  const firstDrawing = sheets.data[0]?.drawingId;
  const read = floorsRead.data ?? [];
  const warnings = all.length ? planWarnings(all.map((x) => x.sheet), read) : [];

  const confirm = async (process: boolean) => {
    setBusy(true);
    try {
      await unwrap(api.POST("/api/drawing-sets/{id}/sheets/confirm", { params: { path: { id: setId } } }));
      if (process) {
        await unwrap(api.POST("/api/drawing-sets/{id}/process", { params: { path: { id: setId } }, body: { onlyKeptViews: onlyKept } }));
        queryClient.removeQueries({ queryKey: statusKey(setId) });
        queryClient.removeQueries({ queryKey: resultKey(setId) });
      }
      onNext();
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <Notice tone="info" icon={Sparkles}>
        La IA encontró <b>{all.length} láminas</b> y <b>{views} vistas</b> por sus marcos y rótulos. Revisa cada una antes de procesar.
      </Notice>
      <Guide />
      {processed > 0 && (
        <Notice tone="warning">
          Este juego ya se procesó ({processed} elementos). Si cambias las láminas o las vistas, procésalo de nuevo al confirmar para ubicar los elementos en
          ellas.
        </Notice>
      )}
      {!all.length && <Notice>No se encontraron láminas: el plano se procesa como una sola vista.</Notice>}
      <ThumbDrawings drawingIds={sheets.data.map((d) => d.drawingId!)} />
      <div className="flex flex-wrap items-center gap-2">
        {sheets.data.map((d) => (
          <Button key={d.drawingId} variant="outline" onClick={() => setViewer({ drawingId: d.drawingId!, tool: "select" })}>
            <MapIcon />
            {sheets.data.length > 1 ? `Plano completo · ${d.fileName}` : "Ver el plano completo con sus láminas"}
          </Button>
        ))}
      </div>
      {all.length > 0 && <SelectionBar setId={setId} selection={marking} onRemoved={() => setSelected(null)} />}
      <div className="grid grid-cols-[repeat(auto-fill,minmax(min(760px,100%),1fr))] gap-3.5">
        {all.map(({ drawingId, sheet }) => (
          <SheetCard
            key={`${sheet.id}|${sheet.code}|${sheet.name}`}
            drawingId={drawingId}
            sheet={sheet}
            actions={actions}
            marking={marking}
            selected={selected}
            onSelect={setSelected}
            onOpen={(tool) => setViewer({ drawingId, tool })}
            onRemove={(item) => removal.ask(item)}
            read={read}
          />
        ))}
      </div>
      {warnings.length > 0 && (
        <Notice tone="warning" icon={TriangleAlert}>
          <b className="block">Revisa antes de procesar</b>
          <ul className="mt-1 max-h-48 list-disc overflow-y-auto pl-4">
            {warnings.map((w) => (
              <li key={w}>{w}</li>
            ))}
          </ul>
        </Notice>
      )}
      <label className="flex cursor-pointer items-start gap-2.5 rounded-xl border bg-card p-3">
        <input type="checkbox" className="mt-0.5 accent-foreground" checked={onlyKept} onChange={(ev) => setOnlyKept(ev.target.checked)} />
        <span className="min-w-0">
          <b className="block text-[13px]">Procesar solo las vistas que se mantienen</b>
          <span className="block text-[12.5px] text-subtle">
            Lo que esté fuera de estas vistas no se clasifica ni se guarda, y en el plano se verá atenuado. Si no la activas, aparece como «apartado» con su motivo.
          </span>
        </span>
      </label>
      <WizardFooter
        onBack={onBack}
        next={
          <Button
            disabled={busy || job.isLoading}
            onClick={() => {
              if (warnings.length) setWarned(warnings);
              else if (processed > 0) setAskAgain(true);
              else void confirm(job.data?.status !== "RUNNING");
            }}
          >
            {busy ? <LoaderCircle className="spinning" /> : <Sparkles />}
            Confirmar y procesar
          </Button>
        }
      />
      <AlertDialog open={warned != null} onOpenChange={(open) => !open && setWarned(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Procesar con estos avisos?</AlertDialogTitle>
            <AlertDialogDescription asChild>
              <ul className="max-h-[55vh] list-disc overflow-y-auto pr-1 pl-4 text-left">
                {(warned ?? []).map((w) => (
                  <li key={w}>{w}</li>
                ))}
              </ul>
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Revisar</AlertDialogCancel>
            <AlertDialogAction
              variant="outline"
              onClick={() => {
                setWarned(null);
                if (processed > 0) setAskAgain(true);
                else void confirm(job.data?.status !== "RUNNING");
              }}
            >
              Procesar igual
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
      <AlertDialog open={askAgain} onOpenChange={setAskAgain}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Procesar de nuevo este juego?</AlertDialogTitle>
            <AlertDialogDescription>
              Se reemplazan sus {processed} elementos: se pierden las correcciones, alturas y partidas elegidas. Si no cambiaste nada, puedes seguir con lo que ya está procesado.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction variant="outline" onClick={() => void confirm(false)}>
              Seguir sin procesar
            </AlertDialogAction>
            <AlertDialogAction variant="destructive" onClick={() => void confirm(true)}>
              Procesar de nuevo
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
      {firstDrawing != null && (
        <SheetsViewer
          setId={setId}
          open={viewer != null}
          onOpenChange={(open) => !open && setViewer(null)}
          drawingId={viewer?.drawingId ?? firstDrawing}
          startTool={viewer?.tool}
          selected={selected}
          onSelect={setSelected}
        />
      )}
      {removal.dialog}
    </>
  );
}

type RemoveRequest = { kind: "sheet" | "view"; id: number; name: string; elements: number };

function SheetCard({
  drawingId,
  sheet,
  actions,
  marking,
  selected,
  onSelect,
  onOpen,
  onRemove,
  read,
}: {
  drawingId: number;
  sheet: SheetDetails;
  actions: ReturnType<typeof useSheetActions>;
  marking: SheetSelection;
  selected: Selected;
  onSelect: (s: Selected) => void;
  onOpen: (tool: "select" | "view") => void;
  onRemove: (item: RemoveRequest) => void;
  read: FloorRead[];
}) {
  const [code, setCode] = useState(sheet.code ?? "");
  const [name, setName] = useState(sheet.name ?? "");
  const save = (patch: { code?: string; name?: string; discipline?: Discipline }) => void actions.saveSheet(sheet, patch);
  const activeView = selected?.kind === "view" && (sheet.views ?? []).some((v) => v.id === selected.id) ? selected.id : null;
  const sheetChosen = selected?.kind === "sheet" && selected.id === sheet.id;
  const label = [sheet.code, sheet.name].filter(Boolean).join(" · ") || "Lámina sin código";
  const mark = marking.sheetMark(sheet);
  return (
    <div
      className={cn(
        "grid grid-cols-[280px_minmax(0,1fr)] overflow-hidden rounded-xl border bg-card max-[760px]:grid-cols-1",
        mark === "all" && "border-destructive/60 opacity-60",
        sheetChosen && "ring-2 ring-violet",
      )}
    >
      <div className="group relative min-h-[190px] cursor-zoom-in border-r max-[760px]:h-[190px] max-[760px]:border-r-0 max-[760px]:border-b" onClick={() => onOpen("select")} title="Abrir en grande">
        <DrawingThumb
          drawingId={drawingId}
          outline={sheet.outline}
          views={(sheet.views ?? []).map((v) => ({ id: v.id, outline: v.outline, doubtful: (v.confidence ?? 1) < SURE }))}
          active={activeView}
          onViewClick={(id) => onSelect({ kind: "view", id })}
        />
        <Button
          variant="outline"
          size="icon-sm"
          className="absolute top-2 right-2 bg-panel/90 opacity-70 group-hover:opacity-100"
          title="Agrandar: el plano en grande, con zoom"
          onClick={(ev) => {
            ev.stopPropagation();
            onSelect(activeView != null ? selected : { kind: "sheet", id: sheet.id! });
            onOpen("select");
          }}
        >
          <Expand />
        </Button>
      </div>
      <div className="flex min-w-0 flex-col gap-2 p-3">
        <div className="grid grid-cols-[auto_1fr_1fr_auto] items-end gap-2">
          <span className="flex h-7 items-center" title="Marcar la lámina para quitarla con sus vistas">
            <MarkBox mark={mark} label={`Marcar la lámina ${label}`} onToggle={(range) => marking.toggle("sheet", sheet.id!, range)} />
          </span>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Código
            <Input className="h-7 font-mono text-[12.5px] text-foreground" value={code} onChange={(ev) => setCode(ev.target.value)} onBlur={() => save({ code: code.trim() })} />
          </label>
          <label className="flex flex-col gap-1 text-xs text-subtle">
            Especialidad
            <select className={field} value={sheet.discipline ?? ""} onChange={(ev) => save({ discipline: ev.target.value as Discipline })}>
              {!sheet.discipline && <option value="">Elegir…</option>}
              {Object.entries(DISCIPLINES).map(([k, v]) => (
                <option key={k} value={k}>
                  {v}
                </option>
              ))}
            </select>
          </label>
          <Button
            variant="ghost"
            size="icon-sm"
            title="Quitar la lámina (si la IA la inventó)"
            onClick={() => onRemove({ kind: "sheet", id: sheet.id!, name: label, elements: elementsIn(sheet) })}
          >
            <Trash2 />
          </Button>
        </div>
        <label className="flex flex-col gap-1 text-xs text-subtle">
          Nombre
          <Input className="h-7 text-[12.5px] text-foreground" value={name} onChange={(ev) => setName(ev.target.value)} onBlur={() => save({ name: name.trim() })} />
        </label>
        <div className="overflow-x-auto">
          <table className="views-table min-w-[760px]">
            <colgroup>
              <col style={{ width: 28 }} />
              <col />
              <col style={{ width: 128 }} />
              <col style={{ width: 150 }} />
              <col style={{ width: 210 }} />
              <col style={{ width: 78 }} />
              <col style={{ width: 58 }} />
              <col style={{ width: 34 }} />
            </colgroup>
            <thead>
              <tr>
                <th />
                <th>Vista</th>
                <th>Rol</th>
                <th>Especialidad</th>
                <th title="Solo las plantas llevan piso; un corte muestra los pisos que leyó">Piso</th>
                <th>Escala</th>
                <th className="num">IA</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {(sheet.views ?? []).map((v) => (
                <ViewRow
                  key={`${v.id}|${v.title}|${v.floorLevel}|${v.floorLevelTo}|${v.scale}`}
                  view={v}
                  sheetDiscipline={sheet.discipline}
                  actions={actions}
                  active={activeView === v.id}
                  marked={marking.viewMarked(v.id!)}
                  onMark={(range) => marking.toggle("view", v.id!, range)}
                  onChoose={() => onSelect({ kind: "view", id: v.id! })}
                  read={floorsOfSection(read, sheet.code, v.title)}
                  onRemove={() => onRemove({ kind: "view", id: v.id!, name: v.title || viewKind({ role: v.role, discipline: v.effectiveDiscipline }), elements: elementsIn(v) })}
                />
              ))}
            </tbody>
          </table>
        </div>
        <div>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => {
              onSelect({ kind: "sheet", id: sheet.id! });
              onOpen("view");
            }}
            title="Abre el plano en grande para enmarcar la vista que falta">
            <Plus />
            Agregar vista
          </Button>
        </div>
      </div>
    </div>
  );
}

function ViewRow({
  view,
  sheetDiscipline,
  actions,
  active,
  marked,
  onMark,
  onChoose,
  onRemove,
  read,
}: {
  view: ViewDetails;
  sheetDiscipline: Discipline | undefined;
  actions: ReturnType<typeof useSheetActions>;
  active: boolean;
  marked: boolean;
  onMark: (range: boolean) => void;
  onChoose: () => void;
  onRemove: () => void;
  read: FloorRead[];
}) {
  const [title, setTitle] = useState(view.title ?? "");
  const [scale, setScale] = useState(view.scale ?? "");
  const doubtful = view.confidence != null && view.confidence < SURE;
  const save = (patch: ViewPatch) =>
    actions.saveView(view, patch).then((r) => {
      if (r == null && patch.scale !== undefined) setScale(view.scale ?? "");
    });
  return (
    <tr className={cn(doubtful && "doubtful", active && "active", marked && "marked")} onFocusCapture={onChoose} onClick={onChoose}>
      <td>
        <span className="flex h-7 items-center">
          <MarkBox mark={marked} label={`Marcar la vista ${view.title ?? ""} para quitarla`} onToggle={onMark} />
        </span>
      </td>
      <td>
        <Input className="h-7 text-[12.5px] text-foreground" value={title} onChange={(ev) => setTitle(ev.target.value)} onBlur={() => void save({ title: title.trim() })} />
      </td>
      <td>
        <RoleSelect view={view} className={field} onChange={(role) => void save({ role, ...(role === "PLAN" ? {} : { floorLevel: "", floorLevelTo: "" }) })} />
      </td>
      <td>
        <DisciplineSelect view={view} sheetDiscipline={sheetDiscipline} className={field} onChange={(discipline) => void save({ discipline })} />
      </td>
      <td>
        <FloorField view={view} read={read} className={field} onChange={(floors) => void save(floors)} />
      </td>
      <td>
        <Input className="h-7 font-mono text-[12.5px] text-foreground" value={scale} placeholder="1:50" onChange={(ev) => setScale(ev.target.value)} onBlur={() => void save({ scale: scale.trim() })} />
      </td>
      <td className="num">
        <Badge tone={view.confidence == null ? undefined : doubtful ? "warning" : "success"} title="Confianza del rol de la vista">
          {view.confidence == null ? "—" : `${Math.round(view.confidence * 100)} %`}
        </Badge>
      </td>
      <td>
        <Button
          variant="ghost"
          size="icon-sm"
          title={view.elementCount ? `Quitar la vista (tiene ${view.elementCount} elementos procesados)` : "Quitar la vista"}
          onClick={(ev) => {
            ev.stopPropagation();
            onRemove();
          }}
        >
          <Trash2 />
        </Button>
      </td>
    </tr>
  );
}

const GUIDE_KEY = "ainnovaq.step3.guide";

function Guide() {
  const ref = useRef<HTMLDetailsElement>(null);
  useEffect(() => {
    try {
      if (ref.current && localStorage.getItem(GUIDE_KEY) === "closed") ref.current.open = false;
    } catch {
    }
  }, []);
  return (
    <details
      ref={ref}
      className="rounded-xl border bg-card px-3.5 py-2.5 text-[13px]"
      open
      onToggle={(ev) => {
        const now = (ev.currentTarget as HTMLDetailsElement).open;
        try {
          localStorage.setItem(GUIDE_KEY, now ? "open" : "closed");
        } catch {
        }
      }}
    >
      <summary className="flex cursor-pointer items-center gap-2 font-semibold">
        <BookOpen className="size-4" />
        Cómo revisar las láminas y vistas
      </summary>
      <ol className="mt-2 flex list-decimal flex-col gap-1.5 pl-5 text-subtle">
        <li>
          Una <b className="text-foreground">lámina</b> es una hoja del plano. Revisa su <b className="text-foreground">código</b> y su{" "}
          <b className="text-foreground">especialidad</b>: arquitectura, estructuras, sanitarias o eléctricas.
        </li>
        <li>
          Una <b className="text-foreground">vista</b> es cada dibujo dentro de la lámina. Su <b className="text-foreground">rol</b> decide qué se hace con ella:
          la <b className="text-foreground">planta</b> se metra; el <b className="text-foreground">corte</b> da las alturas de cada piso; la elevación, el detalle
          y el cuadro solo se leen; «otra» no se usa.
        </li>
        <li>
          Cada <b className="text-foreground">planta</b> lleva su <b className="text-foreground">piso</b> (sótano, piso 1, 2…, azotea). Los cortes no llevan
          piso: muestran los pisos que leyeron, y la altura de cada uno va a la planta de ese piso.
        </li>
        <li>
          Una planta <b className="text-foreground">solo metra lo de su especialidad</b>: en una planta de arquitectura no salen zapatas ni concreto; de las
          columnas y vigas, solo su tarrajeo. El concreto sale de las láminas de estructuras.
        </li>
        <li>Abre el plano completo para comprobar que no falte ninguna lámina, y quita lo que la IA tomó por error (un cuadro, una nota).</li>
      </ol>
    </details>
  );
}
