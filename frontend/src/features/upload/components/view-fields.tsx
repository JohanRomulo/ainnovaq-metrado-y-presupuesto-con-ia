"use client";

import { DISCIPLINES } from "@/lib/classes";
import { FLOOR_LEVELS, floorLevelName, floorRange } from "@/lib/floors";

import { VIEW_ROLES } from "../../takeoff/labels";
import type {
  Discipline,
  FloorRead,
  SheetDetails,
  ViewDetails,
  ViewRole,
} from "../data";

export function RoleSelect({
  view,
  className,
  onChange,
}: {
  view: ViewDetails;
  className: string;
  onChange: (role: ViewRole) => void;
}) {
  return (
    <select
      className={className}
      value={view.role ?? "OTHER"}
      aria-label="Rol de la vista"
      onChange={(ev) => onChange(ev.target.value as ViewRole)}
    >
      {Object.entries(VIEW_ROLES).map(([k, v]) => (
        <option key={k} value={k}>
          {v}
        </option>
      ))}
    </select>
  );
}

const SHORT: Record<Discipline, string> = {
  ARCHITECTURE: "Arquitectura",
  STRUCTURES: "Estructuras",
  PLUMBING: "Sanitarias",
  ELECTRICAL: "Eléctricas y gas",
};

export function DisciplineSelect({
  view,
  sheetDiscipline,
  className,
  onChange,
}: {
  view: ViewDetails;
  sheetDiscipline: Discipline | null | undefined;
  className: string;
  onChange: (discipline: Discipline | null) => void;
}) {
  return (
    <select
      className={className}
      value={view.discipline ?? ""}
      aria-label="Especialidad de la vista"
      title="Solo se metran en la vista las clases de su especialidad cuando el juego trae láminas de las otras"
      onChange={(ev) =>
        onChange((ev.target.value || null) as Discipline | null)
      }
    >
      <option
        value=""
        title={sheetDiscipline ? DISCIPLINES[sheetDiscipline] : undefined}
      >
        {sheetDiscipline
          ? `${SHORT[sheetDiscipline]} (lámina)`
          : "Como la lámina"}
      </option>
      {(Object.keys(SHORT) as Discipline[])
        .filter((k) => k !== sheetDiscipline)
        .map((k) => (
          <option key={k} value={k} title={DISCIPLINES[k]}>
            {SHORT[k]}
          </option>
        ))}
    </select>
  );
}

export const measuredHint = (view: ViewDetails) =>
  view.role === "PLAN"
    ? "Se metra: es una planta."
    : "Solo se lee: de aquí salen alturas, no cantidades.";

export type InstallationSystem =
  "WATER" | "DRAINAGE" | "LIGHTING" | "OUTLETS" | "COMMUNICATIONS" | "GAS";

const SYSTEMS: {
  code: InstallationSystem;
  name: string;
  discipline: "PLUMBING" | "ELECTRICAL";
  measures: string;
}[] = [
  {
    code: "WATER",
    name: "Agua",
    discipline: "PLUMBING",
    measures:
      "aparatos sanitarios, salidas y tuberías de agua, válvulas, terma",
  },
  {
    code: "DRAINAGE",
    name: "Desagüe",
    discipline: "PLUMBING",
    measures:
      "salidas y tuberías de desagüe y ventilación, sumideros, registros",
  },
  {
    code: "LIGHTING",
    name: "Alumbrado",
    discipline: "ELECTRICAL",
    measures: "salidas de luz, interruptores, tablero",
  },
  {
    code: "OUTLETS",
    name: "Tomacorrientes",
    discipline: "ELECTRICAL",
    measures: "tomacorrientes y salidas de fuerza",
  },
  {
    code: "COMMUNICATIONS",
    name: "Comunicaciones",
    discipline: "ELECTRICAL",
    measures: "teléfono, cable, intercomunicador, timbre",
  },
  {
    code: "GAS",
    name: "Gas",
    discipline: "ELECTRICAL",
    measures: "puntos y tuberías de gas",
  },
];

