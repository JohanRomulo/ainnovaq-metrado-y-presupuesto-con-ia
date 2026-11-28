export type BudgetOrigin = "TAKEOFF" | "SUGGESTED" | "MANUAL";

export type Specialty = "PRELIMINARY" | "STRUCTURES" | "ARCHITECTURE" | "PLUMBING" | "ELECTRICAL";

export type BudgetItem = {
  id: number;
  number: string;
  workItemId: number;
  catalogCode: string;
  name: string;
  unit: string;
  quantity: number;
  unitCost: number;
  subtotal: number;
  origin: BudgetOrigin;
  takeoffItemIds: number[];
  suggestionRuleId: number | null;
};

export type BudgetChapter = {
  id: number;
  number: string;
  code: string | null;
  name: string;
  level: number;
  sortOrder: number;
  subtotal: number;
  items: BudgetItem[];
  chapters: BudgetChapter[];
};

export type BudgetExclusion = {
  id: number;
  takeoffItemId: number | null;
  suggestionRuleId: number | null;
  description: string;
  reason: string;
  excludedAt: string | null;
};

export type PendingSuggestion = {
  suggestionRuleId: number;
  description: string;
  chapterCode: string;
  unit: string;
  quantity: number;
  reason: "NOT_IN_CATALOG" | "WITHOUT_UNIT_COST";
};

export type BudgetAlert = { level: "ERROR" | "WARNING"; code: string; message: string };

export type Budget = {
  id: number;
  takeoffId: number;
  version: number;
  generatedAt: string | null;
  overheadPercentage: number;
  profitPercentage: number;
  vatPercentage: number;
  minProfitPercentage: number;
  directCost: number;
  overheadAmount: number;
  profitAmount: number;
  subtotal: number;
  vatAmount: number;
  total: number;
  withinMargin: boolean;
  chapters: BudgetChapter[];
  exclusions: BudgetExclusion[];
  pendingSuggestions: PendingSuggestion[];
  alerts: BudgetAlert[];
};

export type SourceLine = {
  id: number;
  measure: string;
  elementClass: string;
  workItemName: string;
  unit: string;
  quantity: number;
  wasteApplied: number;
  elementIds: number[];
};

export type BudgetIndex = {
  items: Map<number, BudgetItem>;
  chapters: Map<number, BudgetChapter>;
  chapterOfItem: Map<number, BudgetChapter>;
  parentOf: Map<number, BudgetChapter>;
};

export type BudgetContext = {
  projectId: number;
  projectName: string;
  delivered: boolean;
  drawingSetId: number;
  drawingSetVersion: number;
  lines: Map<number, SourceLine>;
};
