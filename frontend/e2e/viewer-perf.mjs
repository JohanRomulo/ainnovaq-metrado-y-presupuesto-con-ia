import { chromium } from "playwright";

const BASE = process.env.BASE_URL;
const browser = await chromium.launch();

const report = (name, times) => {
  const sorted = [...times].sort((a, b) => a - b);
  const mid = sorted[Math.floor(sorted.length / 2)];
  console.log(`  ${name}: mediana ${mid.toFixed(0)} ms, peor ${sorted.at(-1).toFixed(0)} ms (${times.length} veces)`);
};

for (const set of process.argv.slice(2).map(Number)) {
  const context = await browser.newContext({ viewport: { width: 1600, height: 900 } });
  const page = await context.newPage();
  await page.goto(`${BASE}/login`);
  await page.locator('input[type="email"], input[name="email"]').first().fill(process.env.ADMIN_EMAIL);
  await page.locator('input[type="password"]').first().fill(process.env.ADMIN_PASSWORD);
  await page.locator('button[type="submit"]').first().click();
  await page.waitForURL((url) => !url.pathname.startsWith("/login"), { timeout: 60_000 });

  console.log(`Juego ${set}`);
  const opened = Date.now();
  await page.goto(`${BASE}/juegos/${set}/metrado`, { timeout: 300_000 });
  await page.waitForSelector("svg.takeoff-canvas g.drawing", { state: "attached", timeout: 300_000 });
  await page.evaluate(() => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))));
  console.log(`  abrir: ${((Date.now() - opened) / 1000).toFixed(1)} s`);
  const nodes = await page.evaluate(() => ({ marks: document.querySelectorAll(".el").length, all: document.querySelectorAll("*").length }));
  console.log(`  dibujados: ${nodes.marks} elementos, ${nodes.all} nodos en la página`);

  const box = await page.locator("svg.takeoff-canvas").boundingBox();
  const cx = box.x + box.width / 2;
  const cy = box.y + box.height / 2;
  const painted = () => page.evaluate(() => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))));
  const timed = async (action) => {
    const t0 = performance.now();
    await action();
    await painted();
    return performance.now() - t0;
  };

  await page.mouse.move(cx, cy);
  const zoom = [];
  for (let k = 0; k < 8; k++) zoom.push(await timed(() => page.mouse.wheel(0, -120)));
  report("acercar", zoom);
  const out = [];
  for (let k = 0; k < 8; k++) out.push(await timed(() => page.mouse.wheel(0, 120)));
  report("alejar", out);
  await page.mouse.wheel(0, -120);
  await painted();

  await page.keyboard.press("h");
  await page.mouse.move(cx, cy);
  await page.mouse.down();
  const pan = [];
  for (let k = 1; k <= 12; k++) pan.push(await timed(() => page.mouse.move(cx + k * 15, cy + k * 8)));
  await page.mouse.up();
  report("mover", pan);
  await page.keyboard.press("v");

  const target = await page.evaluate(() => {
    const canvas = document.querySelector("svg.takeoff-canvas").getBoundingClientRect();
    for (const el of document.querySelectorAll(".el")) {
      const r = el.getBoundingClientRect();
      const x = r.x + r.width / 2, y = r.y + r.height / 2;
      if (x > canvas.x + 300 && x < canvas.right - 300 && y > canvas.y + 100 && y < canvas.bottom - 150 && document.elementFromPoint(x, y) === el) {
        return { x, y, id: Number(el.dataset.id) };
      }
    }
    return null;
  });
  if (!target) {
    console.log("  seleccionar: no hay elementos a la vista");
  } else {
    const t = [];
    for (let k = 0; k < 3; k++) {
      t.push(await timed(() => page.mouse.click(target.x, target.y)));
      t.push(await timed(() => page.keyboard.press("Escape")));
    }
    report("seleccionar", t);
    const save = await page.evaluate(async (id) => {
      const csrf = document.cookie.split("; ").find((c) => c.startsWith("XSRF-TOKEN="))?.slice(11);
      const t0 = performance.now();
      const r = await fetch(`/api/detected-elements/${id}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": decodeURIComponent(csrf ?? "") },
        body: JSON.stringify({ confirm: true }),
      });
      return { status: r.status, ms: performance.now() - t0 };
    }, target.id);
    console.log(`  guardar una corrección en el backend: ${save.ms.toFixed(0)} ms (${save.status})`);
  }
  const tab = async (name, pattern) => {
    const t0 = performance.now();
    try {
      await page.getByRole("tab", { name: pattern }).first().click({ timeout: 120_000 });
      await painted();
      console.log(`  pestaña ${name}: ${(performance.now() - t0).toFixed(0)} ms`);
    } catch {
      console.log(`  pestaña ${name}: NO RESPONDE en 120 s`);
    }
  };
  const counts = await page.evaluate(() => [...document.querySelectorAll('[role="tab"]')].map((t) => t.textContent.trim()).join(" | "));
  console.log(`  pestañas: ${counts}`);
  await tab("Comprobaciones", /Comprobaciones/);
  await tab("Clases", /Clases/);
  const unknown = page.getByRole("button", { name: /^Ver en el plano/ }).first();
  if (await unknown.isVisible().catch(() => false)) {
    const t = await timed(() => unknown.click());
    console.log(`  ver en el plano el primer grupo: ${t.toFixed(0)} ms`);
  }
  const heap = await page.evaluate(() => performance.memory?.usedJSHeapSize ?? 0);
  console.log(`  memoria de JavaScript: ${(heap / 1e6).toFixed(0)} MB`);
  await context.close();
}
await browser.close();
