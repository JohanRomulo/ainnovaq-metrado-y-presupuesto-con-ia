export type Discipline = "STRUCTURES" | "ARCHITECTURE" | "PLUMBING" | "ELECTRICAL";

export type ElementClass = {
  name: string;
  discipline: Discipline | null;
  dark: string;
  light: string;
};

export const ELEMENT_CLASSES = {
  FOOTING: { name: "Zapata", discipline: "STRUCTURES", dark: "#a78bfa", light: "#7c3aed" },
  STRIP_FOUNDATION: { name: "Cimiento corrido", discipline: "STRUCTURES", dark: "#c084fc", light: "#9333ea" },
  FOUNDATION_BEAM: { name: "Viga de cimentación", discipline: "STRUCTURES", dark: "#d8b4fe", light: "#7e22ce" },
  PLINTH: { name: "Sobrecimiento", discipline: "STRUCTURES", dark: "#e9d5ff", light: "#6b21a8" },
  COLUMN: { name: "Columna", discipline: "STRUCTURES", dark: "#60a5fa", light: "#2563eb" },
  SHEAR_WALL: { name: "Placa", discipline: "STRUCTURES", dark: "#818cf8", light: "#4f46e5" },
  BEAM: { name: "Viga", discipline: "STRUCTURES", dark: "#38bdf8", light: "#0284c7" },
  SLAB: { name: "Losa", discipline: "STRUCTURES", dark: "#93c5fd", light: "#1d4ed8" },
  STAIRS: { name: "Escalera", discipline: "STRUCTURES", dark: "#7dd3fc", light: "#0369a1" },
  RETAINING_WALL: { name: "Muro de contención", discipline: "STRUCTURES", dark: "#6366f1", light: "#4338ca" },
  WATER_TANK: { name: "Cisterna o tanque", discipline: "STRUCTURES", dark: "#a5b4fc", light: "#3730a3" },
  WALL: { name: "Muro", discipline: "ARCHITECTURE", dark: "#f59e0b", light: "#d97706" },
  DOOR: { name: "Puerta", discipline: "ARCHITECTURE", dark: "#fb923c", light: "#ea580c" },
  WINDOW: { name: "Ventana", discipline: "ARCHITECTURE", dark: "#fb7185", light: "#e11d48" },
  FLOOR: { name: "Piso", discipline: "ARCHITECTURE", dark: "#a3e635", light: "#65a30d" },
  RAILING: { name: "Baranda", discipline: "ARCHITECTURE", dark: "#fdba74", light: "#c2410c" },
  ROOF_COVER: { name: "Cobertura", discipline: "ARCHITECTURE", dark: "#d6d3d1", light: "#78716c" },
  TOILET: { name: "Inodoro", discipline: "PLUMBING", dark: "#2dd4bf", light: "#0d9488" },
  BIDET: { name: "Bidet", discipline: "PLUMBING", dark: "#99f6e4", light: "#115e59" },
  SINK: { name: "Lavatorio", discipline: "PLUMBING", dark: "#22d3ee", light: "#0891b2" },
  KITCHEN_SINK: { name: "Lavadero", discipline: "PLUMBING", dark: "#a5f3fc", light: "#155e75" },
  SHOWER: { name: "Ducha", discipline: "PLUMBING", dark: "#5eead4", light: "#0f766e" },
  URINAL: { name: "Urinario", discipline: "PLUMBING", dark: "#ccfbf1", light: "#134e4a" },
  FLOOR_DRAIN: { name: "Sumidero", discipline: "PLUMBING", dark: "#34d399", light: "#059669" },
  CLEANOUT_BOX: { name: "Caja de registro", discipline: "PLUMBING", dark: "#6ee7b7", light: "#047857" },
  THREADED_CLEANOUT: { name: "Registro roscado", discipline: "PLUMBING", dark: "#a7f3d0", light: "#065f46" },
  VALVE: { name: "Válvula", discipline: "PLUMBING", dark: "#86efac", light: "#166534" },
  WATER_HEATER: { name: "Terma", discipline: "PLUMBING", dark: "#fca5a5", light: "#b91c1c" },
  COLD_WATER_PIPE: { name: "Tubería de agua fría", discipline: "PLUMBING", dark: "#67e8f9", light: "#0e7490" },
  HOT_WATER_PIPE: { name: "Tubería de agua caliente", discipline: "PLUMBING", dark: "#f87171", light: "#dc2626" },
  DRAIN_PIPE: { name: "Tubería de desagüe", discipline: "PLUMBING", dark: "#4ade80", light: "#15803d" },
  VENT_PIPE: { name: "Salida de ventilación", discipline: "PLUMBING", dark: "#bbf7d0", light: "#14532d" },
  OUTLET: { name: "Tomacorriente", discipline: "ELECTRICAL", dark: "#facc15", light: "#ca8a04" },
  SWITCH: { name: "Interruptor", discipline: "ELECTRICAL", dark: "#fde047", light: "#a16207" },
  LIGHT_POINT: { name: "Salida de luz", discipline: "ELECTRICAL", dark: "#fef08a", light: "#854d0e" },
  PANEL_BOARD: { name: "Tablero", discipline: "ELECTRICAL", dark: "#f472b6", light: "#db2777" },
  ELECTRICAL_CONDUIT: { name: "Canalización", discipline: "ELECTRICAL", dark: "#e879f9", light: "#c026d3" },
  SPECIAL_OUTLET: { name: "Salida especial", discipline: "ELECTRICAL", dark: "#fbbf24", light: "#b45309" },
  COMMUNICATIONS: { name: "Comunicaciones", discipline: "ELECTRICAL", dark: "#f0abfc", light: "#a21caf" },
  DOORBELL: { name: "Timbre", discipline: "ELECTRICAL", dark: "#fef9c3", light: "#713f12" },
  GROUNDING: { name: "Pozo a tierra", discipline: "ELECTRICAL", dark: "#d9f99d", light: "#4d7c0f" },
  GAS_POINT: { name: "Punto de gas", discipline: "ELECTRICAL", dark: "#fda4af", light: "#be123c" },
  GAS_PIPE: { name: "Tubería de gas", discipline: "ELECTRICAL", dark: "#f9a8d4", light: "#9d174d" },
  OTHER: { name: "No se metra", discipline: null, dark: "#71717a", light: "#a1a1aa" },
} satisfies Record<string, ElementClass>;