export function FloorField({
  view,
  read,
  className,
  onChange,
}: {
  view: ViewDetails;
  read: FloorRead[];
  className: string;
  onChange: (patch: {
    floorLevel?: string;
    floorLevelTo?: string;
    system?: InstallationSystem | null;
  }) => void;
}) {
  if (view.role === "PLAN") {
    const installations =
      view.effectiveDiscipline === "PLUMBING" ||
      view.effectiveDiscipline === "ELECTRICAL";
    const from = FLOOR_LEVELS.findIndex((f) => f.code === view.floorLevel);
    const above = from < 0 ? [] : FLOOR_LEVELS.slice(from + 1);
    const row =
      "grid grid-cols-[52px_minmax(0,1fr)] items-center gap-1.5 text-[11.5px] text-subtle";
    const systems = SYSTEMS.filter(
      (s) => s.discipline === view.effectiveDiscipline,
    );
    return (
      <span className="grid min-w-0 gap-1">
        <label className={row}>
          {above.length > 0 ? "Desde" : "Piso"}
          <select
            className={className}
            value={view.floorLevel ?? ""}
            aria-label="Piso de la planta"
            title={
              view.floorLevelTo
                ? "Primer piso de la planta típica"
                : "Piso de la planta"
            }
            onChange={(ev) =>
              onChange({ floorLevel: ev.target.value, floorLevelTo: "" })
            }
          >
            <option value="">Sin piso</option>
            {FLOOR_LEVELS.map((f) => (
              <option key={f.code} value={f.code}>
                {f.name}
              </option>
            ))}
            {view.floorLevel && from < 0 && (
              <option value={view.floorLevel}>
                {view.floorLevel} (elegir de la lista)
              </option>
            )}
          </select>
        </label>
        {above.length > 0 && (
          <label className={row}>
            Hasta
            <select
              className={className}
              value={view.floorLevelTo ?? ""}
              aria-label="Hasta el piso"
              title="Planta típica: el mismo plano vale para todos los pisos hasta este, y se metra una vez por piso"
              onChange={(ev) => onChange({ floorLevelTo: ev.target.value })}
            >
              <option value="">Solo ese piso</option>
              {above.map((f) => (
                <option key={f.code} value={f.code}>
                  {f.name}
                </option>
              ))}
            </select>
          </label>
        )}
        {installations && (
          <label className={row}>
            Sistema
            <select
              className={className}
              value={view.system ?? ""}
              aria-label="Sistema de la planta"
              title={[
                "Si el piso tiene una sola planta de esta especialidad, o no sabes, deja «Todos».",
                "Elige uno solo si el piso tiene una planta por sistema: cada una mide lo suyo y nada se cuenta dos veces.",
                ...systems.map((s) => `${s.name}: ${s.measures}`),
              ].join("\n")}
              onChange={(ev) =>
                onChange({
                  system: (ev.target.value ||
                    null) as InstallationSystem | null,
                })
              }
            >
              <option value="">Todos (si no sabes)</option>
              {systems.map((s) => (
                <option key={s.code} value={s.code}>
                  {s.name}
                </option>
              ))}
            </select>
          </label>
        )}
      </span>
    );
  }
  if (view.role === "SECTION" && read.length) {
    const title = read
      .map(
        (f) =>
          `${floorLevelName(f.floorLevel)}: ${f.evidence} → ${Number(f.height).toFixed(2)} m`,
      )
      .join("\n");
    return (
      <span
        className="flex h-7 items-center truncate text-[12px] text-subtle"
        title={`Pisos que leyó este corte:\n${title}`}
      >
        Lee{" "}
        {read
          .map((f) => floorLevelName(f.floorLevel).replace("Piso ", ""))
          .join(", ")}
      </span>
    );
  }
  return (
    <span
      className="flex h-7 items-center text-[12px] text-subtle"
      title="Solo las plantas llevan piso"
    >
      —
    </span>
  );
}

export function planWarnings(
  sheets: SheetDetails[],
  read: FloorRead[],
): string[] {
  const plans = sheets.flatMap((s) =>
    (s.views ?? [])
      .filter((v) => v.role === "PLAN")
      .map((v) => ({
        v,
        discipline: v.effectiveDiscipline ?? s.discipline ?? null,
        sheet: s,
      })),
  );
  const out: string[] = [];
  if (!plans.length) {
    out.push(
      "No hay ninguna vista con rol «Planta»: no se metrará nada. Revisa el rol de las vistas.",
    );
    return out;
  }
  const name = (d: string | null) =>
    d ? (DISCIPLINES[d as Discipline] ?? d).toLowerCase() : "sin especialidad";
  const label = (p: (typeof plans)[number]) =>
    p.v.title || `una planta de la lámina ${p.sheet.code ?? "sin código"}`;
  const byDiscipline = new Map<string | null, typeof plans>();
  for (const p of plans)
    byDiscipline.set(p.discipline, [
      ...(byDiscipline.get(p.discipline) ?? []),
      p,
    ]);
  for (const [discipline, list] of byDiscipline) {
    const byFloor = new Map<string, typeof plans>();
    for (const p of list)
      for (const f of floorRange(p.v.floorLevel, p.v.floorLevelTo))
        byFloor.set(f, [...(byFloor.get(f) ?? []), p]);
    for (const [floor, same] of byFloor)
      if (same.length > 1)
        out.push(
          `${same.length} plantas de ${name(discipline)} tienen el mismo piso (${floorLevelName(floor)}): ${same.map(label).join(", ")}. Si son partes del mismo piso está bien; si no, corrige el piso.`,
        );
    const without = list.filter((p) => !p.v.floorLevel);
    if (list.length > 1 && without.length)
      out.push(
        `Hay ${list.length} plantas de ${name(discipline)} y ${without.length === 1 ? "una no tiene" : `${without.length} no tienen`} piso (${without.map(label).join(", ")}): elige su piso para que reciba sus alturas.`,
      );
  }
  const floorsRead = new Set(read.map((f) => f.floorLevel));
  if (floorsRead.size) {
    const unmatched = plans.filter(
      (p) =>
        p.v.floorLevel &&
        !floorsRead.has(p.v.floorLevel) &&
        p.v.floorLevel !== "AZ",
    );
    if (unmatched.length)
      out.push(
        `Los cortes leyeron ${[...floorsRead].map((f) => floorLevelName(f)).join(", ")}; ${unmatched.map((p) => `${label(p)} (${floorLevelName(p.v.floorLevel)})`).join(", ")} no ${unmatched.length === 1 ? "recibirá" : "recibirán"} alturas sugeridas de los cortes.`,
      );
  }
  return out;
}
