import type { Discipline } from "@/lib/classes";

import type { Point } from "./geometry";

export type ReviewStatus = "OK" | "REVIEW" | "DOUBTFUL" | "UNKNOWN";

export type Alternative = { elementClass: string; confidence: number };

export type DetectedElement = {
  id: number;
  viewId: number;
  elementClass: string;
  proposedClass: string;
  confidence: number;
  reviewStatus: ReviewStatus;
  reviewed: boolean;
  warning: string | null;
  handles: string[];
  outline: Point[];
  proposedOutline: Point[];
  baseQuantity: number | null;
  baseUnit: string | null;
  sourceLayer: string | null;
  blockName: string | null;
  alternatives: Alternative[];
  height: number | null;
  thickness: number | null;
  floorLevel: number | null;
  chosenWorkItems: { takeoffRuleId: number; workItemId: number }[];
  elementTypeId: number | null;
  typeProposed: boolean;
  typeReason: string | null;
  missingData: MissingData[];
  unknownGroup: string | null;
};

export type MissingData = "HEIGHT" | "THICKNESS" | "TYPE";

export type ViewRole = "PLAN" | "SECTION" | "ELEVATION" | "DETAIL" | "SCHEDULE_LEGEND" | "OTHER";

export type Sheet = {
  id: number;
  drawingId: number;
  code: string | null;
  name: string | null;
  discipline: Discipline | null;
  outline: Point[];
  views: View[];
};

export type View = {
  id: number;
  title: string | null;
  role: ViewRole;
  discipline: Discipline | null;
  floorLevel: string | null;
  floorLevelTo: string | null;
  scale: string | null;
  outline: Point[];
  sheet: Sheet;
};

export type Drawing = { id: number; fileName: string; sheets: Sheet[] };

export type TakeoffFormula =
  | "PLAN_AREA_X_HEIGHT" | "PLAN_AREA" | "PERIMETER_X_HEIGHT" | "TWO_SIDES_LENGTH_X_HEIGHT" | "LENGTH_X_WIDTH_X_HEIGHT"
  | "BEAM_EXPOSED_SURFACE" | "WALL_AREA" | "WALL_TWO_FACES" | "OPENING_AREA" | "LENGTH" | "COUNT" | "STEEL_BY_RATIO";

export type TakeoffRule = {
  id: number;
  elementTypeId: number;
  elementClass: string;
  measure: string;
  formula: TakeoffFormula;
  unit: string;
  itemGroupCode: string;
  ratio: number | null;
};

export type ElementType = { id: number; code: string; elementClass: string; name: string; isDefault: boolean };

export type TakeoffLine = {
  key: string;
  id: number;
  takeoffRuleId: number;
  measure: string;
  elementClass: string;
  workItemId: number;
  catalogCode: string;
  workItemName: string;
  unit: string;
  quantity: number;
  wasteApplied: number;
  elementIds: number[];
  discipline: Discipline;
  calculatedQuantity: number;
  removed: boolean;
  addedTakeoffLineId: number | null;
  corrected: boolean;
};

export type TakeoffAlert = {
  level: "ERROR" | "WARNING";
  code: string;
  message: string;
  elementId: number | null;
  takeoffRuleId: number | null;
  validationRuleId: number | null;
};

export type HeightSuggestion = {
  viewId: number;
  sheetCode: string;
  viewTitle: string;
  floorLevel: string | null;
  elementClass: string;
  height: number | null;
  thickness: number | null;
  source: string;
};

export type ElementChange = { id: number; previousElementId: number | null; change: "NEW" | "MODIFIED" | "REMOVED"; elementClass: string; sourceLayer: string | null };

export type LineChange = { takeoffRuleId: number; measure: string; elementClass: string; workItemName: string; unit: string; previousQuantity: number; currentQuantity: number; difference: number };

export type Changes = {
  previousDrawingSetId: number | null;
  previousVersion: number | null;
  unchanged: number;
  modified: number;
  added: number;
  removed: number;
  elements: ElementChange[];
  lines: LineChange[];
  partial: boolean;
};

export type PendingLine = {
  takeoffRuleId: number;
  measure: string;
  elementClass: string;
  unit: string;
  itemGroupCode: string;
  quantity: number;
  elementIds: number[];
};

export type Workspace = {
  drawingSetId: number;
  version: number;
  projectId: number;
  projectName: string;
  takeoffId: number | null;
  approved: boolean;
  approvedAt: string | null;
  drawings: Drawing[];
  views: Map<number, View>;
  elements: DetectedElement[];
  elementsById: Map<number, DetectedElement>;
  lines: TakeoffLine[];
  linesOfElement: Map<number, number[]>;
  alerts: TakeoffAlert[];
  alertsOfElement: Map<number, TakeoffAlert[]>;
  pendingLines: PendingLine[];
  rules: Map<number, TakeoffRule>;
  elementTypes: Map<number, ElementType>;
  heights: HeightSuggestion[];
  changes: Changes | null;
  onlyKeptViews: boolean;
  versions: { drawingSetId: number; version: number }[];
};
