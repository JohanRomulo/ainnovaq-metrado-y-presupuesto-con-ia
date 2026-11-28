"use client";

import { BoxSelect, Check, CircleOff, EyeOff, Info, MousePointerClick, OctagonAlert, Pencil, PenTool, RotateCcw, SquarePlus, TriangleAlert } from "lucide-react";
import { useTheme } from "next-themes";
import { Fragment, useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { CLASS_CHOICES, classColor, className, DISCIPLINES } from "@/lib/classes";
import { n2, n4 } from "@/lib/format";
import { cn } from "@/lib/utils";

import { useElementActions, useLineContributions } from "../actions";
import { CorrectionPanel, ElementLinesSection } from "./correction-dialogs";
import { useEditStore } from "../edit-store";
import { area, isRectangle, polylineLength, resizeRectangle, sides } from "../geometry";
import { FORMULAS, LINEAR_CLASSES, REVIEW_STATES, viewKind } from "../labels";
import { isSetAside, linesOf, missingHeight, needsHeight, typesOf } from "../rules";
import { useTakeoffStore } from "../store";
import { alertText, contributionText } from "../texts";
import type { DetectedElement, TakeoffLine, Workspace } from "../types";

const Title = ({ children }: { children: React.ReactNode }) => (
  <div className="mb-1.5 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">{children}</div>
);

export function parseMetres(text: string): number | null {
  const value = parseFloat(text.replace(",", "."));
  return Number.isFinite(value) && value >= 0 ? value : null;
}

export function alternativesOf(e: DetectedElement): { elementClass: string; confidence: number }[] {
  const list = e.alternatives.filter((a) => a.elementClass !== e.elementClass).slice(0, 3);
  if (e.elementClass !== "OTHER" && !list.some((a) => a.elementClass === "OTHER") && list.length < 3) list.push({ elementClass: "OTHER", confidence: 0 });
  return list;
}

export function restoreClassOf(e: DetectedElement): string {
  if (e.proposedClass !== "OTHER") return e.proposedClass;
  return e.alternatives.find((a) => a.elementClass !== "OTHER")?.elementClass ?? "WALL";
}

export function Inspector({ ws }: { ws: Workspace }) {
  const selection = useTakeoffStore((s) => s.selection);
  const lineKey = useTakeoffStore((s) => s.line);
  const correcting = useTakeoffStore((s) => s.correction != null);
  const ids = [...selection];
  if (correcting) return <CorrectionPanel ws={ws} />;
  const element = ids.length === 1 ? ws.elementsById.get(ids[0]) : undefined;
  const line = !ids.length && lineKey ? ws.lines.find((l) => l.key === lineKey) : undefined;
  return (
    <div className="flex h-full min-h-0 flex-col bg-panel">
      <div className="flex h-[38px] shrink-0 items-center gap-2 border-b pr-2.5 pl-3">
        <span className="flex-1 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase">
          {element ? "Elemento" : ids.length > 1 ? "Selección" : line ? "Partida" : "Inspector"}
        </span>
        <span className="text-[11px] text-subtle">
          <kbd>N</kbd> siguiente · <kbd>1</kbd>–<kbd>3</kbd> alternativa
        </span>
      </div>
      <div className="min-h-0 flex-1 overflow-y-auto">
        <div className="flex flex-col gap-3.5 p-3">
          {element ? (
            <ElementInspector key={element.id} ws={ws} e={element} />
          ) : ids.length > 1 ? (
            <SelectionInspector key={ids.join(",")} ws={ws} ids={ids} />
          ) : line ? (
            <LineInspector key={line.key} ws={ws} line={line} />
          ) : (
            <div className="px-3.5 py-10 text-center text-subtle">
              <MousePointerClick className="mx-auto size-7!" />
              <p className="mt-2">Toca un elemento del plano o una partida de la planilla.</p>
              <p className="mt-1 text-xs">
                Shift + clic suma a la selección · Shift + arrastrar selecciona un área · <kbd>N</kbd> va al siguiente pendiente.
              </p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function ElementInspector({ ws, e }: { ws: Workspace; e: DetectedElement }) {
  const { resolvedTheme } = useTheme();
  const theme = resolvedTheme === "light" ? "light" : "dark";
  const actions = useElementActions(ws);
  const view = ws.views.get(e.viewId);
  const lines = linesOf(ws, e);
  const alerts = ws.alertsOfElement.get(e.id) ?? [];
  const color = classColor(e.elementClass, theme);
  const manual = e.handles.length === 0;
  const readOnly = ws.approved;
  const setAside = isSetAside(e);
  const alternatives = alternativesOf(e);
  const [height, setHeight] = useState(e.height != null ? String(e.height) : "");
  const [thickness, setThickness] = useState(e.thickness != null ? String(e.thickness) : "");
  const confidence = Math.round(e.confidence * 100);

  return (
    <>
      <div className="flex items-start gap-2.5">
        <div className="grid size-[34px] shrink-0 place-items-center rounded-lg border" style={{ background: `${color}22`, borderColor: `${color}66` }}>
          <i className="inline-block size-3 rounded-full" style={{ background: color }} />
        </div>
        <div className="min-w-0 flex-1">
          <h2 className="text-[15px] font-semibold">{className(e.elementClass)}</h2>
          <div className="truncate text-xs text-subtle">{view ? `${view.sheet.code ?? ""} · ${view.title ?? viewKind(view)}` : "Sin vista"}</div>
        </div>
        {e.reviewed ? (
          <Badge tone="success">
            <Check />
            Revisado
          </Badge>
        ) : (
          <Badge tone={REVIEW_STATES[e.reviewStatus].tone}>{REVIEW_STATES[e.reviewStatus].name}</Badge>
        )}
      </div>

      {manual && (
        <Notice tone="info" icon={SquarePlus}>
          <b>Agregado por el arquitecto</b>: la IA no lo vio. Se guarda como corrección para reentrenarla.
        </Notice>
      )}
      {e.elementClass !== e.proposedClass && (
        <Notice tone="info" icon={Pencil}>
          Corregido por el arquitecto: la IA dijo <b>{className(e.proposedClass)}</b>.
        </Notice>
      )}
      {e.warning &&
        (setAside ? (
          <Notice icon={Info}>
            <b>La IA no lo metra.</b> {e.warning}
          </Notice>
        ) : (
          <Notice icon={TriangleAlert}>
            <b>La IA avisa:</b> {e.warning}. Se metra igual; revísalo.
          </Notice>
        ))}
      {!manual && (
        <div className="flex items-center gap-2 text-xs text-muted-foreground">
          Confianza de la IA
          <div className="h-[5px] flex-1 overflow-hidden rounded-full bg-elevated">
            <span
              className={cn("block h-full rounded-full", confidence >= 93 ? "bg-success" : confidence >= 51 ? "bg-warning" : "bg-danger")}
              style={{ width: `${confidence}%` }}
            />
          </div>
          <b className="text-foreground">{confidence} %</b>
        </div>
      )}

      <div>
        <Title>{e.reviewed ? "Cambiar la clase" : "¿Es otra cosa?"}</Title>
        <div className={cn("grid gap-1.5", readOnly && "pointer-events-none opacity-60")}>
          {alternatives.map((a, i) => (
            <button
              key={a.elementClass}
              disabled={readOnly || actions.busy}
              onClick={() => actions.correct([e.id], a.elementClass)}
              className="flex items-center gap-2 rounded-lg border bg-card px-2.5 py-[7px] text-left hover:border-border-strong hover:bg-elevated"
            >
              <kbd>{i + 1}</kbd>
              <i className="inline-block size-2 rounded-full" style={{ background: classColor(a.elementClass, theme) }} />
              {className(a.elementClass)}
              <span className="ml-auto text-[11.5px] text-subtle">{Math.round(a.confidence * 100)} %</span>
            </button>
          ))}
          <select
            className="h-[26px] rounded-sm border bg-panel px-2 text-[12.5px]"
            value=""
            disabled={readOnly || actions.busy}
            onChange={(ev) => ev.target.value && actions.correct([e.id], ev.target.value)}
          >
            <option value="">Otra clase…</option>
            {CLASS_CHOICES.map((code) => (
              <option key={code} value={code}>
                {className(code)}
              </option>
            ))}
          </select>
        </div>
        {!readOnly && (
          <div className="mt-2 flex flex-wrap gap-1.5">
            {!e.reviewed && !setAside && e.elementClass !== "UNKNOWN" && (
              <Button variant="outline" size="xs" disabled={actions.busy} onClick={() => actions.confirm([e.id])}>
                <Check />
                Es {className(e.elementClass).toLowerCase()} <kbd>C</kbd>
              </Button>
            )}
            {setAside ? (
              <Button variant="outline" size="xs" disabled={actions.busy} onClick={() => actions.correct([e.id], restoreClassOf(e))}>
                <RotateCcw />
                Devolver como {className(restoreClassOf(e))}
              </Button>
            ) : (
              <Button variant="outline" size="xs" className="text-danger" disabled={actions.busy} onClick={() => actions.exclude([e.id])}>
                <EyeOff />
                No se metra <kbd>Supr</kbd>
              </Button>
            )}
          </div>
        )}
      </div>

      {!setAside && <ShapeSection key={e.outline.join(";")} ws={ws} e={e} />}

      {(needsHeight(ws, e) || e.height != null || e.missingData.includes("THICKNESS")) && (
        <div>
          <Title>Datos</Title>
          <div className="grid grid-cols-[1fr_1fr_auto] items-end gap-1.5">
            <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
              Altura (m)
              <Input
                className={cn("h-[26px] font-mono", missingHeight(ws, e) && "border-danger-border")}
                value={height}
                placeholder={missingHeight(ws, e) ? "falta" : ""}
                readOnly={readOnly}
                onChange={(ev) => setHeight(ev.target.value)}
              />
            </label>
            <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
              Espesor (m)
              <Input
                className={cn("h-[26px] font-mono", e.missingData.includes("THICKNESS") && "border-danger-border")}
                value={thickness}
                placeholder={e.missingData.includes("THICKNESS") ? "falta" : ""}
                readOnly={readOnly}
                onChange={(ev) => setThickness(ev.target.value)}
              />
            </label>
            {!readOnly && (
              <Button variant="outline" size="xs" className="h-[26px]" disabled={actions.busy} onClick={() => actions.setParameters([e.id], parseMetres(height), parseMetres(thickness))}>
                Poner
              </Button>
            )}
          </div>
        </div>
      )}

      <TypeSection ws={ws} e={e} />

      {!setAside && (
        <div>
          <Title>En sus partidas</Title>
          <ElementLinesSection ws={ws} e={e} lines={lines} />
        </div>
      )}

      {lines.length ? (
        <div>
          <Title>Qué aporta a la planilla</Title>
          <div className="grid gap-1">
            {lines.map((l) => (
              <ContributionRow key={l.key} ws={ws} e={e} line={l} />
            ))}
          </div>
        </div>
      ) : (
        !setAside && (
          <Notice tone="error" icon={CircleOff}>
            <b>No entra en ninguna partida.</b> La clase no tiene regla de metrado o falta su partida en el catálogo.
          </Notice>
        )
      )}

      {alerts.length > 0 && (
        <div>
          <Title>Alertas</Title>
          <div className="flex flex-col gap-1.5">
            {alerts.map((a, i) => (
              <Notice key={i} tone={a.level === "ERROR" ? "error" : "warning"} icon={a.level === "ERROR" ? OctagonAlert : TriangleAlert}>
                {alertText(a, e)}
              </Notice>
            ))}
          </div>
        </div>
      )}

      <div>
        <Title>Del DXF</Title>
        <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-[5px] text-[12.5px] [&_dd]:text-right [&_dt]:text-subtle">
          <dt>Capa</dt>
          <dd>{e.sourceLayer ?? "—"}</dd>
          <dt>Bloque</dt>
          <dd>{e.blockName ?? "—"}</dd>
          <dt>Handles</dt>
          <dd className="font-mono break-all">{e.handles.join(", ") || "dibujado a mano"}</dd>
          <dt>Cantidad base</dt>
          <dd className="font-mono">
            {n4(e.baseQuantity)} {e.baseUnit ?? ""}
          </dd>
          <dt>Id</dt>
          <dd className="font-mono">{e.id}</dd>
        </dl>
      </div>
    </>
  );
}

function ContributionRow({ ws, e, line }: { ws: Workspace; e: DetectedElement; line: TakeoffLine }) {
  const contributions = useLineContributions(ws, line);
  const { chooseLine, setTab, toggleOpenLine, openLines } = useTakeoffStore();
  const rule = ws.rules.get(line.takeoffRuleId);
  const c = contributions.data?.get(e.id);
  const result = rule && c ? contributionText(rule.formula, c, e) : null;
  return (
    <button
      className="flex justify-between gap-2 rounded-md border bg-card px-2 py-1.5 text-left text-xs hover:border-border-strong"
      onClick={() => {
        setTab("sheet");
        if (!openLines.has(line.key)) toggleOpenLine(line.key);
        chooseLine(line.key);
      }}
    >
      <span className="min-w-0">
        <b>{line.measure}</b> · <span className="text-subtle">{line.catalogCode}</span>
        <br />
        <span className="font-mono text-subtle">{result?.text ?? (contributions.isLoading ? "…" : "")}</span>
      </span>
      <span className="text-right whitespace-nowrap">
        <b className="font-mono">{c && !result?.missingHeight ? n4(c.quantity) : "—"}</b> {line.unit.toLowerCase()}
        {result?.missingHeight && (
          <>
            <br />
            <Badge tone="danger">falta altura</Badge>
          </>
        )}
      </span>
    </button>
  );
}

function LineInspector({ ws, line }: { ws: Workspace; line: TakeoffLine }) {
  const { select, openCorrection } = useTakeoffStore();
  const rule = ws.rules.get(line.takeoffRuleId);
  const measured = line.addedTakeoffLineId == null;
  return (
    <>
      <div>
        <Badge className="font-mono">{line.catalogCode}</Badge>
        <h2 className="mt-1.5 text-[15px] font-semibold">{line.workItemName}</h2>
        <div className="text-xs text-subtle">
          {DISCIPLINES[line.discipline]} · {line.measure} · {className(line.elementClass).toLowerCase()}
        </div>
      </div>
      <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-[5px] text-[12.5px] [&_dd]:text-right [&_dt]:text-subtle">
        <dt>Cantidad</dt>
        <dd className="font-mono">
          <b>{n4(line.quantity)}</b> {line.unit.toLowerCase()}
        </dd>
        <dt>Desperdicio</dt>
        <dd className="font-mono">{n2(line.wasteApplied)} %</dd>
        <dt>Elementos</dt>
        <dd className="font-mono">{line.elementIds.length}</dd>
        <dt>Fórmula</dt>
        <dd>{rule ? FORMULAS[rule.formula] : "—"}</dd>
      </dl>
      {!ws.approved && (
        <div className="flex flex-wrap gap-1.5">
          {!line.removed && (
            <Button variant="outline" size="xs" onClick={() => openCorrection("correct", line.key)}>
              <Pencil />
              Corregir cantidad
            </Button>
          )}
          {measured && (
            <Button variant="outline" size="xs" onClick={() => openCorrection("change", line.key)}>
              <RotateCcw />
              Cambiar partida
            </Button>
          )}
        </div>
      )}
      <div>
        <Button variant="outline" size="xs" onClick={() => select(line.elementIds, { fromPlan: false })}>
          <BoxSelect />
          Seleccionar sus {line.elementIds.length} elementos
        </Button>
      </div>
    </>
  );
}

function TypeSection({ ws, e }: { ws: Workspace; e: DetectedElement }) {
  const actions = useElementActions(ws);
  const types = typesOf(ws, e.elementClass);
  if (types.length < 2) return null;
  const current = e.elementTypeId == null ? undefined : ws.elementTypes.get(e.elementTypeId);
  return (
    <div>
      <Title>Tipo</Title>
      <div className="flex flex-col gap-1.5">
        <select
          className="h-[26px] rounded-sm border bg-panel px-2 text-[12.5px] text-foreground"
          value={e.elementTypeId ?? ""}
          disabled={ws.approved || actions.busy}
          onChange={(ev) => {
            const t = ws.elementTypes.get(Number(ev.target.value));
            if (t) void actions.chooseType([e.id], t.id, t.name);
          }}
        >
          {types.map((t) => (
            <option key={t.id} value={t.id}>
              {t.name}
            </option>
          ))}
        </select>
        {e.typeProposed && (
          <Notice tone="info" icon={Info}>
            <b>Propuesto por la IA{current ? `: ${current.name}` : ""}</b>
            {e.typeReason && <div className="mt-0.5 text-[12px]">{e.typeReason}</div>}
            {!ws.approved && (
              <div className="mt-1.5 flex flex-wrap items-center gap-2">
                <Button size="xs" disabled={actions.busy} onClick={() => void actions.confirmTypes([e.id])}>
                  <Check />
                  Confirmar
                </Button>
                <span className="text-[11.5px] text-subtle">u otro tipo en la lista</span>
              </div>
            )}
          </Notice>
        )}
      </div>
    </div>
  );
}

function SelectionTypes({ ws, ids }: { ws: Workspace; ids: number[] }) {
  const actions = useElementActions(ws);
  const proposed = ids.filter((id) => ws.elementsById.get(id)?.typeProposed);
  const classes = new Set(ids.map((id) => ws.elementsById.get(id)?.elementClass ?? "OTHER"));
  const types = classes.size === 1 ? typesOf(ws, [...classes][0]) : [];
  if (!proposed.length && types.length < 2) return null;
  return (
    <div className="flex flex-col gap-1.5">
      {types.length > 1 && !ws.approved && (
        <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
          Tipo de los {ids.length}
          <select
            className="h-[26px] rounded-sm border bg-panel px-2 text-[12.5px] text-foreground"
            value=""
            disabled={actions.busy}
            onChange={(ev) => {
              const t = ws.elementTypes.get(Number(ev.target.value));
              if (t) void actions.chooseType(ids, t.id, t.name);
            }}
          >
            <option value="">Elegir…</option>
            {types.map((t) => (
              <option key={t.id} value={t.id}>
                {t.name}
              </option>
            ))}
          </select>
        </label>
      )}
      {proposed.length > 0 && (
        <div className="flex items-center gap-2 rounded-md border border-info-border bg-info-bg px-2.5 py-1.5 text-[12.5px]">
          <span className="flex-1">
            {proposed.length} {proposed.length === 1 ? "tipo propuesto" : "tipos propuestos"} por la IA
          </span>
          <Button size="xs" disabled={actions.busy || ws.approved} onClick={() => void actions.confirmTypes(proposed)}>
            <Check />
            Confirmar
          </Button>
        </div>
      )}
    </div>
  );
}

function SelectionInspector({ ws, ids }: { ws: Workspace; ids: number[] }) {
  const { resolvedTheme } = useTheme();
  const theme = resolvedTheme === "light" ? "light" : "dark";
  const actions = useElementActions(ws);
  const [height, setHeight] = useState("");
  const [thickness, setThickness] = useState("");
  const byClass = new Map<string, number>();
  for (const id of ids) {
    const c = ws.elementsById.get(id)?.elementClass ?? "OTHER";
    byClass.set(c, (byClass.get(c) ?? 0) + 1);
  }
  const measured = ids.filter((id) => !isSetAside(ws.elementsById.get(id)!));
  if (ws.approved) {
    return (
      <>
        <h2 className="text-[15px] font-semibold">{ids.length} elementos</h2>
        <ClassCounts byClass={byClass} theme={theme} />
      </>
    );
  }
  return (
    <>
      <div>
        <h2 className="text-[15px] font-semibold">{ids.length} elementos</h2>
        <div className="text-xs text-subtle">Los cambios se aplican a todos y el metrado se recalcula una vez.</div>
      </div>
      <ClassCounts byClass={byClass} theme={theme} />
      <SelectionTypes ws={ws} ids={ids} />
      <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
        Cambiar la clase de todos
        <select
          className="h-[26px] rounded-sm border bg-panel px-2 text-[12.5px] text-foreground"
          value=""
          disabled={actions.busy}
          onChange={(ev) => ev.target.value && actions.correct(ids, ev.target.value)}
        >
          <option value="">Elegir…</option>
          {CLASS_CHOICES.map((code) => (
            <option key={code} value={code}>
              {className(code)}
            </option>
          ))}
        </select>
      </label>
      <div className="grid grid-cols-[1fr_1fr_auto] items-end gap-1.5">
        <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
          Altura (m)
          <Input className="h-[26px] font-mono" value={height} onChange={(ev) => setHeight(ev.target.value)} />
        </label>
        <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
          Espesor (m)
          <Input className="h-[26px] font-mono" value={thickness} onChange={(ev) => setThickness(ev.target.value)} />
        </label>
        <Button variant="outline" size="xs" className="h-[26px]" disabled={actions.busy} onClick={() => actions.setParameters(ids, parseMetres(height), parseMetres(thickness))}>
          Poner
        </Button>
      </div>
      <div className="flex flex-wrap gap-1.5">
        <Button variant="outline" size="xs" disabled={actions.busy || !measured.length} onClick={() => actions.confirm(measured)}>
          <Check />
          Confirmar todos
        </Button>
        <Button variant="outline" size="xs" className="text-danger" disabled={actions.busy || !measured.length} onClick={() => actions.exclude(measured)}>
          <EyeOff />
          No se metran
        </Button>
      </div>
    </>
  );
}

function ClassCounts({ byClass, theme }: { byClass: Map<string, number>; theme: "dark" | "light" }) {
  return (
    <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-[5px] text-[12.5px] [&_dd]:text-right">
      {[...byClass].map(([code, n]) => (
        <Fragment key={code}>
          <dt className="flex items-center gap-1.5">
            <i className="inline-block size-2 rounded-full" style={{ background: classColor(code, theme) }} />
            {className(code)}
          </dt>
          <dd className="font-mono">{n}</dd>
        </Fragment>
      ))}
    </dl>
  );
}

function ShapeSection({ ws, e }: { ws: Workspace; e: DetectedElement }) {
  const actions = useElementActions(ws);
  const { tool, setTool } = useTakeoffStore();
  const draft = useEditStore((s) => s.draft);
  const outline = draft?.id === e.id ? draft.outline : e.outline;
  const rectangle = isRectangle(outline);
  const linear = LINEAR_CLASSES.has(e.elementClass) || outline.length < 3;
  const [length, width] = sides(outline);
  const [lengthText, setLengthText] = useState(n2(length));
  const [widthText, setWidthText] = useState(n2(width));
  const changed = e.proposedOutline.length > 0;
  const readOnly = ws.approved;
  const unit = e.baseUnit === "m" ? "largo" : e.baseUnit === "m2" ? "área" : "cuenta 1";

  const applySizes = () => {
    const l = parseMetres(lengthText), w = parseMetres(widthText);
    if (!l || !w) {
      toast.info("Las medidas deben ser mayores que cero");
      return;
    }
    void actions.changeOutline(e.id, resizeRectangle(outline, l, w), `Medidas: ${n2(l)} × ${n2(w)} m · el metrado se recalcula`);
  };

  return (
    <div>
      <Title>
        Forma y medidas {changed && <Badge tone="warning" className="ml-1 normal-case">editada</Badge>}
      </Title>
      {rectangle ? (
        <>
          <div className="grid grid-cols-[1fr_1fr_auto] items-end gap-1.5">
            <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
              Largo (m)
              <Input className="h-[26px] font-mono" value={lengthText} readOnly={readOnly} onChange={(ev) => setLengthText(ev.target.value)} />
            </label>
            <label className="flex flex-col gap-1 text-[11.5px] font-medium text-muted-foreground">
              Ancho (m)
              <Input className="h-[26px] font-mono" value={widthText} readOnly={readOnly} onChange={(ev) => setWidthText(ev.target.value)} />
            </label>
            {!readOnly && (
              <Button variant="outline" size="xs" className="h-[26px]" title="Mantiene el centro y la orientación" disabled={actions.busy} onClick={applySizes}>
                Aplicar
              </Button>
            )}
          </div>
          <Facts rows={[["Área en planta", `${n4(area(outline))} m²`], ["Perímetro", `${n2(2 * (length + width))} m`]]} />
        </>
      ) : linear ? (
        <Facts rows={[["Largo total", `${n2(polylineLength(outline))} m`], ["Tramos", String(outline.length - 1)]]} />
      ) : (
        <Facts rows={[["Área en planta", `${n4(area(outline))} m²`], ["Vértices", String(outline.length)]]} />
      )}
      {!readOnly && (
        <>
          <div className="mt-2 flex flex-wrap gap-1.5">
            <Button
              variant="outline"
              size="xs"
              aria-pressed={tool === "edit"}
              className={cn(tool === "edit" && "border-border-strong bg-elevated")}
              onClick={() => setTool(tool === "edit" ? "select" : "edit")}
            >
              <PenTool />
              Editar en el plano <kbd>E</kbd>
            </Button>
            {changed && (
              <Button variant="outline" size="xs" disabled={actions.busy} onClick={() => actions.restoreOutline(e.id)}>
                <RotateCcw />
                Forma de la IA
              </Button>
            )}
          </div>
          <p className="mt-1.5 text-[11.5px] text-subtle">Cambiar la forma recalcula su cantidad ({unit}). Flechas: 1 cm · Shift + flechas: 10 cm.</p>
        </>
      )}
    </div>
  );
}

function Facts({ rows }: { rows: [string, string][] }) {
  return (
    <dl className="mt-1.5 grid grid-cols-[auto_1fr] gap-x-3 gap-y-[5px] text-[12.5px] [&_dd]:text-right [&_dt]:text-subtle">
      {rows.map(([label, value]) => (
        <Fragment key={label}>
          <dt>{label}</dt>
          <dd className="font-mono">{value}</dd>
        </Fragment>
      ))}
    </dl>
  );
}
