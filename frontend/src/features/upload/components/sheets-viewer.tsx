"use client";

import { Dialog as DialogPrimitive } from "radix-ui";
import { Expand, Frame, Hand, Minus, MousePointer2, Plus, Printer, Scan, SquareDashed, SquarePlus, Trash2, X } from "lucide-react";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { DISCIPLINES } from "@/lib/classes";
import { cn } from "@/lib/utils";

import { useDrawing, useLayouts } from "../../takeoff/data";
import type { ViewBox } from "../../takeoff/drawing";
import { DrawingModeSwitch, drawingStyle, useDrawingMode } from "../../takeoff/drawing-mode";
import { VIEW_ROLES } from "../../takeoff/labels";
import { area, box, type Box, moveVertex, type Point, rectangleFrom, snapPoint, translate } from "../../takeoff/geometry";
import { viewKind } from "../../takeoff/labels";
import { type Discipline, type DrawingSheets, type FloorRead, floorsOfSection, type SheetDetails, useFloorsRead, useSheets, type ViewDetails } from "../data";
import { elementsIn, outlineOf, type Selected, useRemoval, useSheetActions } from "../sheet-actions";
import { PaperView } from "./paper-view";
import { DisciplineSelect, FloorField, measuredHint, RoleSelect } from "./view-fields";

const SURE = 0.9;

const field = "h-7 w-full rounded-md border bg-background px-2 text-[12.5px] text-foreground";

type Tool = "select" | "pan" | "sheet" | "view";

const TOOLS: { tool: Tool; icon: typeof Hand; title: string; group: "Ver" | "Editar" }[] = [
  { tool: "select", icon: MousePointer2, title: "Seleccionar y ajustar (V): clic elige; arrastra lo elegido o sus tiradores", group: "Ver" },
  { tool: "pan", icon: Hand, title: "Solo mirar (H): mueve el plano sin tocar nada · también arrastrar en vacío o la rueda", group: "Ver" },
  { tool: "sheet", icon: Frame, title: "Dibujar una lámina que la IA no encontró (L)", group: "Editar" },
  { tool: "view", icon: SquarePlus, title: "Dibujar una vista dentro de una lámina (D): clic en cada vértice, o arrastra un recuadro", group: "Editar" },
];

const HINTS: Record<Tool, string> = {
  select:
    "Clic en una vista o en el borde de una lámina para elegirla; arrastra lo elegido para moverlo o sus tiradores para cambiar su tamaño. En una vista: arrastra un vértice, arrastra el punto de un lado para agregar uno, doble clic en un vértice para quitarlo.",
  pan: "Arrastra para mover el plano; la rueda acerca y aleja.",
  sheet: "Arrastra un recuadro sobre el marco de la lámina que falta. Empieza con una vista que la cubre entera.",
  view: "Clic en cada vértice de la vista, dentro de una lámina; cierra con doble clic, Enter o clic en el primero (Retroceso quita el último). También puedes arrastrar un recuadro.",
};

type Item = { kind: "sheet" | "view"; id: number; box: Box; points: Point[]; sheet: SheetDetails; view?: ViewDetails };

const HANDLES: [0 | 2 | null, 1 | 3 | null][] = [
  [0, 1], [2, 1], [2, 3], [0, 3],
  [null, 1], [2, null], [null, 3], [0, null],
];

type Gesture =
  | { type: "pan"; cx: number; cy: number; vb: ViewBox; moved: boolean }
  | { type: "draw"; tool: "sheet" | "view"; start: Point }
  | { type: "move"; item: Item; start: Point; moved: boolean }
  | { type: "resize"; item: Item; handle: number }
  | { type: "vertex"; item: Item; index: number; before: Point[]; moved: boolean }
  | { type: "insert"; item: Item; side: number; before: Point[] };

export function SheetsViewer({
  setId,
  open,
  onOpenChange,
  drawingId: initialDrawing,
  selected,
  onSelect,
  startTool = "select",
}: {
  setId: number;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  drawingId: number;
  selected: Selected;
  onSelect: (s: Selected) => void;
  startTool?: Tool;
}) {
  return (
    <DialogPrimitive.Root open={open} onOpenChange={onOpenChange}>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="fixed inset-0 z-50 bg-black/50" />
        <DialogPrimitive.Content
          className="sheets-viewer fixed inset-4 z-50 flex flex-col overflow-hidden rounded-xl bg-popover text-popover-foreground shadow-overlay ring-1 ring-foreground/10 outline-none max-[600px]:inset-1"
          onOpenAutoFocus={(ev) => ev.preventDefault()}
        >
          <ViewerContent setId={setId} initialDrawing={initialDrawing} startTool={startTool} selected={selected} onSelect={onSelect} />
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  );
}

