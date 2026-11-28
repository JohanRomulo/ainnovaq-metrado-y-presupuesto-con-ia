import { chromium } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), "..", "..");
const pass = process.env.ADMIN_PASSWORD;
const EMAIL = process.env.ADMIN_EMAIL ?? "admin@ainnovaq.local";
const DXF = path.join(root, "ai-service", "tests", "data", "plano_prueba.dxf");
const BASE = process.env.BASE_URL ?? "http://localhost:3000";
const [out, zoomArg = "1"] = process.argv.slice(2);
const zoom = Number(zoomArg);
fs.mkdirSync(out, { recursive: true });
let n = 0;
const fail = (msg) => {
  console.log(`FAIL: ${msg}`);
  process.exitCode = 1;
};

(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: Math.round(1600 / zoom), height: Math.round(1000 / zoom) }, deviceScaleFactor: zoom });
  const page = await ctx.newPage();
  page.on("console", (m) => m.type() === "error" && console.log("  console:", m.text().slice(0, 160)));
  page.on("pageerror", (e) => fail(`page error: ${e.message.slice(0, 160)}`));
  const shot = (name) => page.screenshot({ path: `${out}/${String(++n).padStart(2, "0")}_${name}.png` });
  const step = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);
  const lastToast = async () => (await page.locator("[data-sonner-toast]").last().innerText().catch(() => "-")).replace(/\s+/g, " ");
  const dialog = page.locator("[data-correction-panel]");
  const canvas = page.locator("svg.takeoff-canvas");
  const touchHighlighted = async (i = 0) => {
    await canvas.locator(".el.highlighted").nth(i).click({ force: true });
    await page.waitForTimeout(400);
  };
  const sheetTab = () => page.getByRole("tab", { name: /Planilla de metrado/ }).click();
  const lineRow = (code) => page.locator("tbody tr", { hasText: code }).first();
  const quantity = async (code) => {
    const text = (await lineRow(code).locator("td b").first().innerText().catch(() => "")).replace(/\s/g, "");
    return Number(text.replace(/,/g, ""));
  };
  const menu = async (code, item) => {
    await lineRow(code).getByRole("button", { name: /^Corregir / }).click();
    await page.getByRole("menuitem", { name: item }).click();
    await dialog.waitFor();
  };
  const seeEffectAndSave = async (saveName = "Guardar") => {
    await dialog.locator("[data-preview]").waitFor({ timeout: 30000 }).catch(async (e) => {
      await shot("no_preview");
      console.log(`  panel: ${(await dialog.innerText().catch(() => "-")).replace(/\s+/g, " ").slice(0, 400)}`);
      throw e;
    });
    await page.waitForTimeout(300);
    await shot("preview");
    if (await dialog.getByRole("button", { name: saveName }).isDisabled()) fail(`«${saveName}» should be enabled once the effect is seen`);
    await dialog.getByRole("button", { name: saveName }).click();
    await dialog.waitFor({ state: "hidden", timeout: 20000 });
    await page.waitForTimeout(2500);
  };

  step("login");
  await page.goto(`${BASE}/login`, { waitUntil: "networkidle" });
  await page.fill("#email", EMAIL);
  await page.fill("#password", pass);
  await page.press("#password", "Enter");
  await page.waitForURL((u) => !u.pathname.startsWith("/login"));

  step("project with plano_prueba.dxf");
  await page.goto(`${BASE}/proyectos?nuevo=1`, { waitUntil: "networkidle" });
  const dlg = page.getByRole("dialog");
  await dlg.locator("input").first().fill("Prueba de correcciones");
  await dlg.locator("select").first().selectOption({ index: 1 });
  await dlg.getByRole("button", { name: "Crear y cargar planos" }).click();
  await page.waitForURL(/\/proyectos\/\d+\/cargar/);
  await page.waitForLoadState("networkidle");
  await page.setInputFiles('input[type="file"]', DXF);
  await page.waitForTimeout(1500);
  await page.getByRole("button", { name: "Subir y seguir" }).click();
  const next = page.getByRole("button", { name: /^(Siguiente|Seguir igual)$/ });
  await next.waitFor({ timeout: 120000 });
  await page.waitForTimeout(1500);
  await next.click();
  await page.waitForTimeout(1500);
  if (await page.getByRole("button", { name: "Seguir igual" }).isVisible().catch(() => false)) await page.getByRole("button", { name: "Seguir igual" }).click();
  const process_ = page.getByRole("button", { name: "Confirmar y procesar" });
  await process_.waitFor({ timeout: 60000 });
  await page.waitForTimeout(1500);
  await process_.click();
  await page.waitForTimeout(800);
  if (await page.getByRole("button", { name: "Procesar igual" }).isVisible().catch(() => false)) await page.getByRole("button", { name: "Procesar igual" }).click();
  step("processing");
  const open = page.getByRole("button", { name: "Abrir el espacio de metrado" }).or(page.getByRole("link", { name: "Abrir el espacio de metrado" })).first();
  await open.waitFor({ timeout: 900000 });
  await open.click();
  await page.waitForURL(/\/juegos\/\d+\/metrado/);
  await page.waitForLoadState("networkidle");
  await page.waitForTimeout(3000);
  step(`  ${page.url()}`);

  step("complete the missing data: 2.60 to every group");
  await page.getByRole("tab", { name: /Datos faltantes/ }).click();
  await page.waitForTimeout(800);
  step("  what is typed stays after going to another tab, and a row focuses its elements");
  {
    const putRow = () => page.locator("tr.row", { has: page.getByRole("button", { name: /^Poner a (los )?\d+/ }) }).first();
    await putRow().locator("input").fill("3,15");
    await putRow().locator("td").first().click();
    await page.waitForTimeout(600);
    const stepped = await canvas.locator(".el.unfocused").count();
    step(`  focus: ${await canvas.locator(".el.selected").count()} selected, ${stepped} stepped back`);
    if (!(await page.getByText(/falta (altura|peralte|alto|espesor)/).first().isVisible().catch(() => false))) fail("a row should focus its elements on the plan");
    await shot("missing_focus");
    await sheetTab();
    await page.waitForTimeout(400);
    await page.getByRole("tab", { name: /Datos faltantes/ }).click();
    await page.waitForTimeout(400);
    const kept = await putRow().locator("input").inputValue();
    if (kept !== "3,15") fail(`the value typed should survive the tab change (got «${kept}»)`);
    await page.keyboard.press("Escape");
  }
  for (let i = 0; i < 15; i++) {
    const row = page.locator("tr.row", { has: page.getByRole("button", { name: /^Poner a (los )?\d+/ }) }).first();
    if (!(await row.isVisible().catch(() => false))) break;
    await row.locator("input").fill("2,60");
    await row.getByRole("button", { name: /^Poner a (los )?\d+/ }).click();
    await page.waitForTimeout(3000);
  }

  await sheetTab();
  await page.waitForTimeout(1000);
  await shot("sheet");
  const codes = await page.locator("tbody tr td.font-mono, tbody tr td:first-child").allInnerTexts();
  const has = (code) => codes.some((c) => c.includes(code));
  const CONCRETE = has("OE.2.3.7.36") ? "OE.2.3.7.36" : null;
  const FORMWORK = has("OE.2.3.7.81") ? "OE.2.3.7.81" : null;
  const PLASTER = has("OE.3.2.5.11") ? "OE.3.2.5.11" : null;
  step(`  column lines: concrete ${CONCRETE}, formwork ${FORMWORK}, plaster ${PLASTER}`);
  if (!CONCRETE || !FORMWORK) fail("the drawing should give the concrete and the formwork of the columns");

  if (CONCRETE) {
    step("support row on the column concrete, seen before saving");
    const before = await quantity(CONCRETE);
    await menu(CONCRETE, "Corregir cantidad");
    await dialog.getByRole("listitem").filter({ hasText: "Hay algo que no está en el plano" }).click();
    if (!(await dialog.getByRole("button", { name: "Guardar" }).isDisabled())) fail("saving should wait for the effect");
    await dialog.getByPlaceholder("Losa del patio").fill("Columna del patio");
    for (const [label, v] of [["Largo (m)", "0,25"], ["Ancho (m)", "0,25"], ["Alto (m)", "2,6"]]) await dialog.locator("label", { hasText: label }).locator("input").fill(v);
    await seeEffectAndSave();
    step(`  ${await lastToast()}`);
    const after = await quantity(CONCRETE);
    step(`  concrete ${before} → ${after}`);
    if (!(after > before)) fail("the support row should add to the line");
    if (!(await lineRow(CONCRETE).innerText()).includes("→")) fail("the line should show calculated → final");
    await shot("support_row");

    step("Ctrl+Z takes the row back");
    await page.locator("body").click({ position: { x: 5, y: 5 } }).catch(() => {});
    await page.keyboard.press("Escape");
    await page.keyboard.press("Control+z");
    await page.waitForTimeout(3500);
    step(`  ${await lastToast()}`);
    const undone = await quantity(CONCRETE);
    step(`  concrete ${after} → ${undone}`);
    if (Math.abs(undone - before) > 1e-6) fail("undo should give back the quantity before the row");
  }

  if (FORMWORK) {
    step("remove the column formwork: a strong check is broken");
    await menu(FORMWORK, "Quitar partida");
    await dialog.locator("[data-preview]").waitFor({ timeout: 20000 });
    const effect = await dialog.locator("[data-preview]").innerText();
    if (!/Columnas con concreto llevan encofrado/.test(effect)) fail("removing the formwork should warn the check");
    if (!/impiden aprobar/.test(effect)) fail("the preview should say it stops the approval");
    await shot("remove_preview");
    await dialog.getByRole("button", { name: "Guardar" }).click();
    await dialog.waitFor({ state: "hidden", timeout: 20000 });
    await page.waitForTimeout(2500);
    if (!(await lineRow(FORMWORK).innerText()).includes("Quitada")) fail("the line should stay, struck and at 0");
    await shot("removed");

    step("restore it");
    await menu(FORMWORK, "Restaurar partida");
    await dialog.getByRole("button", { name: "Restaurar" }).click();
    await dialog.locator("[data-preview]").waitFor({ timeout: 20000 });
    await dialog.getByRole("button", { name: "Guardar" }).click();
    await dialog.waitFor({ state: "hidden", timeout: 20000 });
    await page.waitForTimeout(2500);
    if ((await lineRow(FORMWORK).innerText()).includes("Quitada")) fail("the line should be paid again");
  }

  if (FORMWORK) {
    step("take one column out of the formwork, touching it on the plan");
    const before = await quantity(FORMWORK);
    await menu(FORMWORK, "Corregir cantidad");
    await dialog.getByRole("listitem").filter({ hasText: "Sobra un elemento" }).click();
    await touchHighlighted(0);
    const chosen = await dialog.getByText(/\d+ de \d+ elegidos/).innerText();
    step(`  ${chosen}`);
    if (!/^1 de/.test(chosen)) fail("touching an element of the line on the plan should choose it");
    await seeEffectAndSave();
    const after = await quantity(FORMWORK);
    step(`  formwork ${before} → ${after}`);
    if (!(after < before)) fail("taking a column out should reduce the formwork");
    await page.keyboard.press("Control+z");
    await page.waitForTimeout(3500);
  }

  if (PLASTER) {
    step("exposed sides of one column, touched on the plan and proposed by the system");
    const before = await quantity(PLASTER);
    await menu(PLASTER, "Corregir cantidad");
    await dialog.getByRole("listitem").filter({ hasText: "Solo una parte lleva la partida" }).click();
    await touchHighlighted(0);
    if (!(await canvas.locator("line.side-pick").count())) fail("the sides of the touched column should be drawn on the plan");
    await dialog.getByRole("button", { name: /Proponer/ }).click();
    await page.waitForTimeout(300);
    const boxes = dialog.locator("label", { hasText: /^Lado \d/ }).locator("input[type=checkbox]");
    const total = await boxes.count();
    let on = 0;
    for (let i = 0; i < total; i++) if (await boxes.nth(i).isChecked()) on++;
    step(`  proposed ${on} of ${total} sides`);
    if (on === total || on === 0) await canvas.locator("line.side-pick").first().click({ force: true });
    await page.waitForTimeout(300);
    await shot("sides_on_plan");
    await seeEffectAndSave();
    const after = await quantity(PLASTER);
    step(`  plaster ${before} → ${after}`);
    if (!(after < before)) fail("the exposed sides should reduce the plaster");
  }

  if (CONCRETE) {
    step("change the work item of a line, from its own group");
    await menu(CONCRETE, "Cambiar partida");
    await page.waitForTimeout(1500);
    const options = dialog.locator(".overflow-auto button");
    if ((await options.count()) === 0) {
      await dialog.getByPlaceholder(/Buscar en todo el catálogo/).fill("concreto");
      await page.waitForTimeout(800);
    }
    step(`  ${await options.count()} work items to change to`);
    await shot("change_work_item");
    if (await options.first().isVisible().catch(() => false)) {
      await options.first().click();
      await dialog.getByRole("button", { name: /^Aplicar a \d+/ }).click();
      await page.waitForTimeout(3000);
      step(`  ${await lastToast()}`);
      if (!/La fila ahora es/.test(await lastToast())) fail("the line should take the new work item");
      await page.keyboard.press("Control+z");
      await page.waitForTimeout(3500);
    } else fail("there should be some work item in m3 to change to");
  }

  step("add a work item on the selected columns");
  if (CONCRETE) {
    await lineRow(CONCRETE).click();
    await page.waitForTimeout(800);
    await page.getByRole("button", { name: /^Seleccionar sus \d+ elementos/ }).click();
    await page.waitForTimeout(500);
  }
  await page.getByRole("button", { name: /Agregar partida/ }).first().click();
  await dialog.waitFor();
  await dialog.getByPlaceholder(/Código o nombre/).fill("pintura");
  await page.waitForTimeout(800);
  const firstItem = dialog.locator("button", { hasText: /m2/i }).first();
  if (await firstItem.isVisible().catch(() => false)) {
    await firstItem.click();
    await dialog.locator("select").selectOption({ index: 1 });
    const selectedCount = await dialog.getByText(/^\d+ elegidos/).innerText();
    step(`  ${selectedCount}`);
    if (/^0 /.test(selectedCount)) fail("the columns selected on the plan should be offered");
    await seeEffectAndSave("Agregar");
    step(`  ${await lastToast()}`);
    if (!/Partida agregada/.test(await lastToast())) fail("the work item should be added");
  } else fail("the catalog should have a painting work item in m2");
  await shot("added_line");

  step("color the plan by the exposed sides");
  await page.getByRole("button", { name: "Lados expuestos", exact: true }).click();
  await page.waitForTimeout(1200);
  if (!(await page.getByText("Solo una parte (lados, caras)").isVisible().catch(() => false))) fail("the legend of the sides should show");
  await shot("plan_sides");

  await browser.close();
  console.log(process.exitCode ? "done with failures" : "done");
})();
