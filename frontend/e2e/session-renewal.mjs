import { chromium } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), "..", "..");
const envFile = fs.readFileSync(path.join(root, "infra", ".env"), "utf8");
const setting = (name) => envFile.match(new RegExp(`^${name}=(.*)$`, "m"))?.[1].trim();
const PASSWORD = process.env.ADMIN_PASSWORD ?? setting("ADMIN_PASSWORD");
const EMAIL = process.env.ADMIN_EMAIL ?? setting("ADMIN_EMAIL") ?? "admin@ainnovaq.local";
const BASE = process.env.BASE_URL ?? "http://localhost:3000";
const PAGE = "/proyectos";

const browser = await chromium.launch();
const context = await browser.newContext();
const page = await context.newPage();
let failures = 0;
const check = (name, ok, detail = "") => {
  console.log(`${ok ? "OK   " : "FALLA"} ${name} ${detail}`);
  if (!ok) failures++;
};
const without = async (...names) => {
  const kept = (await context.cookies()).filter((c) => !names.includes(c.name));
  await context.clearCookies();
  await context.addCookies(kept);
};
const has = async (name) => (await context.cookies()).some((c) => c.name === name && c.value);
const settled = () => page.waitForTimeout(6000);
const calls = [];
page.on("response", (r) => {
  const path = new URL(r.url()).pathname;
  if (path.startsWith("/api/")) calls.push(`${r.status()} ${r.request().method()} ${path}`);
});
const showCalls = () => {
  const counts = {};
  for (const c of calls.splice(0)) counts[c] = (counts[c] ?? 0) + 1;
  console.log("     ", JSON.stringify(counts));
};

await page.goto(`${BASE}/login`);
await page.locator('input[type="email"], input[name="email"]').first().fill(EMAIL);
await page.locator('input[type="password"]').first().fill(PASSWORD);
await page.locator('button[type="submit"]').first().click();
await page.waitForURL((url) => !url.pathname.startsWith("/login"), { timeout: 30_000 });

await without("access_token");
await page.goto(`${BASE}${PAGE}`);
await settled();
check("sin cookie de acceso, recargar no saca al login", !page.url().includes("/login"), page.url());
check("y la sesión se renueva", await has("access_token"));
showCalls();

await without("access_token");
await page.route("**/api/auth/refresh", (route) => route.fulfill({ status: 500, body: "Internal Server Error" }));
await page.goto(`${BASE}${PAGE}`);
await page.waitForTimeout(4000);
check("si el backend no responde a la renovación, no saca al login", !page.url().includes("/login"), page.url());
await page.unroute("**/api/auth/refresh");
await settled();
await page.waitForTimeout(4000);
check("y al volver el backend, la página sigue", !page.url().includes("/login"), page.url());
check("y renueva la sesión", await has("access_token"));
showCalls();

const wizard = "/proyectos/58/cargar?juego=67&paso=3";
await without("access_token", "refresh_token");
await page.goto(`${BASE}${wizard}`);
await page.waitForURL((url) => url.pathname.startsWith("/login"), { timeout: 30_000 });
const next = new URL(page.url()).searchParams.get("next");
check("sin sesión sí va al login, y recuerda la página con sus parámetros", next === wizard, `next=${next}`);

await browser.close();
process.exit(failures ? 1 : 0);
