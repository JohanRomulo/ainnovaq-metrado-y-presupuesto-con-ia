import { chromium } from "@playwright/test";
import fs from "node:fs";

const pass = process.env.ADMIN_PASSWORD;
const EMAIL = process.env.ADMIN_EMAIL ?? "admin@ainnovaq.local";
const BASE = process.env.BASE_URL ?? "http://localhost:3000";
const [out, setId, zoomArg = "1"] = process.argv.slice(2);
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
  const colorBar = page.getByRole("button", { name: "Tipo de muro" });
  const legendFold = page.getByTitle("Plegar la leyenda");
  const legendChip = page.getByRole("button", { name: "Leyenda", exact: true });
  const toggle = page.getByRole("button", { name: "Ocultar los paneles del plano" });
  const seen = async () => ({ colors: await colorBar.isVisible(), legend: await legendFold.isVisible(), chip: await legendChip.isVisible() });

  step("login");
  await page.goto(`${BASE}/login`, { waitUntil: "networkidle" });
  await page.fill("#email", EMAIL);
  await page.fill("#password", pass);
  await page.press("#password", "Enter");
  await page.waitForURL((u) => !u.pathname.startsWith("/login"));

  step(`takeoff of drawing set ${setId}`);
  await page.goto(`${BASE}/juegos/${setId}/metrado`, { waitUntil: "networkidle" });
  await page.waitForTimeout(4000);
  let s = await seen();
  step(`  ${JSON.stringify(s)}`);
  if (!s.colors || !s.legend) fail("the panels should be there at the start");
  await shot("start");

  step("the button hides them");
  await toggle.click();
  await page.waitForTimeout(500);
  s = await seen();
  step(`  ${JSON.stringify(s)} · pressed ${await toggle.getAttribute("aria-pressed")}`);
  if (s.colors || s.legend || s.chip) fail("the panels should be hidden");
  await shot("hidden");

  step("O brings them back");
  await page.locator("body").press("o");
  await page.waitForTimeout(500);
  s = await seen();
  if (!s.colors || !s.legend) fail("O should bring the panels back");

  step("the legend folds on its own and stays folded");
  await legendFold.click();
  await page.waitForTimeout(400);
  s = await seen();
  if (s.legend || !s.chip || !s.colors) fail(`only the legend should fold: ${JSON.stringify(s)}`);
  await shot("legend_folded");
  await page.locator("body").press("o");
  await page.locator("body").press("o");
  await page.waitForTimeout(400);
  if (!(await legendChip.isVisible())) fail("the legend should still be folded");
  await legendChip.click();
  await page.waitForTimeout(400);
  if (!(await legendFold.isVisible())) fail("the legend should open again");

  await browser.close();
  console.log(process.exitCode ? "FAILED" : "OK");
})();
