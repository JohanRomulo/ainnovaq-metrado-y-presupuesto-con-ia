"use client";

import { Printer, SunMoon, Waves } from "lucide-react";
import { useEffect } from "react";
import { create } from "zustand";

import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

import type { ParsedDrawing } from "./drawing";

export type DrawingMode = "muted" | "color" | "print";

export const DRAWING_MODES: { mode: DrawingMode; icon: typeof Waves; name: string; title: string }[] = [
  { mode: "muted", icon: Waves, name: "Gris", title: "Plano en gris: los colores quedan para las marcas del sistema" },
  { mode: "color", icon: SunMoon, name: "AutoCAD", title: "Colores de AutoCAD sobre su fondo oscuro, para comprobar el plano" },
  { mode: "print", icon: Printer, name: "Impresión", title: "Como se imprime: fondo blanco y líneas negras con sus grosores" },
];

export const AUTOCAD_BACKGROUND = "#212830";

const STYLES: Record<DrawingMode, React.CSSProperties> = {
  muted: {
    "--dw-stroke": "var(--dw-muted-line)",
    "--dw-text": "var(--dw-muted-text)",
    "--dw-fill": "var(--dw-muted-fill)",
    background: "var(--canvas)",
  } as React.CSSProperties,
  color: { "--dw-stroke": "initial", "--dw-text": "initial", "--dw-fill": "initial", background: AUTOCAD_BACKGROUND } as React.CSSProperties,
  print: { "--dw-stroke": "#000", "--dw-text": "#000", "--dw-fill": "rgba(0, 0, 0, 0.28)", background: "#ffffff" } as React.CSSProperties,
};

export const drawingStyle = (mode: DrawingMode): React.CSSProperties => STYLES[mode];

export const markTheme = (mode: DrawingMode, appTheme: "light" | "dark"): "light" | "dark" =>
  mode === "print" ? "light" : mode === "color" ? "dark" : appTheme;

const KEY = "ainnovaq.drawing-mode";

type ModeState = { mode: DrawingMode; loaded: boolean; setMode: (mode: DrawingMode) => void };

const useModeStore = create<ModeState>((set) => ({
  mode: "muted",
  loaded: false,
  setMode: (mode) => {
    try {
      localStorage.setItem(KEY, mode);
    } catch {
    }
    set({ mode });
  },
}));

export function useDrawingMode() {
  const state = useModeStore();
  useEffect(() => {
    if (useModeStore.getState().loaded) return;
    let stored: string | null = null;
    try {
      stored = localStorage.getItem(KEY);
    } catch {
      stored = null;
    }
    useModeStore.setState({ loaded: true, ...(DRAWING_MODES.some((m) => m.mode === stored) ? { mode: stored as DrawingMode } : {}) });
  }, []);
  return state;
}

export function DrawingModeSwitch() {
  const { mode, setMode } = useDrawingMode();
  return (
    <div className="flex flex-col gap-1" role="group" aria-label="Cómo se ve el plano">
      <span className="pt-0.5 text-center text-[9.5px] font-semibold tracking-[.06em] text-subtle uppercase" title="Cómo se ve el plano: no cambia nada">
        Plano
      </span>
      {DRAWING_MODES.map(({ mode: m, icon: Icon, name, title }) => (
        <Button
          key={m}
          variant="ghost"
          size="icon"
          title={`${name}: ${title}`}
          aria-label={name}
          aria-pressed={mode === m}
          onClick={() => setMode(m)}
          className={cn(mode === m && "border-border-strong bg-elevated")}
        >
          <Icon />
        </Button>
      ))}
    </div>
  );
}

export function DrawingDefs({ id, drawing }: { id: string; drawing: ParsedDrawing | undefined }) {
  if (!drawing) return null;
  return (
    <svg width="0" height="0" className="absolute" aria-hidden="true">
      <defs>
        <g id={id} transform="scale(1,-1)" fill="none" dangerouslySetInnerHTML={{ __html: drawing.markup }} />
      </defs>
    </svg>
  );
}

export const drawingDefsId = (drawingId: number) => `drawing-${drawingId}`;
