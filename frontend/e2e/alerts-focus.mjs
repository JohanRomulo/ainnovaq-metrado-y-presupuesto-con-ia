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
  await dlg.locator("input").first().fill("Prueba de alertas y foco");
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
  await page.waitForFunction(
    () => [...document.querySelectorAll("button")].some((b) => /^(Siguiente|Seguir igual)$/.test(b.textContent.trim()) && !b.disabled),
    null,
    { timeout: 30000 },
  );
  await next.click();
  await page.waitForTimeout(1500);
  if (await page.getByRole("button", { name: "Seguir igual" }).isVisible().catch(() => false)) await page.getByRole("button", { name: "Seguir igual" }).click();
  const process_ = page.getByRole("button", { name: "Confirmar y procesar" });
  await process_.waitFor({ timeout: 120000 });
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

  step("alerts");
  await page.getByRole("tab", { name: /Comprobaciones/ }).click();
  await page.waitForTimeout(800);
  const rows = page.locator("section div.rounded-\\[9px\\]");
  step(`  ${await rows.count()} alerts shown · ${(await page.getByRole("tab", { name: /Comprobaciones/ }).innerText()).replace(/\s+/g, " ")}`);
  for (const t of await page.locator("section h3, section > button").allInnerTexts()) step(`  ${t.replace(/\s+/g, " ")}`);
  await shot("alerts");

  step("focus on the first alert");
  const first = rows.filter({ has: page.getByRole("button", { name: "Ver en el plano" }) }).first();
  step(`  ${(await first.innerText()).replace(/\s+/g, " ").slice(0, 160)}`);
  await first.getByRole("button", { name: "Ver en el plano" }).click();
  await page.waitForTimeout(1500);
  const bar = page.locator(".card-on");
  if (!(await bar.isVisible())) fail("the row should be on");
  if (await page.getByRole("status").filter({ hasText: "Salir" }).isVisible().catch(() => false)) fail("no bar should cover the plan");
  step(`  bar: ${(await bar.innerText()).replace(/\s+/g, " ")}`);
  const veiled = await page.locator(".el.unfocused").count();
  const lit = await page.locator(".el.selected").count();
  step(`  ${lit} lit, ${veiled} veiled`);
  if (!veiled || !lit) fail("the focus should veil the rest and light what the alert points at");
  await shot("focus_all");

  if (await bar.getByRole("button", { name: "Siguiente" }).isVisible().catch(() => false)) {
    step("one by one");
    await bar.getByRole("button", { name: "Siguiente" }).click();
    await page.waitForTimeout(1200);
    step(`  bar: ${(await bar.innerText()).replace(/\s+/g, " ")}`);
    if (!/1 de \d+/.test(await bar.innerText())) fail("the bar should say «1 de N»");
    if ((await page.locator(".el.selected").count()) !== 1) fail("one element should be selected");
    await shot("focus_one");
    await bar.getByRole("button", { name: "Siguiente" }).click();
    await page.waitForTimeout(1200);
    if (!/2 de \d+/.test(await bar.innerText())) fail("the bar should say «2 de N»");
    await shot("focus_two");
  }

  step("Esc leaves the focus");
  await page.keyboard.press("Escape");
  await page.waitForTimeout(800);
  if (await bar.isVisible().catch(() => false)) fail("the focus bar is still there");
  if (await page.locator(".el.unfocused").count()) fail("elements are still veiled");
  await shot("after_esc");

  await browser.close();
  console.log(process.exitCode ? "FAILED" : "OK");
})();
