"use client";

import { useTheme } from "next-themes";

import { className, classColor, DISCIPLINE_ORDER, DISCIPLINES, ELEMENT_CLASSES, type ElementClass } from "@/lib/classes";

import { selectClass } from "./form";

export function ClassLabel({ code }: { code: string }) {
  const { resolvedTheme } = useTheme();
  return (
    <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
      <i className="size-2 shrink-0 rounded-full" style={{ background: classColor(code, resolvedTheme === "light" ? "light" : "dark") }} />
      {className(code)}
    </span>
  );
}

const byDiscipline = DISCIPLINE_ORDER.map((d) => ({
  discipline: d,
  classes: Object.entries(ELEMENT_CLASSES as Record<string, ElementClass>).filter(([, c]) => c.discipline === d),
}));

export function ClassSelect({ value, onChange, empty, withOther, className: extra }: { value: string; onChange: (code: string) => void; empty?: string; withOther?: boolean; className?: string }) {
  return (
    <select className={`${selectClass} ${extra ?? ""}`} value={value} onChange={(ev) => onChange(ev.target.value)}>
      {empty != null && <option value="">{empty}</option>}
      {byDiscipline.map(({ discipline, classes }) => (
        <optgroup key={discipline} label={DISCIPLINES[discipline]}>
          {classes.map(([code, c]) => (
            <option key={code} value={code}>
              {c.name}
            </option>
          ))}
        </optgroup>
      ))}
      {withOther && <option value="OTHER">{ELEMENT_CLASSES.OTHER.name}</option>}
    </select>
  );
}