function ViewerContent({
  setId,
  initialDrawing,
  startTool,
  selected,
  onSelect,
}: {
  setId: number;
  initialDrawing: number;
  startTool: Tool;
  selected: Selected;
  onSelect: (s: Selected) => void;
}) {
  const sheets = useSheets(setId);
  const [drawingId, setDrawingId] = useState(initialDrawing);
  const [tool, setTool] = useState<Tool>(startTool);
  const files = sheets.data ?? [];
  const file = files.find((f) => f.drawingId === drawingId) ?? files[0];
  const views = (file?.sheets ?? []).reduce((n, s) => n + (s.views?.length ?? 0), 0);

  return (
    <>
          <div className="flex flex-wrap items-center gap-2.5 border-b px-4 py-2.5">
            <DialogPrimitive.Title className="text-[15px] font-semibold">Plano completo</DialogPrimitive.Title>
            <DialogPrimitive.Description className="min-w-0 truncate text-[12.5px] text-muted-foreground">
              {file ? `${file.sheets?.length ?? 0} láminas · ${views} vistas · ${file.fileName}` : "Cargando…"}
            </DialogPrimitive.Description>
            {files.length > 1 && (
              <select className={cn(field, "w-auto max-w-[260px]")} value={file?.drawingId} onChange={(ev) => setDrawingId(Number(ev.target.value))} aria-label="Archivo">
                {files.map((f) => (
                  <option key={f.drawingId} value={f.drawingId}>
                    {f.fileName}
                  </option>
                ))}
              </select>
            )}
            <span className="flex-1" />
            <DialogPrimitive.Close asChild>
              <Button variant="ghost" size="icon-sm" title="Cerrar (Esc)">
                <X />
              </Button>
            </DialogPrimitive.Close>
          </div>
          {file && (
            <ViewerBody key={file.drawingId} setId={setId} file={file} tool={tool} setTool={setTool} selected={selected} onSelect={onSelect} />
          )}
    </>
  );
}

