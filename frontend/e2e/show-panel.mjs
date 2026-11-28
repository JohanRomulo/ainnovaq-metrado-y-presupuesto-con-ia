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
  const els = () => page.locator(".takeoff-canvas .el").count();
  const empty = page.getByText("No se ve ningún elemento del metrado");
  const pills = page.locator("button[data-state-pill]");
  const showAll = page.getByRole("button", { name: "Mostrar todo" }).first();
  const hideAll = page.getByRole("button", { name: "Ocultar todo" });
  const allClasses = page.getByRole("checkbox", { name: "Ver todas las clases" });

  step("login");
  await page.goto(`${BASE}/login`, { waitUntil: "networkidle" });
  await page.fill("#email", EMAIL);
  await page.fill("#password", pass);
  await page.press("#password", "Enter");
  await page.waitForURL((u) => !u.pathname.startsWith("/login"));

  step(`takeoff of drawing set ${setId}`);
  await page.goto(`${BASE}/juegos/${setId}/metrado`, { waitUntil: "networkidle" });
  await page.waitForTimeout(4000);
  if (!(await pills.count())) {
    await page.getByTitle("Mostrar u ocultar el panel izquierdo").click();
    await page.waitForTimeout(800);
  }
  const start = await els();
  step(`  ${start} elements drawn; pills: ${(await pills.allInnerTexts()).map((t) => t.replace(/\s+/g, " ")).join(" | ")}`);
  if (await showAll.isEnabled()) fail("«Mostrar todo» should be disabled when everything is seen");
  await shot("start");

  step("turn off OK");
  const ok = page.locator('button[data-state-pill="OK"]');
  await ok.click();
  if ((await ok.getAttribute("aria-pressed")) !== "false") fail("OK should be off");
  if (!(await showAll.isEnabled())) fail("«Mostrar todo» should be enabled now");
  await page.waitForTimeout(800);
  step(`  ${await els()} elements drawn`);
  await shot("ok_off");

  step("hide every class: no notice over the plan");
  await allClasses.click();
  await page.waitForTimeout(800);
  if (await empty.isVisible().catch(() => false)) fail("the plan should not show a notice");
  const hiddenRows = await page.locator("label.line-through, label span.line-through").count();
  step(`  ${await els()} elements drawn, ${hiddenRows} classes struck through`);
  await shot("nothing");

  step("check «Ver todas las clases» again: classes back, OK still off (it is its own filter)");
  await allClasses.click();
  await page.waitForTimeout(800);
  if ((await ok.getAttribute("aria-pressed")) !== "false") fail("the classes box should not touch the states");

  step("«Mostrar todo» brings back classes and states");
  await allClasses.click();
  await page.waitForTimeout(500);
  await showAll.click();
  await page.waitForTimeout(1200);
  const pressed = await pills.evaluateAll((bs) => bs.map((b) => b.getAttribute("aria-pressed")));
  if (pressed.some((p) => p !== "true")) fail(`every state should be on: ${pressed}`);
  if (await empty.isVisible().catch(() => false)) fail("the plan still says nothing is seen");
  const back = await els();
  step(`  ${back} elements drawn (at start ${start})`);
  if (back !== start) fail("not everything came back");
  await shot("everything");

  step("«Ocultar todo» leaves the plan alone; one class turned on comes back alone");
  await hideAll.click();
  await page.waitForTimeout(800);
  if ((await els()) !== 0) fail(`nothing should be drawn: ${await els()}`);
  if (!(await hideAll.isDisabled())) fail("«Ocultar todo» should be disabled when nothing is seen");
  await shot("hidden");
  const hiddenClasses = page.locator('label[title="Oculta: toca para verla"]');
  const sizes = await hiddenClasses.evaluateAll((ls) => ls.map((l) => Number(l.textContent.match(/(\d+)\s*$/)?.[1] ?? 0)));
  await hiddenClasses.nth(sizes.indexOf(Math.max(...sizes))).click();
  await page.waitForTimeout(800);
  const one = await els();
  step(`  ${one} elements of one class drawn`);
  if (!one || one >= start) fail("only the class turned on should be drawn");
  await showAll.click();
  await page.waitForTimeout(1000);
  if ((await els()) !== start) fail("«Mostrar todo» did not bring everything back");

  await browser.close();
  console.log(process.exitCode ? "FAILED" : "OK");
})();
