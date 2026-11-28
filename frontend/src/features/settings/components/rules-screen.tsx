"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ChevronRight, LoaderCircle, Pencil, Plus, Ruler, Scale, Sparkles, Trash2 } from "lucide-react";
import { Fragment, useMemo, useState } from "react";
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
import { Dialog, DialogBody, DialogClose, DialogContent, DialogFooter, DialogHeader } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import { className, DISCIPLINE_ORDER, ELEMENT_CLASSES, type ElementClass } from "@/lib/classes";
import type { components } from "@/lib/api/schema";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";
import { cn } from "@/lib/utils";

import { useCatalog } from "../../budget/sources";
import { PROJECT_TYPES } from "../../projects/labels";
import { FORMULAS } from "../../takeoff/labels";
import { ClassLabel, ClassSelect } from "../classes";
import { decimal, Field, selectClass, Switch, toastError } from "../form";
import type { RulesTab } from "../rules-tabs";

type Schemas = components["schemas"];
type TakeoffRule = Schemas["TakeoffRuleResponse"];
type ElementType = Schemas["ElementTypeResponse"];
type SuggestionRule = Schemas["SuggestionRuleResponse"];
type ValidationRule = Schemas["ValidationRuleResponse"];
type Source = NonNullable<SuggestionRule["source"]>;
type ValidationField = NonNullable<ValidationRule["evaluatedField"]>;
type Operator = NonNullable<ValidationRule["operator"]>;

const SOURCES: Record<Source, string> = {
  FOOTPRINT_AREA: "área de la huella",
  BUILT_AREA: "área construida",
  FOUNDATION_VOLUME: "volumen de cimentación",
  FOOTING_PLAN_AREA: "área de zapatas",
  OPENING_PERIMETER: "perímetro de vanos",
  TAKEOFF_RULE: "otra regla de metrado",
  MANUAL: "a mano",
};
const FIELDS: Record<ValidationField, string> = {
  ELEMENT_HEIGHT: "altura",
  ELEMENT_THICKNESS: "espesor",
  ELEMENT_LENGTH: "largo",
  ELEMENT_WIDTH: "ancho",
  ELEMENT_PLAN_AREA: "área en planta",
  ELEMENT_HEIGHT_TO_THICKNESS: "altura / espesor",
  ITEM_QUANTITY: "cantidad de la partida",
  ITEM_RATIO: "una medida entre otra",
  BUILT_AREA_INDICATOR: "una medida por m² techado",
};

const KINDS: Record<string, string> = { EXCLUDED: "elementos sacados", SIDES: "lados expuestos", FACES: "caras", RATIO: "cuantía" };
const OPERATORS: Record<Operator, string> = { GREATER_OR_EQUAL: "mayor o igual que", LESS_OR_EQUAL: "menor o igual que", BETWEEN: "entre", EQUAL_TO: "igual a" };

const KEYS = { metrado: ["takeoff-rules"], sugerencias: ["suggestion-rules"], normativas: ["validation-rules"] } as const;

function condition(r: ValidationRule): string {
  const bound = (() => {
    switch (r.operator) {
      case "GREATER_OR_EQUAL":
        return `≥ ${n2(r.minValue)}`;
      case "LESS_OR_EQUAL":
        return `≤ ${n2(r.maxValue)}`;
      case "BETWEEN":
        return `entre ${n2(r.minValue)} y ${n2(r.maxValue)}`;
      default:
        return `= ${n2(r.minValue)}`;
    }
  })();
  if (r.evaluatedField === "ITEM_RATIO") return `${r.measure} ÷ ${r.denominatorMeasure}${r.denominatorElement ? ` (${className(r.denominatorElement).toLowerCase()})` : ""} ${bound}`;
  if (r.evaluatedField === "BUILT_AREA_INDICATOR") return `${r.measure} por m² techado ${bound}`;
  return bound;
}

