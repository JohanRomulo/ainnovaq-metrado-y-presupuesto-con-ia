import { chromium } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";

const pass = process.env.ADMIN_PASSWORD;
const EMAIL = process.env.ADMIN_EMAIL ?? "admin@ainnovaq.local";
const BASE = process.env.BASE_URL ?? "http://localhost:3000";
const [out, dxf, zoomArg = "1"] = process.argv.slice(2);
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
  const shot = (name) => page.screenshot({ path: `${out}/${String(++n).padStart(2, "0")}_${name}.png` });
  const step = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);
  const sheetBoxes = () => page.getByRole("checkbox", { name: /^Marcar la lámina/ });
  const viewBoxes = () => page.getByRole("checkbox", { name: /^Marcar la vista/ });
  const bar = () => page.locator("div.sticky").filter({ hasText: "Quitar seleccionadas" });

  step("login");
  await page.goto(`${BASE}/login`, { waitUntil: "networkidle" });
  await page.fill("#email", EMAIL);
  await page.fill("#password", pass);
  await page.press("#password", "Enter");
  await page.waitForURL((u) => !u.pathname.startsWith("/login"));

  step("a client to own the project");
  await page.goto(`${BASE}/clientes`, { waitUntil: "networkidle" });
  if (!(await page.getByText("Cliente de prueba en lote").count())) {
    await page.getByRole("button", { name: "Nuevo cliente" }).click();
    const c = page.getByRole("dialog");
    await c.locator("select").first().selectOption("DNI");
    await c.locator("input").first().fill("45678912");
    await c.getByPlaceholder("Nombre del cliente").fill("Cliente de prueba en lote");
    await c.getByRole("button", { name: "Crear cliente" }).click();
    await c.waitFor({ state: "hidden" });
  }

  step("create project");
  await page.goto(`${BASE}/proyectos?nuevo=1`, { waitUntil: "networkidle" });
  const dlg = page.getByRole("dialog");
  await dlg.locator("input").first().fill(`Prueba de quitar láminas en lote${zoom !== 1 ? ` ${zoom * 100} %` : ""}`);
  await dlg.locator("select").first().selectOption({ index: 1 });
  await dlg.getByRole("button", { name: "Crear y cargar planos" }).click();
  await page.waitForURL(/\/proyectos\/\d+\/cargar/);

  step(`upload ${path.basename(dxf)}`);
  await page.waitForLoadState("networkidle");
  await page.setInputFiles('input[type="file"]', dxf);
  await page.waitForTimeout(1500);
  await page.getByRole("button", { name: "Subir y seguir" }).click();
  const next = page.getByRole("button", { name: /^(Siguiente|Seguir igual)$/ });
  await next.waitFor({ timeout: 600000 });
  await page.waitForTimeout(1500);
  const suggested = page.getByRole("button", { name: /\(sugerido\)$/ });
  for (let i = await suggested.count(); i > 0; i--) await suggested.first().click();
  await page.screenshot({ path: `${out}/00_units.png` });
  await page.waitForFunction(
    () => [...document.querySelectorAll("button")].some((b) => /^(Siguiente|Seguir igual)$/.test(b.textContent.trim()) && !b.disabled),
    null,
    { timeout: 30000 },
  );
  await page.waitForTimeout(1500);
  await next.click();
  await page.waitForTimeout(1500);
  if (await page.getByRole("button", { name: "Seguir igual" }).isVisible().catch(() => false)) await page.getByRole("button", { name: "Seguir igual" }).click();
  await page.getByRole("button", { name: "Confirmar y procesar" }).waitFor({ timeout: 120000 });
  await page.waitForTimeout(2000);

  const sheets = await sheetBoxes().count();
  const views = await viewBoxes().count();
  step(`step 3: ${sheets} sheets, ${views} views`);
  if (sheets < 2) fail("the drawing needs at least 2 sheets for this test");
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  if (overflow > 0) fail(`the page scrolls sideways by ${overflow} px`);
  await shot("step3");

  step("quick selection: doubtful views");
  await bar().getByRole("button", { name: "Seleccionar…" }).click();
  await page.getByRole("menuitem", { name: "Vistas con confianza menor a 90 %" }).click();
  const doubtful = await page.locator(".views-table tr.doubtful").count();
  const markedDoubtful = await page.locator(".views-table tr.doubtful.marked").count();
  step(`  ${markedDoubtful} of ${doubtful} doubtful rows marked · ${(await bar().innerText()).replace(/\s+/g, " ")}`);
  if (markedDoubtful !== doubtful) fail("not every doubtful view was marked");
  await shot("doubtful");

  step("quick selection: plans");
  await bar().getByRole("button", { name: "Ninguna" }).click();
  await bar().getByRole("button", { name: "Seleccionar…" }).click();
  await page.getByRole("menuitem", { name: "Vistas de un rol" }).hover();
  await page.getByRole("menuitem", { name: "Planta", exact: true }).click();
  step(`  ${(await bar().innerText()).replace(/\s+/g, " ")}`);
  await bar().getByRole("button", { name: "Ninguna" }).click();

  step("all but the first sheet");
  await bar().getByRole("checkbox", { name: "Marcar todas las láminas" }).click();
  if ((await sheetBoxes().evaluateAll((els) => els.filter((e) => e.checked).length)) !== sheets) fail("«Todas» did not mark every sheet");
  if ((await viewBoxes().evaluateAll((els) => els.filter((e) => e.checked).length)) !== views) fail("«Todas» did not mark every view");
  const keptName = (await sheetBoxes().first().getAttribute("aria-label")).replace("Marcar la lámina ", "");
  await sheetBoxes().first().click();
  const text = (await bar().innerText()).replace(/\s+/g, " ");
  step(`  keeps «${keptName}» · ${text}`);
  if (!text.includes(`${sheets - 1} lámina`)) fail(`the bar should count ${sheets - 1} sheets`);
  await shot("all_but_one");

  step("invert: only the first sheet is marked");
  await bar().getByRole("button", { name: "Invertir" }).click();
  const afterInvert = await sheetBoxes().evaluateAll((els) => els.map((e) => e.checked));
  if (!afterInvert[0] || afterInvert.slice(1).some(Boolean)) fail(`invert gave ${JSON.stringify(afterInvert)}`);
  await bar().getByRole("button", { name: "Invertir" }).click();

  step("shift + click a range of views, then none");
  await bar().getByRole("button", { name: "Ninguna" }).click();
  if (views >= 3) {
    await viewBoxes().nth(0).click();
    await viewBoxes().nth(2).click({ modifiers: ["Shift"] });
    const range = await viewBoxes().evaluateAll((els) => els.slice(0, 3).map((e) => e.checked));
    if (range.some((c) => !c)) fail(`shift + click left ${JSON.stringify(range)}`);
    await bar().getByRole("button", { name: "Ninguna" }).click();
  }

  step("remove all but the first sheet");
  await bar().getByRole("checkbox", { name: "Marcar todas las láminas" }).click();
  await sheetBoxes().first().click();
  await bar().getByRole("button", { name: "Quitar seleccionadas" }).click();
  const confirm = page.getByRole("alertdialog");
  await confirm.waitFor();
  step(`  ${(await confirm.innerText()).replace(/\s+/g, " ").slice(0, 220)}`);
  await shot("confirm");
  const started = Date.now();
  await confirm.getByRole("button", { name: "Quitar", exact: true }).click();
  await confirm.waitFor({ state: "hidden", timeout: 120000 });
  await page.waitForTimeout(1500);
  const left = await sheetBoxes().count();
  const leftName = left ? (await sheetBoxes().first().getAttribute("aria-label")).replace("Marcar la lámina ", "") : "-";
  step(`  ${left} sheet left («${leftName}») in ${((Date.now() - started) / 1000).toFixed(1)} s`);
  if (left !== 1 || leftName !== keptName) fail("the kept sheet is not the only one left");
  await shot("after_removal");

  step("reload: the removal was saved");
  await page.reload({ waitUntil: "networkidle" });
  await page.getByRole("button", { name: "Confirmar y procesar" }).waitFor({ timeout: 60000 }).catch(() => {});
  await page.waitForTimeout(1500);
  const afterReload = await sheetBoxes().count();
  step(`  ${afterReload} sheet after reload`);
  if (afterReload !== 1) fail("the server still has the removed sheets");

  await browser.close();
  console.log(process.exitCode ? "FAILED" : "OK");
})();
