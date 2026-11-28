import { chromium, firefox } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), "..", "..");
const pass = process.env.ADMIN_PASSWORD ?? fs.readFileSync(path.join(root, "infra", ".env"), "utf8").match(/^ADMIN_PASSWORD=(.*)$/m)[1].trim();
const EMAIL = process.env.ADMIN_EMAIL ?? "admin@ainnovaq.local";
const DXF = path.join(root, "ai-service", "tests", "data", "plano_prueba.dxf");
const BASE = process.env.BASE_URL ?? "http://localhost:3000";
const [out, which = "chromium", zoomArg = "1"] = process.argv.slice(2);
const zoom = Number(zoomArg);
fs.mkdirSync(out, { recursive: true });
let n = 0;
(async () => {
  const browser = which === "firefox" ? await firefox.launch() : await chromium.launch(which === "msedge" ? { channel: "msedge" } : {});
  const ctx = await browser.newContext({ viewport: { width: Math.round(1600 / zoom), height: Math.round(1000 / zoom) }, deviceScaleFactor: zoom, acceptDownloads: true });
  const page = await ctx.newPage();
  page.on("console", (m) => m.type() === "error" && console.log("  console:", m.text().slice(0, 160)));
  const shot = (name) => page.screenshot({ path: `${out}/${String(++n).padStart(2, "0")}_${name}.png` });
  const step = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);
  const lastToast = async () => (await page.locator("[data-sonner-toast]").last().innerText().catch(() => "-")).replace(/\s+/g, " ");
  const control = (name) => page.getByRole("button", { name }).or(page.getByRole("link", { name })).first();
  const overflow = () => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  const download = async (kind) => {
    await page.getByTitle("Exportar").first().click();
    const [dl] = await Promise.all([page.waitForEvent("download", { timeout: 120000 }), page.getByRole("menuitem", { name: kind }).click()]);
    const file = `${out}/${dl.suggestedFilename()}`;
    await dl.saveAs(file);
    step(`  ${dl.suggestedFilename()} ${fs.statSync(file).size} bytes`);
  };

  step("login");
  await page.goto(`${BASE}/login`, { waitUntil: "networkidle" });
  await page.fill("#email", EMAIL);
  await page.fill("#password", pass);
  await page.press("#password", "Enter");
  await page.waitForURL((u) => !u.pathname.startsWith("/login"));

  step("create project");
  await page.goto(`${BASE}/proyectos?nuevo=1`, { waitUntil: "networkidle" });
  const dlg = page.getByRole("dialog");
  await dlg.locator("input").first().fill(`Prueba D8 de punta a punta (${which}${zoom !== 1 ? ` ${zoom * 100} %` : ""})`);
  await dlg.locator("select").first().selectOption({ index: 1 });
  await shot("project_dialog");
  await dlg.getByRole("button", { name: "Crear y cargar planos" }).click();
  await page.waitForURL(/\/proyectos\/\d+\/cargar/);
  step(`project ${page.url().match(/proyectos\/(\d+)/)[1]}`);

  step("upload plano_prueba.dxf");
  await page.waitForLoadState("networkidle");
  await page.setInputFiles('input[type="file"]', DXF);
  await page.waitForTimeout(1500);
  await shot("upload_files");
  await page.getByRole("button", { name: "Subir y seguir" }).click();
  const next = page.getByRole("button", { name: /^(Siguiente|Seguir igual)$/ });
  await next.waitFor({ timeout: 120000 });
  await page.waitForTimeout(1500);
  await shot("units");
  await next.click();
  await page.waitForTimeout(1500);
  if (await page.getByRole("button", { name: "Seguir igual" }).isVisible().catch(() => false)) await page.getByRole("button", { name: "Seguir igual" }).click();
  const process_ = page.getByRole("button", { name: "Confirmar y procesar" });
  await process_.waitFor({ timeout: 60000 });
  await page.waitForTimeout(1500);
  await shot("sheets");
  await process_.click();
  await page.waitForTimeout(800);
  if (await page.getByRole("button", { name: "Procesar igual" }).isVisible().catch(() => false)) await page.getByRole("button", { name: "Procesar igual" }).click();
  step("processing");
  const open = control("Abrir el espacio de metrado");
  await open.waitFor({ timeout: 900000 });
  await shot("processed");
  await open.click();
  await page.waitForURL(/\/juegos\/\d+\/metrado/);
  await page.waitForLoadState("networkidle");
  await page.waitForTimeout(3000);
  await shot("takeoff");
  const svg = page.locator("svg:has([data-id])").first();

  step("review with N and confirm with C");
  for (let k = 0; k < 3; k++) {
    await page.keyboard.press("n");
    await page.waitForTimeout(700);
    await page.keyboard.press("c");
    await page.waitForTimeout(1500);
  }
  step("  " + (await lastToast()));
  await shot("reviewed");

  step("add an element");
  await page.keyboard.press("n");
  await page.waitForTimeout(800);
  await page.keyboard.press("a");
  await page.getByPlaceholder("Tipo de elemento (muro, columna, tomacorriente…)").fill("columna");
  await page.keyboard.press("Enter");
  await page.waitForTimeout(500);
  const box = (await page.locator("[data-id].selected").first().boundingBox()) ?? (await svg.boundingBox());
  const cx = box.x + box.width / 2 - 15;
  const cy = box.y + box.height / 2 - 15;
  await page.mouse.move(cx, cy);
  await page.mouse.down();
  await page.mouse.move(cx + 15, cy + 15, { steps: 5 });
  await page.mouse.move(cx + 30, cy + 30, { steps: 5 });
  await page.mouse.up();
  await page.waitForTimeout(2500);
  step("  " + (await lastToast()));
  await shot("added");

  step("edit its shape");
  await page.keyboard.press("e");
  await page.waitForTimeout(800);
  const handle = page.locator('rect.handle[data-vertex="2"]').first();
  if (await handle.isVisible().catch(() => false)) {
    const hb = await handle.boundingBox();
    await page.mouse.move(hb.x + hb.width / 2, hb.y + hb.height / 2);
    await page.mouse.down();
    await page.mouse.move(hb.x + 25, hb.y + 15, { steps: 6 });
    await page.mouse.up();
    await page.waitForTimeout(2500);
    step("  " + (await lastToast()));
  } else step("  (no handles visible)");
  await shot("shape_edited");
  await page.keyboard.press("v");

  step("missing data");
  await page.keyboard.press("Escape");
  await page.getByRole("tab", { name: /Datos faltantes/ }).click();
  await page.waitForTimeout(800);
  const suggested = page.getByRole("button", { name: /Aceptar las alturas sugeridas/ });
  if (await suggested.isVisible().catch(() => false)) {
    await suggested.click();
    await page.waitForTimeout(3000);
    step("  " + (await lastToast()));
  } else step("  (no suggested heights)");
  const fillMissing = async () => {
    for (let k = 0; k < 20; k++) {
      const row = page.locator("tr.row", { has: page.getByRole("button", { name: /^Poner a (los )?\d+/ }) }).first();
      const put = row.getByRole("button", { name: /^Poner a (los )?\d+/ });
      if (!(await put.isVisible().catch(() => false))) break;
      const label = (await row.innerText()).replace(/\s+/g, " ").slice(0, 70);
      await row.locator("input").fill("2,50");
      await put.click();
      await page.waitForTimeout(4000);
      step(`  ${label} → ${await lastToast()}`);
    }
  };
  await fillMissing();
  await shot("missing_data");

  step("name the unknown groups");
  await page.getByRole("tab", { name: /Clases/ }).click(); // step 1 of «Antes de aprobar» (C-47)
  await page.waitForTimeout(800);
  for (let k = 0; k < 20; k++) {
    const name = page.getByRole("button", { name: /^Nombrar/ }).first();
    if (!(await name.isVisible().catch(() => false))) break;
    if (await name.isDisabled()) {
      await page.locator("select", { hasText: "Elegir la clase…" }).first().selectOption({ index: 1 });
    }
    await name.click();
    await page.waitForTimeout(3000);
    step("  " + (await lastToast()));
  }
  await shot("unknown_named");
  step("missing data of what was named");
  await page.getByRole("tab", { name: /Datos faltantes/ }).click();
  await page.waitForTimeout(800);
  await fillMissing();

  step("approve");
  const approve = page.getByTitle(/Aprobar el metrado|No se puede aprobar/).first();
  step("  button: " + (await approve.getAttribute("title")));
  if (await approve.isDisabled()) {
    await shot("approve_blocked");
    step("STOPPED: approval blocked");
    await browser.close();
    return;
  }
  await approve.click();
  await page.getByRole("alertdialog").getByRole("button", { name: "Aprobar" }).click();
  await control(/Generar (el )?presupuesto|Ver presupuesto/).waitFor({ timeout: 60000 });
  await shot("approved");

  step("export the takeoff");
  await download("Excel, con las fórmulas");
  await download("PDF");

  step("generate the budget");
  await control(/Generar (el )?presupuesto/).click();
  await page.waitForURL(/\/presupuestos\/(\d+|nuevo)/, { timeout: 120000 });
  await page.waitForLoadState("networkidle");
  await page.waitForTimeout(2500);
  step("  " + page.url());
  await shot("budget");
  if (page.url().includes("nuevo")) {
    step("STOPPED: missing costs");
    await browser.close();
    return;
  }

  step("move a chapter (Alt + down)");
  const chapter = page.locator("tr.chapter.n1").first();
  const before = (await chapter.locator("td.name").innerText()).trim();
  await chapter.locator("td.name").click();
  await page.keyboard.press("Alt+ArrowDown");
  await page.waitForTimeout(2500);
  step(`  «${before}» → ${await lastToast()}`);
  step("  first chapter now: " + (await page.locator("tr.chapter.n1").first().locator("td.name").innerText()).trim());
  await shot("chapter_moved");

  step("add a work item at the start of the chosen chapter");
  if (!(await page.getByText("Catálogo de partidas").isVisible().catch(() => false))) await page.getByTitle("Mostrar u ocultar el catálogo").click();
  const search = page.getByPlaceholder("Buscar por código o nombre");
  await search.fill("concreto");
  await page.waitForTimeout(1200);
  const plus = page.getByTitle("Agregar al capítulo elegido (al inicio) o después de la fila elegida").first();
  const code = (await plus.locator("xpath=..").innerText()).match(/OE[.\d]+/)?.[0] ?? "";
  await plus.click();
  await page.waitForTimeout(2500);
  step(`  added ${code}: ${await lastToast()}`);
  await page.keyboard.press("Escape");
  await shot("item_added");

  step("try to repeat it");
  await search.fill(code);
  await page.waitForTimeout(1200);
  await shot("item_repeat");
  step("  «Ir a la partida» instead of «+»: " + (await page.getByTitle("Ir a la partida").first().isVisible().catch(() => false)));

  step("export the budget");
  await download("Excel, con las fórmulas");
  await download("PDF para el cliente");
  step("  overflowX: " + (await overflow()));
  await shot("end");
  step("done");
  await browser.close();
})().catch((e) => {
  console.error("FAILED:", e.message.split("\n")[0]);
  process.exit(1);
});