function ViewerBody({
  setId,
  file,
  tool,
  setTool,
  selected,
  onSelect,
}: {
  setId: number;
  file: DrawingSheets;
  tool: Tool;
  setTool: (t: Tool) => void;
  selected: Selected;
  onSelect: (s: Selected) => void;
}) {
  const actions = useSheetActions(setId);
  const floorsRead = useFloorsRead(setId);
  const removal = useRemoval(setId, (kind, id) => {
    if (selected?.kind === kind && selected.id === id) onSelect(null);
  });
  const sheetList = useMemo(() => file.sheets ?? [], [file.sheets]);
  const items = useMemo(() => itemsOf(sheetList), [sheetList]);
  const current = selected ? items.find((i) => i.kind === selected.kind && i.id === selected.id) : undefined;
  const frameRef = useRef<((target: Box | null) => void) | null>(null);
  const { setMode } = useDrawingMode();
  const layouts = useLayouts(file.drawingId!).data ?? [];
  const [paper, setPaper] = useState<number | null>(null);

  const askRemove = useCallback(
    (item: Item) => {
      const target = item.view ?? item.sheet;
      removal.ask({ kind: item.kind, id: item.id, name: nameOf(item), elements: elementsIn(target) });
    },
    [removal],
  );

  useEffect(() => {
    const onKey = (ev: KeyboardEvent) => {
      if ((ev.target as HTMLElement).matches("input, select, textarea") || ev.ctrlKey || ev.metaKey || ev.altKey) return;
      const key = ev.key.toLowerCase();
      if (key === "v") setTool("select");
      else if (key === "h") setTool("pan");
      else if (key === "l") setTool("sheet");
      else if (key === "d") setTool("view");
      else if (key === "f" && current) frameRef.current?.(current.box);
      else if ((key === "delete" || key === "backspace") && current) askRemove(current);
      else return;
      ev.preventDefault();
    };
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, [setTool, current, askRemove]);

  const created = (kind: "sheet" | "view", id: number | undefined) => {
    if (id == null) return;
    onSelect({ kind, id });
    setTool("select");
  };

  const onDrawn = async (kind: "sheet" | "view", outline: Point[]) => {
    if (kind === "sheet") {
      const sheet = await actions.addSheet(file.drawingId!, outline);
      created("sheet", sheet?.id);
      return;
    }
    const [x0, y0, x1, y1] = box(outline);
    const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
    const holder = items
      .filter((i) => i.kind === "sheet" && cx >= i.box[0] && cx <= i.box[2] && cy >= i.box[1] && cy <= i.box[3])
      .sort((p, q) => size(p.box) - size(q.box))[0];
    if (!holder) {
      toast.error("Dibuja la vista dentro de una lámina (o dibuja antes la lámina)");
      return;
    }
    const view = await actions.addView(holder.id, outline, holder.sheet.discipline ? "PLAN" : "OTHER");
    created("view", view?.id);
  };

  const onReframe = (item: Item, outline: Point[]) =>
    item.kind === "sheet" ? actions.moveSheet(item.id, outline) : actions.moveView(item.id, outline);

  return (
    <div className="grid min-h-0 flex-1 grid-cols-[minmax(0,1fr)_320px] max-[900px]:grid-cols-1 max-[900px]:grid-rows-[minmax(0,1fr)_minmax(0,40%)]">
      {paper != null && layouts[paper] ? (
        <PaperView drawingId={file.drawingId!} index={paper} name={layouts[paper].name ?? ""} onClose={() => setPaper(null)} />
      ) : (
        <SheetsCanvas
          drawingId={file.drawingId!}
          items={items}
          tool={tool}
          setTool={setTool}
          selected={current ?? null}
          onSelect={(i) => onSelect(i ? { kind: i.kind, id: i.id } : null)}
          onDrawn={(kind, outline) => void onDrawn(kind, outline)}
          onReframe={(item, outline) => void onReframe(item, outline)}
          frameRef={frameRef}
        />
      )}
      <aside className="flex min-h-0 flex-col border-l max-[900px]:border-t max-[900px]:border-l-0">
        <div className="flex flex-wrap gap-1.5 border-b p-2.5">
          <Button size="sm" variant={tool === "sheet" ? "default" : "outline"} onClick={() => setTool(tool === "sheet" ? "select" : "sheet")}>
            <Frame />
            Lámina
          </Button>
          <Button size="sm" variant={tool === "view" ? "default" : "outline"} onClick={() => setTool(tool === "view" ? "select" : "view")}>
            <SquarePlus />
            Vista
          </Button>
          <p className="w-full pt-1 text-[11.5px] leading-snug text-subtle">{HINTS[tool]}</p>
        </div>
        <ol className="min-h-0 flex-1 overflow-y-auto p-1.5" aria-label="Láminas y vistas">
          {sheetList.map((s) => (
            <li key={s.id}>
              <ListRow
                item={items.find((i) => i.kind === "sheet" && i.id === s.id)!}
                active={current?.kind === "sheet" && current.id === s.id}
                onPick={(i) => {
                  onSelect({ kind: i.kind, id: i.id });
                  frameRef.current?.(i.box);
                }}
                onRemove={askRemove}
              />
              <ol>
                {(s.views ?? []).map((v) => (
                  <li key={v.id}>
                    <ListRow
                      item={items.find((i) => i.kind === "view" && i.id === v.id)!}
                      active={current?.kind === "view" && current.id === v.id}
                      onPick={(i) => {
                        onSelect({ kind: i.kind, id: i.id });
                        frameRef.current?.(i.box);
                      }}
                      onRemove={askRemove}
                    />
                  </li>
                ))}
              </ol>
            </li>
          ))}
          {!sheetList.length && <li className="p-3 text-[12.5px] text-subtle">No hay láminas: dibuja una con «Lámina».</li>}
          {layouts.length > 0 && (
            <li className="mt-2 border-t pt-2">
              <span className="px-2 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">Presentaciones</span>
              <ol>
                {layouts.map((l) => (
                  <li key={l.index}>
                    <button
                      type="button"
                      className={cn(
                        "flex w-full items-center gap-1.5 rounded-md px-2 py-1 text-left text-[12.5px] hover:bg-elevated",
                        paper === l.index && "bg-info-bg ring-1 ring-info-border",
                      )}
                      title="Como se imprime, con lo que sus ventanas muestran del espacio modelo (solo para mirar)"
                      onClick={() => setPaper(paper === l.index ? null : l.index!)}
                    >
                      <Printer className="size-3.5 shrink-0 text-subtle" />
                      <span className="min-w-0 flex-1 truncate">{l.name}</span>
                    </button>
                  </li>
                ))}
              </ol>
            </li>
          )}
        </ol>
        {current && (
          <SelectionFields
            key={`${current.kind}-${current.id}`}
            item={current}
            actions={actions}
            onPickView={(id) => onSelect({ kind: "view", id })}
            onFrame={() => frameRef.current?.(current.box)}
            onPrint={() => {
              const sheet = items.find((i) => i.kind === "sheet" && i.id === current.sheet.id);
              setMode("print");
              frameRef.current?.((sheet ?? current).box);
            }}
            onRemove={() => askRemove(current)}
            read={floorsOfSection(floorsRead.data, current.sheet.code, current.view?.title)}
          />
        )}
      </aside>
      {removal.dialog}
    </div>
  );
}

function ListRow({ item, active, onPick, onRemove }: { item: Item; active: boolean; onPick: (i: Item) => void; onRemove: (i: Item) => void }) {
  if (!item) return null;
  const elements = elementsIn(item.view ?? item.sheet);
  const doubtful = item.view?.confidence != null && item.view.confidence < SURE;
  return (
    <div
      className={cn(
        "group flex cursor-pointer items-center gap-1.5 rounded-md px-2 py-1 text-[12.5px] hover:bg-elevated",
        item.kind === "view" && "pl-6",
        active && "bg-info-bg ring-1 ring-info-border",
      )}
      onClick={() => onPick(item)}
      aria-current={active || undefined}
    >
      <span className={cn("size-2 shrink-0 rounded-[2px]", item.kind === "sheet" ? "bg-violet" : doubtful ? "bg-warning" : "bg-info")} />
      <span className={cn("min-w-0 flex-1 truncate", item.kind === "sheet" && "font-semibold")}>{nameOf(item)}</span>
      {elements > 0 && (
        <span className="shrink-0 text-[11px] text-subtle" title="Elementos ya procesados">
          {elements} elem.
        </span>
      )}
      <Button
        variant="ghost"
        size="icon-sm"
        className="size-6 opacity-0 group-hover:opacity-100 focus-visible:opacity-100"
        title={item.kind === "sheet" ? "Quitar la lámina" : "Quitar la vista"}
        onClick={(ev) => {
          ev.stopPropagation();
          onRemove(item);
        }}
      >
        <Trash2 className="size-3.5" />
      </Button>
    </div>
  );
}

function SelectionFields({
  item,
  actions,
  onPickView,
  onFrame,
  onPrint,
  onRemove,
  read,
}: {
  item: Item;
  actions: ReturnType<typeof useSheetActions>;
  onPickView: (viewId: number) => void;
  onFrame: () => void;
  onPrint: () => void;
  onRemove: () => void;
  read: FloorRead[];
}) {
  const sheet = item.sheet;
  const view = item.view;
  const [code, setCode] = useState(sheet.code ?? "");
  const [name, setName] = useState(sheet.name ?? "");
  const [title, setTitle] = useState(view?.title ?? "");
  const [scale, setScale] = useState(view?.scale ?? "");
  const label = "flex flex-col gap-1 text-xs text-subtle";
  return (
    <div className="flex flex-col gap-2 border-t p-2.5">
      <div className="flex items-center gap-1.5">
        <b className="flex-1 text-[12.5px]">{item.kind === "sheet" ? "Lámina elegida" : "Vista elegida"}</b>
        {view?.confidence != null && (
          <Badge tone={view.confidence < SURE ? "warning" : "success"} title="Confianza del rol de la vista">
            IA {Math.round(view.confidence * 100)} %
          </Badge>
        )}
        <Button variant="ghost" size="icon-sm" title="Encuadrar (F)" onClick={onFrame}>
          <Scan />
        </Button>
        <Button variant="ghost" size="icon-sm" title="Vista de impresión: la lámina sola, como sale impresa" onClick={onPrint}>
          <Printer />
        </Button>
        <Button variant="ghost" size="icon-sm" title="Quitar (Supr)" onClick={onRemove}>
          <Trash2 />
        </Button>
      </div>
      {item.kind === "sheet" ? (
        <>
          <div className="grid grid-cols-2 gap-2">
            <label className={label}>
              Código
              <Input className="h-7 font-mono text-[12.5px] text-foreground" value={code} onChange={(ev) => setCode(ev.target.value)} onBlur={() => void actions.saveSheet(sheet, { code: code.trim() })} />
            </label>
            <label className={label}>
              Especialidad
              <select className={field} value={sheet.discipline ?? ""} onChange={(ev) => void actions.saveSheet(sheet, { discipline: ev.target.value as Discipline })}>
                {!sheet.discipline && <option value="">Elegir…</option>}
                {Object.entries(DISCIPLINES).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v}
                  </option>
                ))}
              </select>
            </label>
          </div>
          <label className={label}>
            Nombre
            <Input className="h-7 text-[12.5px] text-foreground" value={name} onChange={(ev) => setName(ev.target.value)} onBlur={() => void actions.saveSheet(sheet, { name: name.trim() })} />
          </label>
          <div className="grid gap-1 text-xs text-subtle">
            Sus vistas · el rol (planta, corte…) se elige en cada una
            {(sheet.views ?? []).map((v) => (
              <button
                key={v.id}
                className={cn("flex items-center gap-2 rounded-md border px-2 py-1 text-left text-[12.5px] text-foreground hover:border-border-strong", v.role === "OTHER" && "border-warning")}
                onClick={() => onPickView(v.id!)}
              >
                <span className="min-w-0 flex-1 truncate">{v.title || "Vista sin título"}</span>
                <span className={cn("text-[11.5px]", v.role === "OTHER" ? "text-warning" : "text-subtle")}>{VIEW_ROLES[v.role ?? "OTHER"]}</span>
              </button>
            ))}
            {(sheet.views ?? []).some((v) => v.role === "OTHER") && <span>Una vista «Otro» no se metra ni se lee: tócala para darle su rol.</span>}
          </div>
        </>
      ) : (
        view && (
          <>
            <label className={label}>
              Título
              <Input className="h-7 text-[12.5px] text-foreground" value={title} onChange={(ev) => setTitle(ev.target.value)} onBlur={() => void actions.saveView(view, { title: title.trim() })} />
            </label>
            <div className="grid grid-cols-2 gap-2">
              <label className={label}>
                Rol
                <RoleSelect view={view} className={field} onChange={(role) => void actions.saveView(view, { role, ...(role === "PLAN" ? {} : { floorLevel: "", floorLevelTo: "" }) })} />
              </label>
              <label className={label}>
                Especialidad
                <DisciplineSelect view={view} sheetDiscipline={sheet.discipline} className={field} onChange={(discipline) => void actions.saveView(view, { discipline })} />
              </label>
            </div>
            <div className={label}>
              Piso{view.role === "PLAN" && (view.effectiveDiscipline === "PLUMBING" || view.effectiveDiscipline === "ELECTRICAL") ? " y sistema" : ""}
              <FloorField view={view} read={read} className={field} onChange={(floors) => void actions.saveView(view, floors)} />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <label className={label}>
                Escala
                <Input
                  className="h-7 font-mono text-[12.5px] text-foreground"
                  value={scale}
                  placeholder="1:50"
                  onChange={(ev) => setScale(ev.target.value)}
                  onBlur={() => void actions.saveView(view, { scale: scale.trim() }).then((r) => r == null && setScale(view.scale ?? ""))}
                />
              </label>
            </div>
            <p className="text-[11.5px] text-subtle">{measuredHint(view)}</p>
          </>
        )
      )}
    </div>
  );
}

