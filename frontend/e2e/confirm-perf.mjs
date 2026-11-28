import { chromium } from "playwright";

const BASE = process.env.BASE_URL;
const set = Number(process.argv[2]);
const times = Number(process.argv[3] ?? 3);
const browser = await chromium.launch();
const context = await browser.newContext({ viewport: { width: 1600, height: 900 } });
const page = await context.newPage();

const elements = new Map();
await page.route(`**/api/drawing-sets/${set}/elements`, async (route) => {
  if (route.request().method() !== "GET") return route.continue();
  const response = await route.fetch();
  const body = await response.text();
  for (const e of JSON.parse(body)) elements.set(e.id, e);
  await route.fulfill({ response, body });
});
let blocked = 0;
await page.route("**/api/detected-elements/*", async (route) => {
  if (route.request().method() !== "PATCH") return route.continue();
  blocked++;
  const id = Number(new URL(route.request().url()).pathname.split("/").pop());
  await route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(elements.get(id)) });
});
await page.route("**/api/drawing-sets/*/elements/batch", (route) => route.abort());

await page.goto(`${BASE}/login`);
await page.locator('input[type="email"], input[name="email"]').first().fill(process.env.ADMIN_EMAIL);
await page.locator('input[type="password"]').first().fill(process.env.ADMIN_PASSWORD);
await page.locator('button[type="submit"]').first().click();
await page.waitForURL((url) => !url.pathname.startsWith("/login"), { timeout: 60_000 });
const opened = Date.now();
await page.goto(`${BASE}/juegos/${set}/metrado`, { timeout: 300_000 });
await page.waitForSelector("svg.takeoff-canvas g.drawing", { state: "attached", timeout: 300_000 });
console.log(`abrir: ${((Date.now() - opened) / 1000).toFixed(1)} s · ${elements.size} elementos · ${await page.evaluate(() => document.querySelectorAll("*").length)} nodos`);
await page.getByRole("tab", { name: /Clases/ }).click();
await page.waitForTimeout(2000);

const cdp = await context.newCDPSession(page);
await cdp.send("Profiler.enable");
await page.evaluate(() => {
  window.__long = [];
  new PerformanceObserver((list) => list.getEntries().forEach((e) => window.__long.push(e.duration))).observe({ type: "longtask", buffered: false });
});

for (let k = 0; k < times; k++) {
  const card = page.locator("button.rounded-\\[9px\\]").first();
  if (!(await card.isVisible().catch(() => false))) {
    console.log("no hay tarjetas para confirmar");
    break;
  }
  await card.click();
  await page.waitForTimeout(800);
  await page.evaluate(() => (window.__long = []));
  const answered = page.waitForResponse((r) => /\/api\/drawing-sets\/\d+\/takeoff$/.test(new URL(r.url()).pathname), { timeout: 120_000 });
  await cdp.send("Profiler.start");
  const t0 = Date.now();
  await page.keyboard.press("c"); // confirms the element in focus, as the keyboard of Clases does
  const takeoff = await answered.catch(() => null);
  const tAnswer = Date.now() - t0;
  await page.waitForTimeout(500);
  await page.evaluate(() => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))));
  const tIdle = Date.now() - t0;
  const { profile } = await cdp.send("Profiler.stop");
  const long = await page.evaluate(() => window.__long);
  const busy = long.reduce((a, b) => a + b, 0);
  console.log(`confirmación ${k + 1}: guardado interceptado=${blocked > 0} · planilla ${takeoff ? takeoff.status() : "sin respuesta"} a los ${tAnswer} ms · inactivo a los ${tIdle} ms · tareas largas ${long.length} (${busy.toFixed(0)} ms, la mayor ${Math.max(0, ...long).toFixed(0)} ms)`);
  const self = new Map();
  const byId = new Map(profile.nodes.map((n) => [n.id, n]));
  const dt = profile.timeDeltas;
  profile.samples.forEach((id, i) => {
    const n = byId.get(id);
    const f = n.callFrame;
    const name = `${f.functionName || "(anónima)"} ${f.url.split("/").pop()}:${f.lineNumber + 1}`;
    self.set(name, (self.get(name) ?? 0) + (dt[i] ?? 0) / 1000);
  });
  [...self.entries()].sort((a, b) => b[1] - a[1]).slice(0, 12).forEach(([name, ms]) => console.log(`    ${ms.toFixed(0).padStart(6)} ms  ${name}`));
  blocked = 0;
}
const heap = await page.evaluate(() => performance.memory?.usedJSHeapSize ?? 0);
console.log(`memoria de JavaScript: ${(heap / 1e6).toFixed(0)} MB`);
await browser.close();
