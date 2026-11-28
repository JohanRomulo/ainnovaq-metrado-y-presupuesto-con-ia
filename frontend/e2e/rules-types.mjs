import { chromium } from "@playwright/test";
import fs from "node:fs";

const pass = process.env.ADMIN_PASSWORD;
const EMAIL = process.env.ADMIN_EMAIL ?? "admin@ainnovaq.local";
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
  const ctx = await browser.newContext({ viewport: { width: Math.round(1440 / zoom), height: Math.round(900 / zoom) }, deviceScaleFactor: zoom });
  const page = await ctx.newPage();
  page.on("console", (m) => m.type() === "error" && console.log("  console:", m.text().slice(0, 160)));
  const shot = (name) => page.screenshot({ path: `${out}/${String(++n).padStart(2, "0")}_${name}.png` });
  const step = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);

  step("login");
  await page.goto(`${BASE}/login`, { waitUntil: "networkidle" });
  await page.fill("#email", EMAIL);
  await page.fill("#password", pass);
  await page.press("#password", "Enter");
  await page.waitForURL((u) => !u.pathname.startsWith("/login"));

  step("rules of the takeoff");
  await page.goto(`${BASE}/reglas?tipo=metrado`, { waitUntil: "networkidle" });
  await page.getByRole("row", { name: /Muro/ }).first().waitFor();
  if (await page.getByRole("button", { name: "Nueva regla" }).count()) fail("the takeoff rules cannot be created any more");
  await shot("classes");

  step("the wall opens its five types");
  await page.getByRole("row", { name: /^Muro\b.*5 tipos/ }).click();
  for (const name of ["Muro portante de cabeza", "Muro portante de soga", "Tabique de pandereta de cabeza", "Tabique de pandereta de soga", "Tabique de pandereta de canto"]) {
    if (!(await page.getByRole("row", { name: new RegExp(name) }).count())) fail(`missing type ${name}`);
  }
  await shot("wall-types");

  step("a type opens its measures");
  await page.getByRole("row", { name: /Tabique de pandereta de canto/ }).click();
  const measures = page.locator("tr.sub").filter({ hasText: "Medida ·" });
  if ((await measures.count()) !== 2) fail(`the type should show 2 measures, shows ${await measures.count()}`);
  if (!(await page.getByText("OE.3.1.3.13").count())) fail("the masonry of the partition on edge should be OE.3.1.3.13");
  await shot("type-measures");

  step("a class with one type opens its measures at once");
  await page.getByRole("row", { name: /^Columna\b.*1 tipo/ }).click();
  await page.waitForTimeout(300);
  if (!(await page.locator("tr.sub").filter({ hasText: "Concreto" }).count())) fail("the column should show its measures");
  await shot("column");

  step("only the work item is edited");
  await page.getByTitle("Elegir la partida").first().click();
  const dialog = page.getByRole("dialog");
  await dialog.waitFor();
  if (await dialog.getByText("Fórmula", { exact: true }).count()) fail("the formula should not be editable");
  await shot("dialog");
  await dialog.getByRole("button", { name: "Cancelar" }).click();

  await browser.close();
  console.log(process.exitCode ? "done with failures" : "done");
})();