function SheetsCanvas({
  drawingId,
  items,
  tool,
  setTool,
  selected,
  onSelect,
  onDrawn,
  onReframe,
  frameRef,
}: {
  drawingId: number;
  items: Item[];
  tool: Tool;
  setTool: (t: Tool) => void;
  selected: Item | null;
  onSelect: (i: Item | null) => void;
  onDrawn: (kind: "sheet" | "view", outline: Point[]) => void;
  onReframe: (item: Item, outline: Point[]) => void;
  frameRef: React.RefObject<((target: Box | null) => void) | null>;
}) {
  const svgQuery = useDrawing(drawingId);
  const drawing = svgQuery.data ?? null;
  const { mode } = useDrawingMode();
  const containerRef = useRef<HTMLDivElement>(null);
  const svgRef = useRef<SVGSVGElement>(null);
  const [viewBox, setViewBox] = useState<ViewBox | null>(null);
  const vbRef = useRef<ViewBox | null>(null);
  const gesture = useRef<Gesture | null>(null);
  const [draft, setDraft] = useState<{ kind: "sheet" | "view"; id: number; points: Point[] } | null>(null);
  const [drawn, setDrawn] = useState<Box | null>(null);
  const [poly, setPoly] = useState<Point[]>([]);
  const [cursor, setCursor] = useState<Point | null>(null);

  const [draftOf, setDraftOf] = useState(items);
  if (draftOf !== items) {
    setDraftOf(items);
    setDraft(null);
  }

  const setVb = useCallback((vb: ViewBox) => {
    vbRef.current = vb;
    setViewBox(vb);
  }, []);

  const sheetsBox = useMemo((): Box | null => {
    const all = items.filter((i) => i.kind === "sheet");
    const coded = all.filter((i) => i.sheet.code);
    const sheets = coded.length ? coded : all;
    return sheets.length ? box(sheets.flatMap((s) => [[s.box[0], s.box[1]] as Point, [s.box[2], s.box[3]] as Point])) : null;
  }, [items]);

  const frame = useCallback(
    (target: Box | null, margin = 0.06) => {
      const container = containerRef.current;
      if (!container || !drawing) return;
      const [tx, ty, tw, th] = drawing.total;
      const [x0, y0, x1, y1] = target ?? [tx, -ty - th, tx + tw, -ty];
      const rect = container.getBoundingClientRect();
      const ratio = rect.width / Math.max(rect.height, 1);
      let w = Math.max(x1 - x0, 1e-3) * (1 + 2 * margin);
      let h = Math.max(y1 - y0, 1e-3) * (1 + 2 * margin);
      if (w / h < ratio) w = h * ratio;
      else h = w / ratio;
      const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
      setVb([cx - w / 2, -cy - h / 2, w, h]);
    },
    [drawing, setVb],
  );
  useEffect(() => {
    frameRef.current = (target) => frame(target, 0.12);
  }, [frame, frameRef]);

  const [startWidth, setStartWidth] = useState<number | null>(null);
  useEffect(() => {
    if (!drawing) return;
    frame(selected?.box ?? sheetsBox, selected ? 0.12 : 0.04);
    setStartWidth(vbRef.current?.[2] ?? null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [drawing]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;
    const observer = new ResizeObserver(() => {
      const vb = vbRef.current;
      if (vb) frame([vb[0], -vb[1] - vb[3], vb[0] + vb[2], -vb[1]], 0);
    });
    observer.observe(container);
    return () => observer.disconnect();
  }, [frame]);

  const toSvg = useCallback((clientX: number, clientY: number): [number, number] => {
    const vb = vbRef.current!;
    const r = svgRef.current!.getBoundingClientRect();
    const scale = Math.max(vb[2] / r.width, vb[3] / r.height);
    const ox = (r.width * scale - vb[2]) / 2, oy = (r.height * scale - vb[3]) / 2;
    return [vb[0] - ox + (clientX - r.left) * scale, vb[1] - oy + (clientY - r.top) * scale];
  }, []);
  const world = useCallback(
    (clientX: number, clientY: number): Point => {
      const [x, y] = toSvg(clientX, clientY);
      return snapPoint([x, -y]);
    },
    [toSvg],
  );

  const zoomBy = useCallback(
    (factor: number, at?: [number, number]) => {
      const vb = vbRef.current;
      if (!vb || !drawing) return;
      const [x, y, w, h] = vb;
      const [cx, cy] = at ?? [x + w / 2, y + h / 2];
      const nw = Math.min(Math.max(w * factor, 0.2), Math.max(drawing.total[2], drawing.total[3]) * 3);
      const nh = h * (nw / w);
      setVb([cx - (cx - x) * (nw / w), cy - (cy - y) * (nh / h), nw, nh]);
    },
    [drawing, setVb],
  );

  useEffect(() => {
    const svg = svgRef.current;
    if (!svg) return;
    const onWheel = (ev: WheelEvent) => {
      ev.preventDefault();
      zoomBy(ev.deltaY > 0 ? 1.15 : 1 / 1.15, toSvg(ev.clientX, ev.clientY));
    };
    svg.addEventListener("wheel", onWheel, { passive: false });
    return () => svg.removeEventListener("wheel", onWheel);
  }, [zoomBy, toSvg, drawing]);

  const itemAt = (target: EventTarget): Item | undefined => {
    const el = (target as SVGElement).closest?.("[data-kind]") as SVGElement | null;
    if (!el) return undefined;
    return items.find((i) => i.kind === el.dataset.kind && i.id === Number(el.dataset.id));
  };

  const onPointerDown = (ev: React.PointerEvent<SVGSVGElement>) => {
    const vb = vbRef.current;
    if (!vb || ev.button > 1) return;
    ev.currentTarget.setPointerCapture(ev.pointerId);
    const pan = () => (gesture.current = { type: "pan", cx: ev.clientX, cy: ev.clientY, vb: [...vb], moved: false });
    if (ev.button === 1 || tool === "pan") return void pan();
    if (tool === "sheet" || tool === "view") {
      gesture.current = { type: "draw", tool, start: world(ev.clientX, ev.clientY) };
      return;
    }
    const data = (ev.target as SVGElement).dataset ?? {};
    if (data.handle != null && selected) {
      gesture.current = { type: "resize", item: selected, handle: Number(data.handle) };
      return;
    }
    if (data.vertex != null && selected) {
      gesture.current = { type: "vertex", item: selected, index: Number(data.vertex), before: selected.points, moved: false };
      return;
    }
    if (data.insert != null && selected) {
      gesture.current = { type: "insert", item: selected, side: Number(data.insert), before: selected.points };
      return;
    }
    const item = itemAt(ev.target);
    if (item && selected && item.kind === selected.kind && item.id === selected.id) {
      gesture.current = { type: "move", item, start: world(ev.clientX, ev.clientY), moved: false };
      return;
    }
    if (item) {
      onSelect(item);
      gesture.current = null;
      return;
    }
    pan();
  };

  const onPointerMove = (ev: React.PointerEvent<SVGSVGElement>) => {
    const g = gesture.current;
    if (!g) return;
    if (g.type === "pan") {
      const r = ev.currentTarget.getBoundingClientRect();
      const scale = Math.max(g.vb[2] / r.width, g.vb[3] / r.height);
      if (Math.hypot(ev.clientX - g.cx, ev.clientY - g.cy) > 3) g.moved = true;
      ev.currentTarget.classList.add("panning");
      setVb([g.vb[0] - (ev.clientX - g.cx) * scale, g.vb[1] - (ev.clientY - g.cy) * scale, g.vb[2], g.vb[3]]);
      return;
    }
    const p = world(ev.clientX, ev.clientY);
    if (g.type === "draw") {
      if (!poly.length) setDrawn(box([g.start, p]));
    } else if (g.type === "move") {
      const [dx, dy] = [p[0] - g.start[0], p[1] - g.start[1]];
      if (Math.abs(dx) + Math.abs(dy) > 0) g.moved = true;
      setDraft({ kind: g.item.kind, id: g.item.id, points: translate(g.item.points, dx, dy) });
    } else if (g.type === "resize") {
      const next: Box = [...g.item.box];
      const [sx, sy] = HANDLES[g.handle];
      if (sx != null) next[sx] = p[0];
      if (sy != null) next[sy] = p[1];
      setDraft({ kind: g.item.kind, id: g.item.id, points: rectangleFrom([next[0], next[1]], [next[2], next[3]]) });
    } else if (g.type === "insert") {
      const before = [...g.before.slice(0, g.side + 1), p, ...g.before.slice(g.side + 1)];
      gesture.current = { type: "vertex", item: g.item, index: g.side + 1, before, moved: true };
      setDraft({ kind: g.item.kind, id: g.item.id, points: before });
    } else {
      g.moved = true;
      setDraft({ kind: g.item.kind, id: g.item.id, points: moveVertex(g.before, g.index, p) });
    }
  };

  const tiny = () => {
    const vb = vbRef.current;
    const r = svgRef.current?.getBoundingClientRect();
    return vb && r ? (6 * vb[2]) / r.width : 0;
  };

  const finishPoly = (points: Point[] = poly) => {
    const clean = points.filter((q, i) => i === 0 || Math.hypot(q[0] - points[i - 1][0], q[1] - points[i - 1][1]) > 1e-6);
    if (clean.length > 3 && Math.hypot(clean[0][0] - clean.at(-1)![0], clean[0][1] - clean.at(-1)![1]) <= 1e-6) clean.pop();
    setPoly([]);
    setCursor(null);
    if (clean.length < 3 || area(clean) < tiny() ** 2) {
      toast.info("Una vista necesita al menos tres vértices que encierren algo");
      return;
    }
    onDrawn("view", clean);
  };

  useEffect(() => {
    if (tool !== "view" || !poly.length) return;
    const onKey = (ev: KeyboardEvent) => {
      if (ev.key === "Enter") finishPoly();
      else if (ev.key === "Backspace" || ev.key === "Delete") setPoly(poly.slice(0, -1));
      else if (ev.key === "Escape") setPoly([]);
      else return;
      ev.preventDefault();
      ev.stopPropagation();
    };
    document.addEventListener("keydown", onKey, { capture: true });
    return () => document.removeEventListener("keydown", onKey, { capture: true });
  });

  const [polyTool, setPolyTool] = useState(tool);
  if (polyTool !== tool) {
    setPolyTool(tool);
    setPoly([]);
    setCursor(null);
  }

  const onPointerUp = (ev: React.PointerEvent<SVGSVGElement>) => {
    ev.currentTarget.classList.remove("panning");
    const g = gesture.current;
    gesture.current = null;
    if (!g) return;
    if (g.type === "pan") {
      if (!g.moved && tool === "select") onSelect(null);
      return;
    }
    if (g.type === "draw") {
      const b = drawn;
      setDrawn(null);
      if (b && b[2] - b[0] >= tiny() && b[3] - b[1] >= tiny()) {
        onDrawn(g.tool, rectangleFrom([b[0], b[1]], [b[2], b[3]]));
        return;
      }
      if (g.tool !== "view") return;
      const p = world(ev.clientX, ev.clientY);
      if (poly.length >= 3 && Math.hypot(p[0] - poly[0][0], p[1] - poly[0][1]) <= 1.5 * tiny()) finishPoly();
      else setPoly([...poly, p]);
      return;
    }
    const d = draft;
    if (!d || ((g.type === "move" || g.type === "vertex") && !g.moved) || g.type === "insert") {
      setDraft(null);
      return;
    }
    const [x0, y0, x1, y1] = box(d.points);
    if (x1 - x0 < tiny() || y1 - y0 < tiny() || area(d.points) < tiny() ** 2) {
      setDraft(null);
      return;
    }
    onReframe(g.item, g.item.kind === "sheet" ? rectangleFrom([x0, y0], [x1, y1]) : d.points);
  };

  const removeVertex = (index: number) => {
    if (!selected || selected.kind !== "view") return false;
    if (selected.points.length <= 3) {
      toast.info("Una vista necesita al menos tres vértices");
      return true;
    }
    onReframe(selected, selected.points.filter((_, i) => i !== index));
    return true;
  };

  const unit = viewBox ? viewBox[2] / 100 : 1;
  const shownPoints = (i: Item): Point[] => (draft && draft.kind === i.kind && draft.id === i.id ? draft.points : i.points);
  const shown = (i: Item): Box => box(shownPoints(i));
  const sheetItems = items.filter((i) => i.kind === "sheet");
  const viewItems = items.filter((i) => i.kind === "view");
  const zoom = viewBox && startWidth ? Math.round((startWidth * 100) / viewBox[2]) : 100;

  return (
    <div ref={containerRef} className="relative min-h-0 overflow-hidden" style={drawingStyle(mode)}>
      {svgQuery.isError && <p className="p-6 text-danger">No se pudo cargar el dibujo del plano.</p>}
      {!drawing && svgQuery.isLoading && <p className="p-6 text-subtle">Cargando el plano…</p>}
      <svg
        ref={svgRef}
        className={cn("sheets-canvas", tool === "pan" && "cursor-grab", (tool === "sheet" || tool === "view") && "drawing-tool")}
        viewBox={viewBox?.map((v) => v.toFixed(4)).join(" ")}
        xmlns="http://www.w3.org/2000/svg"
        onPointerDown={onPointerDown}
        onPointerMove={(ev) => {
          if (tool === "view" && poly.length) setCursor(world(ev.clientX, ev.clientY));
          onPointerMove(ev);
        }}
        onPointerUp={onPointerUp}
        onDoubleClick={(ev) => {
          if (tool === "view") {
            if (poly.length >= 3) finishPoly();
            return;
          }
          const under = (document.elementFromPoint(ev.clientX, ev.clientY) ?? ev.target) as SVGElement;
          const vertex = under.dataset?.vertex;
          if (vertex != null && removeVertex(Number(vertex))) return;
          const item = itemAt(under);
          if (item) frame(item.box, 0.12);
        }}
      >
        {drawing && viewBox && (
          <>
            <g className="drawing" transform="scale(1,-1)" fill="none" dangerouslySetInnerHTML={{ __html: drawing.markup }} />
            <g transform="scale(1,-1)">
              {sheetItems.map((i) => {
                const [x0, y0, x1, y1] = shown(i);
                const on = selected?.kind === "sheet" && selected.id === i.id;
                return (
                  <g key={`s${i.id}`}>
                    <rect className={cn("sheet-frame", on && "selected")} x={x0} y={y0} width={x1 - x0} height={y1 - y0} />
                    <rect className="sheet-hit" data-kind="sheet" data-id={i.id} x={x0} y={y0} width={x1 - x0} height={y1 - y0} />
                  </g>
                );
              })}
              {viewItems.map((i) => {
                const on = selected?.kind === "view" && selected.id === i.id;
                const doubtful = i.view?.confidence != null && i.view.confidence < SURE;
                return (
                  <polygon
                    key={`v${i.id}`}
                    data-kind="view"
                    data-id={i.id}
                    className={cn("view-box", doubtful && "doubtful", on && "selected")}
                    points={shownPoints(i).map(([x, y]) => `${x},${y}`).join(" ")}
                  />
                );
              })}
            </g>
            <g>
              {sheetItems.map((i) => {
                const [x0, , x1, y1] = shown(i);
                const fontSize = Math.min(Math.max((x1 - x0) / 28, unit * 1.6), unit * 4);
                return (
                  <text key={`ls${i.id}`} className="sheet-label" data-kind="sheet" data-id={i.id} x={x0} y={-y1 - fontSize * 0.35} fontSize={fontSize}>
                    {nameOf(i)}
                  </text>
                );
              })}
              {viewItems.map((i) => {
                const [x0, , x1, y1] = shown(i);
                const fontSize = Math.min(Math.max((x1 - x0) / 26, unit * 1.2), unit * 2.6);
                if (x1 - x0 < unit * 6) return null;
                return (
                  <text key={`lv${i.id}`} className="view-label" x={x0 + fontSize * 0.4} y={-y1 + fontSize * 1.2} fontSize={fontSize}>
                    {nameOf(i)}
                  </text>
                );
              })}
            </g>
            {selected && tool === "select" && selected.kind === "sheet" && <Handles box={shown(selected)} size={unit * 1.1} />}
            {selected && tool === "select" && selected.kind === "view" && <VertexHandles points={shownPoints(selected)} size={unit * 1.1} />}
            {drawn && <rect className="new-frame" x={drawn[0]} y={-drawn[3]} width={drawn[2] - drawn[0]} height={drawn[3] - drawn[1]} />}
            {poly.length > 0 && (
              <g transform="scale(1,-1)">
                <polygon className="new-frame" points={[...poly, ...(cursor ? [cursor] : [])].map(([x, y]) => `${x},${y}`).join(" ")} />
                {poly.map(([x, y], k) => (
                  <circle key={k} className={cn("new-vertex", k === 0 && poly.length >= 3 && "first")} cx={x} cy={y} r={unit * (k === 0 ? 0.7 : 0.45)} />
                ))}
              </g>
            )}
          </>
        )}
      </svg>

      <div className="canvas-float absolute top-3 left-3 flex max-h-[calc(100%-24px)] flex-col gap-1 overflow-y-auto p-1 [scrollbar-width:thin]">
        {(["Ver", "Editar"] as const).map((group, g) => (
          <div key={group} className="flex flex-col gap-1">
            {g > 0 && <hr className="mx-1 my-0.5 border-border" />}
            <span className="pt-0.5 text-center text-[9.5px] font-semibold tracking-[.06em] text-subtle uppercase">{group}</span>
            {TOOLS.filter((t) => t.group === group).map(({ tool: t, icon: Icon, title }) => (
              <Button key={t} variant="ghost" size="icon" title={title} aria-pressed={tool === t} onClick={() => setTool(t)} className={cn(tool === t && "border-border-strong bg-elevated")}>
                <Icon />
              </Button>
            ))}
          </div>
        ))}
        <hr className="mx-1 my-0.5 border-border" />
        <Button variant="ghost" size="icon" title="Encuadrar lo elegido (F)" disabled={!selected} onClick={() => selected && frame(selected.box, 0.12)}>
          <Scan />
        </Button>
        <Button variant="ghost" size="icon" title="Ver las láminas (las que tienen código, si las hay)" onClick={() => frame(sheetsBox, 0.04)}>
          <SquareDashed />
        </Button>
        <Button variant="ghost" size="icon" title="Ver todo el archivo, también lo dibujado fuera de las láminas" onClick={() => frame(null, 0.02)}>
          <Expand />
        </Button>
        <hr className="mx-1 my-0.5 border-border" />
        <DrawingModeSwitch />
      </div>
      <div className="canvas-float absolute right-3 bottom-3 flex items-center gap-0.5 p-[3px]">
        <Button variant="ghost" size="icon-sm" title="Alejar" onClick={() => zoomBy(1.3)}>
          <Minus />
        </Button>
        <span className="w-[52px] text-center text-[11.5px] text-muted-foreground">{zoom} %</span>
        <Button variant="ghost" size="icon-sm" title="Acercar" onClick={() => zoomBy(1 / 1.3)}>
          <Plus />
        </Button>
      </div>
      {(tool === "sheet" || tool === "view") && (
        <div className="canvas-float absolute top-3 left-1/2 flex -translate-x-1/2 items-center gap-2 px-3 py-1.5 text-[12px]">
          {tool === "sheet"
            ? "Arrastra el recuadro de la lámina"
            : poly.length
              ? `${poly.length} ${poly.length === 1 ? "vértice" : "vértices"} · doble clic, Enter o clic en el primero para cerrar`
              : "Clic en cada vértice de la vista, o arrastra un recuadro"}
          {tool === "view" && poly.length >= 3 && (
            <Button size="sm" onClick={() => finishPoly()}>
              Cerrar la vista
            </Button>
          )}
          <Button size="sm" variant="ghost" onClick={() => (poly.length ? setPoly([]) : setTool("select"))}>
            Cancelar
          </Button>
        </div>
      )}
    </div>
  );
}

function Handles({ box: [x0, y0, x1, y1], size }: { box: Box; size: number }) {
  const mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
  const points: Point[] = [[x0, y0], [x1, y0], [x1, y1], [x0, y1], [mx, y0], [x1, my], [mx, y1], [x0, my]];
  const cursors = ["nesw-resize", "nwse-resize", "nesw-resize", "nwse-resize", "ns-resize", "ew-resize", "ns-resize", "ew-resize"];
  return (
    <g transform="scale(1,-1)">
      {points.map(([x, y], i) => (
        <rect key={i} className="handle" data-handle={i} x={x - size / 2} y={y - size / 2} width={size} height={size} style={{ cursor: cursors[i] }} />
      ))}
    </g>
  );
}

function VertexHandles({ points, size }: { points: Point[]; size: number }) {
  return (
    <g transform="scale(1,-1)">
      {points.map(([x, y], i) => {
        const [nx, ny] = points[(i + 1) % points.length];
        return <circle key={`m${i}`} className="vertex-insert" data-insert={i} cx={(x + nx) / 2} cy={(y + ny) / 2} r={size * 0.38} />;
      })}
      {points.map(([x, y], i) => (
        <rect key={`v${i}`} className="handle" data-vertex={i} x={x - size / 2} y={y - size / 2} width={size} height={size} style={{ cursor: "move" }}>
          <title>Arrastra para mover el vértice · doble clic para quitarlo</title>
        </rect>
      ))}
    </g>
  );
}

function itemsOf(sheets: SheetDetails[]): Item[] {
  const items: Item[] = [];
  for (const sheet of sheets) {
    const outline = outlineOf(sheet.outline);
    const views = sheet.views ?? [];
    const points = outline.length ? outline : views.flatMap((v) => outlineOf(v.outline));
    if (points.length) {
      const b = box(points);
      items.push({ kind: "sheet", id: sheet.id!, box: b, points: rectangleFrom([b[0], b[1]], [b[2], b[3]]), sheet });
    }
    for (const view of views) {
      const vp = outlineOf(view.outline);
      if (vp.length) items.push({ kind: "view", id: view.id!, box: box(vp), points: vp, sheet, view });
    }
  }
  return items;
}

function nameOf(item: Item): string {
  if (item.kind === "sheet") {
    const s = item.sheet;
    return [s.code, s.name].filter(Boolean).join(" · ") || "Lámina sin código";
  }
  const v = item.view!;
  return v.title || viewKind({ role: v.role, discipline: v.effectiveDiscipline });
}

const size = ([x0, y0, x1, y1]: Box) => (x1 - x0) * (y1 - y0);
