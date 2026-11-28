import fs from "node:fs";

const reference = JSON.parse(fs.readFileSync(new URL("../../docs/clases.json", import.meta.url), "utf8")).classes;
const source = fs.readFileSync(new URL("../src/lib/classes.ts", import.meta.url), "utf8");
const own = new Map([...source.matchAll(/^ {2}([A-Z_]+): \{ name: "[^"]*", discipline: (?:"([A-Z]+)"|null)/gm)].map((m) => [m[1], m[2] ?? null]));
const problems = [];
for (const c of reference) {
  if (!own.has(c.code)) problems.push(`missing ${c.code}`);
  else if (own.get(c.code) !== c.discipline) problems.push(`${c.code}: specialty ${own.get(c.code)}, expected ${c.discipline}`);
}
for (const code of own.keys()) if (!reference.some((c) => c.code === code)) problems.push(`not in the reference: ${code}`);
if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
console.log(`${own.size} classes, as docs/clases.json`);