export type ElementClassCode = keyof typeof ELEMENT_CLASSES;

export const DISCIPLINES: Record<Discipline, string> = {
  STRUCTURES: "Estructuras",
  ARCHITECTURE: "Arquitectura",
  PLUMBING: "Instalaciones sanitarias",
  ELECTRICAL: "Instalaciones eléctricas y de gas",
};

export const DISCIPLINE_ORDER: Discipline[] = ["STRUCTURES", "ARCHITECTURE", "PLUMBING", "ELECTRICAL"];

export const UNKNOWN_CLASS: ElementClass = { name: "No reconocido", discipline: null, dark: "#c084fc", light: "#9333ea" };

function classOf(code: string): ElementClass {
  if (code === "UNKNOWN") return UNKNOWN_CLASS;
  return (ELEMENT_CLASSES as Record<string, ElementClass>)[code] ?? ELEMENT_CLASSES.OTHER;
}

export function className(code: string): string {
  if (code === "UNKNOWN") return UNKNOWN_CLASS.name;
  return (ELEMENT_CLASSES as Record<string, ElementClass>)[code]?.name ?? code;
}

export function classColor(code: string, theme: "dark" | "light"): string {
  const elementClass = classOf(code);
  return theme === "light" ? elementClass.light : elementClass.dark;
}

export const CLASS_CHOICES: string[] = [
  "OTHER",
  ...Object.keys(ELEMENT_CLASSES)
    .filter((code) => code !== "OTHER")
    .sort((a, b) => className(a).localeCompare(className(b), "es")),
];
