export const FLOOR_LEVELS: { code: string; name: string }[] = [
  { code: "S2", name: "Sótano 2" },
  { code: "S1", name: "Sótano 1" },
  { code: "SS", name: "Semisótano" },
  ...Array.from({ length: 10 }, (_, k) => ({ code: String(k + 1), name: `Piso ${k + 1}` })),
  { code: "AZ", name: "Azotea / techo" },
];

const NAMES = new Map(FLOOR_LEVELS.map((f) => [f.code, f.name]));

export function floorLevelName(code: string | null | undefined): string {
  if (!code) return "";
  return NAMES.get(code) ?? code;
}

export function floorRange(from: string | null | undefined, to: string | null | undefined): string[] {
  if (!from) return [];
  const a = FLOOR_LEVELS.findIndex((f) => f.code === from);
  if (a < 0) return [from];
  const b = to ? FLOOR_LEVELS.findIndex((f) => f.code === to) : a;
  return b < a ? [from] : FLOOR_LEVELS.slice(a, b + 1).map((f) => f.code);
}

export function floorRangeName(from: string | null | undefined, to: string | null | undefined): string {
  const floors = floorRange(from, to);
  if (floors.length <= 1) return floorLevelName(from);
  return `${floorLevelName(floors[0])} a ${floorLevelName(floors.at(-1)).replace("Piso ", "").toLowerCase()}`.replace(/^Piso /, "Pisos ");
}