export function RulesScreen({ initialTab }: { initialTab: RulesTab }) {
  const queryClient = useQueryClient();
  const [tab, setTab] = useState<RulesTab>(initialTab);
  const [editing, setEditing] = useState<{ tab: RulesTab; id?: number } | null>(null);
  const [removing, setRemoving] = useState<ValidationRule | null>(null);
  const takeoff = useQuery({ queryKey: KEYS.metrado, queryFn: () => unwrap(api.GET("/api/catalog/takeoff-rules")) });
  const types = useQuery({ queryKey: ["element-types"], staleTime: 5 * 60_000, queryFn: () => unwrap(api.GET("/api/catalog/element-types")) });
  const frequent = useQuery({ queryKey: ["frequent-corrections"], staleTime: 5 * 60_000, queryFn: () => unwrap(api.GET("/api/takeoff-corrections/frequent")) });
  const suggestion = useQuery({ queryKey: KEYS.sugerencias, queryFn: () => unwrap(api.GET("/api/catalog/budget-suggestion-rules")) });
  const validation = useQuery({ queryKey: KEYS.normativas, queryFn: () => unwrap(api.GET("/api/catalog/validation-rules")) });

  const choose = (t: RulesTab) => {
    setTab(t);
    window.history.replaceState(null, "", `?tipo=${t}`);
  };
  const refresh = (t: RulesTab) => queryClient.invalidateQueries({ queryKey: KEYS[t] });

  const toggle = async (t: "sugerencias", id: number, on: boolean) => {
    try {
      const path = { params: { path: { id } } };
      await unwrap(on ? api.POST("/api/catalog/budget-suggestion-rules/{id}/activate", path) : api.POST("/api/catalog/budget-suggestion-rules/{id}/deactivate", path));
      toast.success(on ? "Regla activada" : "Regla desactivada: los metrados y presupuestos nuevos no la usan");
      await refresh(t);
    } catch (e) {
      toastError(e);
    }
  };
  const remove = async (r: ValidationRule) => {
    try {
      await unwrap(api.DELETE("/api/catalog/validation-rules/{id}", { params: { path: { id: r.id! } } }));
      toast.success("Regla borrada");
      await refresh("normativas");
    } catch (e) {
      toastError(e);
    }
  };

  const tabs = [
    { key: "metrado" as const, icon: Ruler, label: "De metrado", n: types.data ? new Set(types.data.map((t) => t.elementClass)).size : undefined },
    { key: "sugerencias" as const, icon: Sparkles, label: "Sugerencias del presupuesto", n: suggestion.data?.length },
    { key: "normativas" as const, icon: Scale, label: "Normativas (RNE)", n: validation.data?.length },
  ];
  const failed = { metrado: takeoff, sugerencias: suggestion, normativas: validation }[tab].isError || (tab === "metrado" && types.isError);
  const editButton = (id: number) => (
    <Button variant="ghost" size="icon-xs" title="Editar" onClick={() => setEditing({ tab, id })}>
      <Pencil />
    </Button>
  );

  return (
    <>
      <TopBar crumbs={["Configuración", "Reglas"]} />
      <Page>
        <RoleGate roles={["ADMINISTRATOR"]}>
          <PageHeader
            title="Reglas"
            text="Cómo se mide cada clase, qué partidas sugiere el presupuesto y qué se valida con el Reglamento Nacional de Edificaciones."
            actions={
              tab !== "metrado" && (
                <Button onClick={() => setEditing({ tab })}>
                  <Plus />
                  Nueva regla
                </Button>
              )
            }
          />
          <div className="flex flex-wrap gap-1 border-b" role="tablist">
            {tabs.map((t) => (
              <button
                key={t.key}
                role="tab"
                aria-selected={tab === t.key}
                onClick={() => choose(t.key)}
                className={cn(
                  "-mb-px inline-flex items-center gap-1.5 border-b-2 px-3 py-2 text-[13px] font-medium",
                  tab === t.key ? "border-foreground text-foreground" : "border-transparent text-muted-foreground hover:text-foreground",
                )}
              >
                <t.icon className="size-4" />
                {t.label}
                <Badge>{t.n ?? "…"}</Badge>
              </button>
            ))}
          </div>
          {failed && <Notice tone="error">{errorMessage(undefined)}</Notice>}
          <div className="overflow-hidden rounded-xl border bg-card">
            <div className="max-h-[66vh] overflow-auto">
              {tab === "metrado" && (
                <>
                  <p className="border-b px-4 py-2.5 text-[12.5px] text-subtle">
                    Cada clase tiene sus tipos y cada tipo sus medidas, que define el sistema según lo que reconoce la IA. Aquí solo se elige la partida de cada medida; lo que no corresponda en un proyecto se corrige en su metrado.
                  </p>
                  {(frequent.data ?? []).length > 0 && (
                    <div className="border-b px-4 py-2.5">
                      <Notice tone="info">
                        <b>Correcciones que se repiten en los metrados.</b> Si siempre se corrige igual, quizá la partida o el tipo de la regla deban cambiar:
                        <ul className="mt-1 list-disc pl-5">
                          {(frequent.data ?? []).slice(0, 6).map((f, i) => (
                            <li key={i}>
                              {f.measure} de {className(f.elementClass ?? "OTHER").toLowerCase()}: {KINDS[f.kind ?? ""] ?? f.kind} en {f.elements} elementos de {f.drawingSets} metrados
                            </li>
                          ))}
                        </ul>
                      </Notice>
                    </div>
                  )}
                  <TakeoffRulesTree rules={takeoff.data ?? []} types={types.data ?? []} onEdit={(id) => setEditing({ tab, id })} />
                </>
              )}
              {tab === "sugerencias" && (
                <table className="data-table min-w-[980px] text-[13px]">
                  <thead className="sticky top-0 z-[1] bg-card">
                    <tr>
                      <th>Sugerencia</th>
                      <th>Cantidad sale de</th>
                      <th className="num">Factor</th>
                      <th>Capítulo</th>
                      <th>Und</th>
                      <th>Partida por defecto</th>
                      <th>Activa</th>
                      <th />
                    </tr>
                  </thead>
                  <tbody>
                    {(suggestion.data ?? []).map((r) => (
                      <tr key={r.id} className={r.active ? undefined : "text-subtle"}>
                        <td>
                          <b>{r.description}</b>
                        </td>
                        <td>
                          {SOURCES[r.source ?? "MANUAL"]}
                          {r.sourceElementClass && (
                            <span className="text-subtle">
                              {" "}
                              · <ClassLabel code={r.sourceElementClass} /> ({r.sourceMeasure})
                            </span>
                          )}
                        </td>
                        <td className="num font-mono">{n2(r.factor)}</td>
                        <td className="font-mono">{r.chapterCode}</td>
                        <td className="font-mono">{r.unit}</td>
                        <td>
                          <DefaultItem code={r.defaultCatalogCode} item={r.defaultWorkItem} />
                        </td>
                        <td>
                          <Switch on={!!r.active} title={r.active ? "Desactivar" : "Activar"} onChange={(on) => void toggle("sugerencias", r.id!, on)} />
                        </td>
                        <td className="num">{editButton(r.id!)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
              {tab === "normativas" && (
                <table className="data-table min-w-[900px] text-[13px]">
                  <thead className="sticky top-0 z-[1] bg-card">
                    <tr>
                      <th>Regla</th>
                      <th>Clase</th>
                      <th>Condición</th>
                      <th>Nivel</th>
                      <th>Norma (RNE)</th>
                      <th />
                    </tr>
                  </thead>
                  <tbody>
                    {(validation.data ?? []).map((r) => (
                      <tr key={r.id}>
                        <td>
                          <b>{r.description}</b>
                          {r.applicableProjectType && <div className="text-xs text-subtle">Solo en {PROJECT_TYPES[r.applicableProjectType].toLowerCase()}</div>}
                        </td>
                        <td>{r.applicableElement ? <ClassLabel code={r.applicableElement} /> : <span className="text-subtle">Todas</span>}</td>
                        <td className="font-mono whitespace-nowrap">
                          {FIELDS[r.evaluatedField ?? "ELEMENT_HEIGHT"]} {condition(r)}
                          {r.expectedUnit ? ` ${r.expectedUnit}` : ""}
                        </td>
                        <td>
                          <Badge tone={r.alertLevel === "ERROR" ? "danger" : "warning"}>{r.alertLevel === "ERROR" ? "Error" : "Aviso"}</Badge>
                        </td>
                        <td className="text-subtle">{r.standardReference || "—"}</td>
                        <td className="num whitespace-nowrap">
                          {editButton(r.id!)}
                          <Button variant="ghost" size="icon-xs" title="Borrar" onClick={() => setRemoving(r)}>
                            <Trash2 />
                          </Button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </div>
        </RoleGate>
      </Page>
      {editing?.tab === "metrado" && editing.id != null && takeoff.data?.some((r) => r.id === editing.id) && (
        <WorkItemDialog
          rule={takeoff.data.find((r) => r.id === editing.id)!}
          type={types.data?.find((t) => t.id === takeoff.data!.find((r) => r.id === editing.id)!.elementTypeId)}
          onClose={() => setEditing(null)}
          onSaved={() => refresh("metrado")}
        />
      )}
      {editing?.tab === "sugerencias" && (
        <SuggestionRuleDialog rule={suggestion.data?.find((r) => r.id === editing.id)} all={suggestion.data ?? []} takeoff={takeoff.data ?? []} onClose={() => setEditing(null)} onSaved={() => refresh("sugerencias")} />
      )}
      {editing?.tab === "normativas" && (
        <ValidationRuleDialog rule={validation.data?.find((r) => r.id === editing.id)} takeoff={takeoff.data ?? []} onClose={() => setEditing(null)} onSaved={() => refresh("normativas")} />
      )}
      <AlertDialog open={removing != null} onOpenChange={(open) => !open && setRemoving(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Borrar la regla «{removing?.description}»?</AlertDialogTitle>
            <AlertDialogDescription>Los metrados que se calculen después ya no la revisan. Las alertas ya dadas no cambian.</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction variant="destructive" onClick={() => removing && void remove(removing)}>
              Borrar
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}

type ClassNode = { code: string; types: { type: ElementType; rules: TakeoffRule[] }[]; measures: number; missing: number };

const missingItem = (r: TakeoffRule) => !r.defaultCatalogCode || !r.defaultWorkItem;

function TakeoffRulesTree({ rules, types, onEdit }: { rules: TakeoffRule[]; types: ElementType[]; onEdit: (ruleId: number) => void }) {
  const [openClasses, setOpenClasses] = useState<Set<string>>(new Set());
  const [openTypes, setOpenTypes] = useState<Set<number>>(new Set());
  const classes = useMemo<ClassNode[]>(() => {
    const order = (code: string) => {
      const discipline = (ELEMENT_CLASSES as Record<string, ElementClass>)[code]?.discipline;
      const first = Math.min(...rules.filter((r) => r.elementClass === code).map((r) => r.sortOrder ?? 0));
      return [discipline ? DISCIPLINE_ORDER.indexOf(discipline) : 99, first] as const;
    };
    const codes = [...new Set(types.map((t) => t.elementClass ?? ""))].filter((c) => rules.some((r) => r.elementClass === c));
    return codes
      .sort((a, b) => {
        const [da, fa] = order(a);
        const [db, fb] = order(b);
        return da - db || fa - fb;
      })
      .map((code) => {
        const classTypes = types.filter((t) => t.elementClass === code).map((type) => ({ type, rules: rules.filter((r) => r.elementTypeId === type.id) }));
        const all = classTypes.flatMap((t) => t.rules);
        return { code, types: classTypes, measures: new Set(all.map((r) => r.measure)).size, missing: all.filter(missingItem).length };
      });
  }, [rules, types]);

  const toggleClass = (c: ClassNode) => {
    const open = !openClasses.has(c.code);
    setOpenClasses((s) => {
      const next = new Set(s);
      if (open) next.add(c.code);
      else next.delete(c.code);
      return next;
    });
    if (open && c.types.length === 1) setOpenTypes((s) => new Set(s).add(c.types[0].type.id!));
  };
  const toggleType = (id: number) =>
    setOpenTypes((s) => {
      const next = new Set(s);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });

  if (!classes.length) return <p className="px-4 py-6 text-center text-subtle">Cargando…</p>;
  return (
    <table className="data-table min-w-[900px] text-[13px]">
      <thead className="sticky top-0 z-[1] bg-card">
        <tr>
          <th className="w-8" />
          <th>Clase · tipo · medida</th>
          <th>Fórmula</th>
          <th>Und</th>
          <th>Grupo</th>
          <th>Partida</th>
          <th className="w-10" />
        </tr>
      </thead>
      <tbody>
        {classes.map((c) => {
          const classOpen = openClasses.has(c.code);
          return (
            <Fragment key={c.code}>
              <tr className="row cursor-pointer" aria-expanded={classOpen} onClick={() => toggleClass(c)}>
                <td>
                  <ChevronRight className={cn("size-4 text-subtle transition-transform", classOpen && "rotate-90")} />
                </td>
                <td colSpan={4}>
                  <span className="inline-flex flex-wrap items-center gap-2">
                    <b>
                      <ClassLabel code={c.code} />
                    </b>
                    <span className="text-xs text-subtle">
                      {c.types.length} {c.types.length === 1 ? "tipo" : "tipos"} · {c.measures} {c.measures === 1 ? "medida" : "medidas"}
                    </span>
                  </span>
                </td>
                <td colSpan={2}>{c.missing > 0 && <Badge tone="warning">{c.missing} sin partida</Badge>}</td>
              </tr>
              {classOpen &&
                c.types.map(({ type, rules: typeRules }) => {
                  const typeOpen = openTypes.has(type.id!);
                  const missing = typeRules.filter(missingItem).length;
                  return (
                    <Fragment key={type.id}>
                      <tr className="row sub cursor-pointer" aria-expanded={typeOpen} onClick={() => toggleType(type.id!)}>
                        <td>
                          <ChevronRight className={cn("size-4 text-subtle transition-transform", typeOpen && "rotate-90")} />
                        </td>
                        <td colSpan={4}>
                          <span className="inline-flex flex-wrap items-center gap-2">
                            <Badge>Tipo</Badge>
                            <b>{type.name}</b>
                            {type.isDefault && c.types.length > 1 && <span className="text-xs text-subtle">por defecto</span>}
                            <span className="text-xs text-subtle">
                              {typeRules.length} {typeRules.length === 1 ? "medida" : "medidas"}
                            </span>
                          </span>
                        </td>
                        <td colSpan={2}>{missing > 0 && <Badge tone="warning">{missing} sin partida</Badge>}</td>
                      </tr>
                      {typeOpen &&
                        typeRules.map((r) => (
                          <tr key={r.id} className="sub">
                            <td />
                            <td>
                              <span className="text-subtle">Medida ·</span> {r.measure}
                            </td>
                            <td>
                              {FORMULAS[r.formula ?? "COUNT"]}
                              {r.formula === "STEEL_BY_RATIO" && r.ratio != null && <span className="text-subtle"> · {n2(r.ratio)} kg/m³</span>}
                            </td>
                            <td className="font-mono">{r.unit}</td>
                            <td className="font-mono text-subtle">{r.itemGroupCode}</td>
                            <td>
                              <DefaultItem code={r.defaultCatalogCode} item={r.defaultWorkItem} />
                              {r.defaultWorkItem?.name && <div className="max-w-[340px] truncate text-xs text-subtle">{r.defaultWorkItem.name}</div>}
                            </td>
                            <td className="num">
                              <Button variant="ghost" size="icon-xs" title="Elegir la partida" onClick={() => onEdit(r.id!)}>
                                <Pencil />
                              </Button>
                            </td>
                          </tr>
                        ))}
                    </Fragment>
                  );
                })}
            </Fragment>
          );
        })}
      </tbody>
    </table>
  );
}

function WorkItemDialog({ rule, type, onClose, onSaved }: { rule: TakeoffRule; type?: ElementType; onClose: () => void; onSaved: () => Promise<unknown> }) {
  const catalog = useCatalog();
  const [code, setCode] = useState(rule.defaultWorkItem ? (rule.defaultCatalogCode ?? "") : "");
  const { busy, run } = useSave(onSaved, onClose);
  const group = rule.itemGroupCode ?? "";
  const unit = (rule.unit ?? "").toUpperCase();
  const items = (catalog.data?.items ?? [])
    .filter((w) => w.catalogCode.startsWith(`${group}.`) && w.unit.toUpperCase() === unit)
    .sort((a, b) => a.catalogCode.localeCompare(b.catalogCode, "es", { numeric: true }));
  const problem = catalog.isLoading ? "Cargando el catálogo…" : !code ? "Elige la partida" : null;
  const save = () =>
    run(
      () => unwrap(api.PUT("/api/catalog/takeoff-rules/{id}", { params: { path: { id: rule.id! } }, body: { defaultCatalogCode: code } })),
      "Partida guardada: se aplica a los metrados que se calculen después",
    );
  return (
    <DialogFrame title="Partida de la medida" problem={problem} busy={busy} onClose={onClose} onSave={() => void save()}>
      <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-1 text-[13px] [&_dt]:text-subtle">
        <dt>Clase</dt>
        <dd>
          <ClassLabel code={rule.elementClass ?? "OTHER"} />
        </dd>
        <dt>Tipo</dt>
        <dd>{type?.name ?? "—"}</dd>
        <dt>Medida</dt>
        <dd>
          <b>{rule.measure}</b> · {FORMULAS[rule.formula ?? "COUNT"]} · <span className="font-mono">{rule.unit}</span>
        </dd>
      </dl>
      {rule.defaultCatalogCode && !rule.defaultWorkItem && <Notice tone="warning">La partida {rule.defaultCatalogCode} no está activa en el catálogo: elige otra.</Notice>}
      <Field
        label={`Partida (grupo ${group}, en ${unit})`}
        help={items.length ? `${items.length} partidas del grupo en ${unit}` : catalog.isLoading ? undefined : "El catálogo no tiene partidas de este grupo en esta unidad"}
        error={!catalog.isLoading && !items.length}
      >
        <select className={selectClass} value={code} autoFocus onChange={(ev) => setCode(ev.target.value)}>
          <option value="">Elegir…</option>
          {items.map((w) => (
            <option key={w.id} value={w.catalogCode}>
              {w.catalogCode} · {w.name}
            </option>
          ))}
        </select>
      </Field>
    </DialogFrame>
  );
}

function DefaultItem({ code, item }: { code?: string; item?: { name?: string } }) {
  if (!code) return <Badge tone="warning">sin partida</Badge>;
  return (
    <span className="font-mono" title={item?.name ?? "No está activa en el catálogo"}>
      {code}
      {!item && (
        <Badge tone="warning" className="ml-1.5 font-sans">
          no está en el catálogo
        </Badge>
      )}
    </span>
  );
}

function useItemsUnder(prefix: string) {
  const catalog = useCatalog();
  const items = (catalog.data?.items ?? []).filter((w) => prefix && w.catalogCode.startsWith(`${prefix}.`));
  return { items, find: (code: string) => catalog.data?.items.find((w) => w.catalogCode === code) };
}

function DefaultItemField({ prefix, unit, value, onChange }: { prefix: string; unit: string; value: string; onChange: (v: string) => void }) {
  const { items, find } = useItemsUnder(prefix);
  const code = value.trim().toUpperCase();
  const item = code ? find(code) : undefined;
  const help = !code
    ? "Opcional: sin partida, la línea queda pendiente de elegir"
    : !item
      ? "No está activa en el catálogo"
      : !code.startsWith(`${prefix}.`)
        ? `Debe estar bajo ${prefix}`
        : item.unit !== unit
          ? `${item.name} se mide en ${item.unit}`
          : item.name;
  const bad = !!code && (!item || !code.startsWith(`${prefix}.`) || item.unit !== unit);
  return (
    <Field label="Partida por defecto" help={help} error={bad}>
      <Input value={value} list="rule-items" placeholder={prefix ? `${prefix}.…` : ""} aria-invalid={bad} className="font-mono text-foreground" onChange={(ev) => onChange(ev.target.value)} />
      <datalist id="rule-items">
        {items.slice(0, 200).map((w) => (
          <option key={w.id} value={w.catalogCode}>
            {w.name} · {w.unit}
          </option>
        ))}
      </datalist>
    </Field>
  );
}

function useGroupCodes() {
  return useQuery({ queryKey: ["catalog-groups"], staleTime: 60_000, queryFn: () => unwrap(api.GET("/api/catalog/groups")) });
}

function GroupField({ label, value, onChange, help }: { label: string; value: string; onChange: (v: string) => void; help?: string }) {
  const groups = useGroupCodes();
  const code = value.trim().toUpperCase();
  const group = groups.data?.find((g) => g.code === code);
  return (
    <Field label={label} help={code ? (group ? group.name : "No es un grupo del catálogo") : help} error={!!code && !!groups.data && !group}>
      <Input value={value} list="rule-groups" aria-invalid={!!code && !!groups.data && !group} className="font-mono text-foreground" onChange={(ev) => onChange(ev.target.value)} />
      <datalist id="rule-groups">
        {(groups.data ?? []).map((g) => (
          <option key={g.id} value={g.code}>
            {g.name}
          </option>
        ))}
      </datalist>
    </Field>
  );
}

function DialogFrame({ title, problem, busy, onClose, onSave, children }: { title: string; problem: string | null; busy: boolean; onClose: () => void; onSave: () => void; children: React.ReactNode }) {
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="w-[min(620px,calc(100vw-32px))]">
        <DialogHeader title={title} />
        <DialogBody>{children}</DialogBody>
        <DialogFooter>
          {problem && <span className="mr-auto self-center text-xs text-subtle">{problem}</span>}
          <DialogClose asChild>
            <Button variant="outline">Cancelar</Button>
          </DialogClose>
          <Button disabled={!!problem || busy} onClick={onSave}>
            {busy && <LoaderCircle className="animate-spin" />}
            Guardar
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function useSave(onSaved: () => Promise<unknown>, onClose: () => void) {
  const [busy, setBusy] = useState(false);
  const run = async (call: () => Promise<unknown>, message: string) => {
    setBusy(true);
    try {
      await call();
      await onSaved();
      toast.success(message);
      onClose();
    } catch (e) {
      toastError(e);
    } finally {
      setBusy(false);
    }
  };
  return { busy, run };
}

const nextOrder = (rules: { sortOrder?: number }[]) => Math.max(0, ...rules.map((r) => r.sortOrder ?? 0)) + 10;

function SuggestionRuleDialog({
  rule,
  all,
  takeoff,
  onClose,
  onSaved,
}: {
  rule?: SuggestionRule;
  all: SuggestionRule[];
  takeoff: TakeoffRule[];
  onClose: () => void;
  onSaved: () => Promise<unknown>;
}) {
  const [description, setDescription] = useState(rule?.description ?? "");
  const [source, setSource] = useState<Source>(rule?.source ?? "FOOTPRINT_AREA");
  const [sourceRule, setSourceRule] = useState(rule?.sourceElementClass ? `${rule.sourceElementClass}|${rule.sourceMeasure}` : "");
  const [factor, setFactor] = useState(String(rule?.factor ?? 1));
  const [chapter, setChapter] = useState(rule?.chapterCode ?? "");
  const [unit, setUnit] = useState(rule?.unit ?? "M2");
  const [defaultCode, setDefaultCode] = useState(rule?.defaultCatalogCode ?? "");
  const [order, setOrder] = useState(String(rule?.sortOrder ?? nextOrder(all)));
  const { busy, run } = useSave(onSaved, onClose);

  const fromRule = source === "TAKEOFF_RULE";
  const problem = !description.trim()
    ? "Escribe la sugerencia"
    : fromRule && !sourceRule
      ? "Elige la regla de metrado de la que sale"
      : decimal(factor) == null
        ? "El factor es un número"
        : !chapter.trim()
          ? "Escribe el capítulo"
          : !unit.trim()
            ? "Escribe la unidad"
            : !Number.isInteger(Number(order))
              ? "El orden es un número entero"
              : null;

  const save = () =>
    run(() => {
      const [sourceElementClass, sourceMeasure] = fromRule ? sourceRule.split("|") : [undefined, undefined];
      const body = {
        description: description.trim(),
        source,
        sourceElementClass,
        sourceMeasure,
        factor: decimal(factor)!,
        chapterCode: chapter.trim().toUpperCase(),
        unit: unit.trim().toUpperCase(),
        defaultCatalogCode: defaultCode.trim().toUpperCase() || undefined,
        sortOrder: Number(order),
      };
      return rule
        ? unwrap(api.PUT("/api/catalog/budget-suggestion-rules/{id}", { params: { path: { id: rule.id! } }, body }))
        : unwrap(api.POST("/api/catalog/budget-suggestion-rules", { body }));
    }, rule ? "Regla guardada: se aplica a los presupuestos que se generen" : "Regla creada");

  return (
    <DialogFrame title={rule ? "Editar sugerencia del presupuesto" : "Nueva sugerencia del presupuesto"} problem={problem} busy={busy} onClose={onClose} onSave={() => void save()}>
      <Field label="Sugerencia">
        <Input autoFocus value={description} maxLength={150} placeholder="Limpieza del terreno" className="text-foreground" onChange={(ev) => setDescription(ev.target.value)} />
      </Field>
      <div className="grid grid-cols-[minmax(0,1fr)_110px] gap-3">
        <Field label="La cantidad sale de">
          <select className={selectClass} value={source} onChange={(ev) => setSource(ev.target.value as Source)}>
            {Object.entries(SOURCES).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Factor">
          <Input value={factor} inputMode="decimal" className="text-right font-mono text-foreground" onChange={(ev) => setFactor(ev.target.value)} />
        </Field>
      </div>
      {fromRule && (
        <Field label="Regla de metrado">
          <select className={selectClass} value={sourceRule} onChange={(ev) => setSourceRule(ev.target.value)}>
            <option value="">Elegir…</option>
            {takeoff
              .filter((r, i) => takeoff.findIndex((o) => o.elementClass === r.elementClass && o.measure === r.measure) === i)
              .map((r) => (
                <option key={r.id} value={`${r.elementClass}|${r.measure}`}>
                  {className(r.elementClass ?? "")} · {r.measure} ({r.unit})
                </option>
              ))}
          </select>
        </Field>
      )}
      <div className="grid grid-cols-[minmax(0,1fr)_110px] gap-3">
        <GroupField label="Capítulo" value={chapter} onChange={setChapter} />
        <Field label="Unidad">
          <Input value={unit} maxLength={20} className="font-mono text-foreground" onChange={(ev) => setUnit(ev.target.value)} />
        </Field>
      </div>
      <div className="grid grid-cols-[minmax(0,1fr)_110px] gap-3">
        <DefaultItemField prefix={chapter.trim().toUpperCase()} unit={unit.trim().toUpperCase()} value={defaultCode} onChange={setDefaultCode} />
        <Field label="Orden">
          <Input value={order} inputMode="numeric" className="font-mono text-foreground" onChange={(ev) => setOrder(ev.target.value)} />
        </Field>
      </div>
    </DialogFrame>
  );
}

function ValidationRuleDialog({ rule, takeoff, onClose, onSaved }: { rule?: ValidationRule; takeoff: TakeoffRule[]; onClose: () => void; onSaved: () => Promise<unknown> }) {
  const [description, setDescription] = useState(rule?.description ?? "");
  const [element, setElement] = useState(rule?.applicableElement ?? "");
  const [field, setField] = useState<ValidationField>(rule?.evaluatedField ?? "ELEMENT_HEIGHT");
  const [operator, setOperator] = useState<Operator>(rule?.operator ?? "GREATER_OR_EQUAL");
  const [min, setMin] = useState(rule?.minValue != null ? String(rule.minValue) : "");
  const [max, setMax] = useState(rule?.maxValue != null ? String(rule.maxValue) : "");
  const [expectedUnit, setExpectedUnit] = useState(rule?.expectedUnit ?? "");
  const [projectType, setProjectType] = useState(rule?.applicableProjectType ?? "");
  const [level, setLevel] = useState(rule?.alertLevel ?? "WARNING");
  const [reference, setReference] = useState(rule?.standardReference ?? "");
  const [measure, setMeasure] = useState(rule?.measure ?? "");
  const [denominatorElement, setDenominatorElement] = useState(rule?.denominatorElement ?? "");
  const [denominatorMeasure, setDenominatorMeasure] = useState(rule?.denominatorMeasure ?? "");
  const { busy, run } = useSave(onSaved, onClose);
  const measuresOf = (cls: string) => [...new Set(takeoff.filter((r) => !cls || r.elementClass === cls).map((r) => r.measure ?? ""))].sort((a, b) => a.localeCompare(b, "es"));
  const ratio = field === "ITEM_RATIO";
  const byMeasure = ratio || field === "BUILT_AREA_INDICATOR";

  const usesMin = operator !== "LESS_OR_EQUAL";
  const usesMax = operator === "LESS_OR_EQUAL" || operator === "BETWEEN";
  const minV = decimal(min);
  const maxV = decimal(max);
  const problem = !description.trim()
    ? "Escribe la regla"
    : byMeasure && !measure
      ? "Elige la medida que se revisa"
      : ratio && (!denominatorElement || !denominatorMeasure)
        ? "Elige la medida entre la que se divide"
        : usesMin && minV == null
      ? "Escribe el valor mínimo"
      : usesMax && maxV == null
        ? "Escribe el valor máximo"
        : operator === "BETWEEN" && minV! > maxV!
          ? errorMessage("INVALID_RULE_BOUNDS")
          : null;

  const save = () =>
    run(() => {
      const body = {
        description: description.trim(),
        evaluatedField: field,
        operator,
        minValue: usesMin ? minV! : undefined,
        maxValue: usesMax ? maxV! : undefined,
        expectedUnit: field === "ITEM_QUANTITY" ? expectedUnit.trim().toUpperCase() || undefined : undefined,
        applicableElement: element || undefined,
        applicableProjectType: (projectType || undefined) as ValidationRule["applicableProjectType"],
        alertLevel: level,
        standardReference: reference.trim() || undefined,
        workItemId: rule?.workItemId,
        measure: byMeasure ? measure : undefined,
        denominatorElement: ratio ? denominatorElement : undefined,
        denominatorMeasure: ratio ? denominatorMeasure : undefined,
      };
      return rule
        ? unwrap(api.PUT("/api/catalog/validation-rules/{id}", { params: { path: { id: rule.id! } }, body }))
        : unwrap(api.POST("/api/catalog/validation-rules", { body }));
    }, rule ? "Regla guardada: se revisa al recalcular los metrados" : "Regla creada");

  return (
    <DialogFrame title={rule ? "Editar regla normativa" : "Nueva regla normativa"} problem={problem} busy={busy} onClose={onClose} onSave={() => void save()}>
      <Field label="Regla">
        <Input autoFocus value={description} placeholder="Altura mínima de muros" className="text-foreground" onChange={(ev) => setDescription(ev.target.value)} />
      </Field>
      <div className="grid grid-cols-2 gap-3">
        <Field label="Clase">
          <ClassSelect value={element} onChange={setElement} empty="Todas" />
        </Field>
        <Field label="Tipo de proyecto">
          <select className={selectClass} value={projectType} onChange={(ev) => setProjectType(ev.target.value as typeof projectType)}>
            <option value="">Todos</option>
            {Object.entries(PROJECT_TYPES).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </Field>
      </div>
      <div className="grid grid-cols-[minmax(0,1fr)_minmax(0,1fr)_100px_100px] gap-3 max-[560px]:grid-cols-2">
        <Field label="Se revisa">
          <select className={selectClass} value={field} onChange={(ev) => setField(ev.target.value as ValidationField)}>
            {Object.entries(FIELDS).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Condición">
          <select className={selectClass} value={operator} onChange={(ev) => setOperator(ev.target.value as Operator)}>
            {Object.entries(OPERATORS).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </Field>
        <Field label={operator === "EQUAL_TO" ? "Valor" : "Mínimo"}>
          <Input value={min} disabled={!usesMin} inputMode="decimal" className="text-right font-mono text-foreground" onChange={(ev) => setMin(ev.target.value)} />
        </Field>
        <Field label="Máximo">
          <Input value={max} disabled={!usesMax} inputMode="decimal" className="text-right font-mono text-foreground" onChange={(ev) => setMax(ev.target.value)} />
        </Field>
      </div>
      <div className="grid grid-cols-[120px_minmax(0,1fr)_120px] gap-3 max-[560px]:grid-cols-1">
        <Field label="Nivel">
          <select className={selectClass} value={level} onChange={(ev) => setLevel(ev.target.value as typeof level)}>
            <option value="WARNING">Aviso</option>
            <option value="ERROR">Error (bloquea aprobar)</option>
          </select>
        </Field>
        <Field label="Norma (RNE)">
          <Input value={reference} maxLength={150} placeholder="A.010 art. 22" className="text-foreground" onChange={(ev) => setReference(ev.target.value)} />
        </Field>
        <Field label="Unidad esperada">
          <Input value={expectedUnit} disabled={field !== "ITEM_QUANTITY"} maxLength={20} className="font-mono text-foreground" onChange={(ev) => setExpectedUnit(ev.target.value)} />
        </Field>
      </div>
      {byMeasure && (
        <div className="grid grid-cols-2 gap-3">
          <Field label={`Medida${element ? "" : " (de todas las clases)"}`}>
            <select className={selectClass} value={measure} onChange={(ev) => setMeasure(ev.target.value)}>
              <option value="">Elegir…</option>
              {measuresOf(element).map((m) => (
                <option key={m} value={m}>
                  {m}
                </option>
              ))}
            </select>
          </Field>
          {ratio && (
            <div className="grid grid-cols-2 gap-2">
              <Field label="Entre la clase">
                <ClassSelect value={denominatorElement} onChange={(v) => (setDenominatorElement(v), setDenominatorMeasure(""))} empty="Elegir…" />
              </Field>
              <Field label="Y su medida">
                <select className={selectClass} value={denominatorMeasure} disabled={!denominatorElement} onChange={(ev) => setDenominatorMeasure(ev.target.value)}>
                  <option value="">Elegir…</option>
                  {measuresOf(denominatorElement).map((m) => (
                    <option key={m} value={m}>
                      {m}
                    </option>
                  ))}
                </select>
              </Field>
            </div>
          )}
        </div>
      )}
      <span className="text-xs text-subtle">
        {byMeasure
          ? "Se revisa con las cantidades finales del metrado, sin desperdicio y con las correcciones del arquitecto."
          : "Las medidas de los elementos van en metros; altura / espesor no tiene unidad."}
      </span>
    </DialogFrame>
  );
}
