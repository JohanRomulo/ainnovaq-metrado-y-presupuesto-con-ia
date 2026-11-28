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
  const shot = (name) => page.screenshot({ path: `${out}/${String(++n).padStart(2, "0")}_${name}.png` });
  const step = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);
  const lastToast = async () => (await page.locator("[data-sonner-toast]").last().innerText().catch(() => "-")).replace(/\s+/g, " ");
  const tab = page.getByRole("tab", { name: /Datos faltantes/ });
  const count = async () => Number((await tab.innerText()).match(/(\d+)\s*$/)?.[1] ?? 0);
  const pendingRows = () => page.locator("tr.row", { has: page.getByRole("button", { name: /^Poner a (los )?\d+/ }) }).count();

  step("login");
  await page.goto(`${BASE}/login`, { waitUntil: "networkidle" });
  await page.fill("#email", EMAIL);
  await page.fill("#password", pass);
  await page.press("#password", "Enter");
  await page.waitForURL((u) => !u.pathname.startsWith("/login"));

  step("project with plano_prueba.dxf");
  await page.goto(`${BASE}/proyectos?nuevo=1`, { waitUntil: "networkidle" });
  const dlg = page.getByRole("dialog");
  await dlg.locator("input").first().fill("Prueba de datos faltantes");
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

  step("the sheet: one notice, no «sin altura» per line");
  await page.getByRole("tab", { name: /Planilla de metrado/ }).click();
  await page.waitForTimeout(600);
  if (await page.locator("tr", { hasText: /sin altura/ }).count()) fail("a line still says «sin altura»");
  const notice = page.getByText(/^Faltan datos en \d+/);
  const before = await count();
  step(`  ${before} elements lack data; notice: ${await notice.isVisible().catch(() => false)}`);
  if (before > 0 && !(await notice.isVisible().catch(() => false))) fail("the sheet should show one notice");
  await shot("sheet");

  step("Datos faltantes");
  if (before > 0) await page.getByRole("button", { name: "Completar" }).click();
  else await tab.click();
  await page.waitForTimeout(800);
  await shot("missing");
  const row = page.locator("tr.row", { has: page.getByRole("button", { name: /^Poner a (los )?\d+/ }) }).first();
  const put = row.getByRole("button", { name: /^Poner a (los )?\d+/ });
  if (await put.isVisible().catch(() => false)) {
    const rowsBefore = await pendingRows();
    step(`  first group: ${(await row.innerText()).replace(/\s+/g, " ").slice(0, 90)}`);
    await row.locator("input").fill("2,50");
    await put.click();
    await page.waitForTimeout(4000);
    step(`  ${await lastToast()}`);
    const rowsAfter = await pendingRows();
    step(`  groups asking for a value: ${rowsBefore} → ${rowsAfter}; elements lacking data: ${before} → ${await count()}`);
    if (!(rowsAfter < rowsBefore)) fail("the group should be complete after giving it a value");
    await shot("after_put");
  } else step("  (nothing to give a value to)");

  step("two heights in one group: some chosen on the plan, then the rest");
  {
    const group = page.locator("tr.row", { has: page.getByRole("button", { name: /^Poner a (los )?\d+/ }) }).first();
    if (await group.isVisible().catch(() => false)) {
      const key = await group.getAttribute("data-group");
      const total = Number((await group.locator("td.num").innerText()).trim());
      await group.locator("td").first().click();
      await page.waitForTimeout(800);
      const bar = page.locator(`tr.on[data-group="${key}"]`);
      if (!(await bar.isVisible().catch(() => false))) fail("the row should be on");
      const lit = page.locator("svg.takeoff-canvas .el:not(.unfocused)");
      await lit.nth(0).click({ force: true });
      await page.waitForTimeout(300);
      await lit.nth(1).click({ force: true });
      await page.waitForTimeout(400);
      step(`  bar: ${(await bar.innerText()).replace(/\s+/g, " ")}`);
      const row = page.locator(`tr[data-group="${key}"]`);
      const button = row.getByRole("button", { name: /^Poner a / });
      step(`  button: ${await button.innerText()}`);
      if (!/2 elegidos/.test(await button.innerText())) fail("two touched elements should be the ones to give the value to");
      await row.locator("input").fill("3,20");
      await button.click();
      await page.waitForTimeout(4000);
      step(`  ${await lastToast()}`);
      const left = Number((await row.locator("td.num").innerText().catch(() => "0")).trim());
      step(`  the group: ${total} → ${left}; still on the plan: ${await bar.isVisible().catch(() => false)}`);
      if (left !== total - 2) fail("the rest of the group should stay for another value");
      if (!(await bar.isVisible().catch(() => false))) fail("the rest should stay focused to choose again");
      await shot("two_heights_first");
      await row.locator("input").fill("2,40");
      await row.getByRole("button", { name: /^Poner a los / }).click();
      await page.waitForTimeout(4000);
      if (await row.isVisible().catch(() => false)) fail("the group should be complete");

      step("the heights given, by value");
      await page.locator("[data-given-toggle]").click();
      await page.waitForTimeout(400);
      const given = await page.locator('tr[data-group^="set:"]').allInnerTexts();
      for (const g of given) step(`  ${g.replace(/\s+/g, " ").slice(0, 80)}`);
      if (!given.some((g) => /3,20|3\.20/.test(g) && /\b2\b/.test(g))) fail("the 2 elements at 3.20 should show as their own group");
      await shot("heights_given");
    }
  }

  step("color the plan by the missing data");
  await page.getByRole("button", { name: "Datos faltantes", exact: true }).first().click().catch(() => step("  (no color button)"));
  await page.waitForTimeout(1000);
  await shot("plan_colored");

  await browser.close();
  console.log(process.exitCode ? "done with failures" : "done");
})();
