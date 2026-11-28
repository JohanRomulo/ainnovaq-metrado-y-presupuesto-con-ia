export type ViewBox = [number, number, number, number];

export type ParsedDrawing = { markup: string; total: ViewBox };

const ALLOWED_TAGS = new Set(["g", "path", "line", "polyline", "polygon", "circle", "ellipse", "rect", "text", "tspan"]);

export function parseDrawing(svg: string): ParsedDrawing | null {
  const doc = new DOMParser().parseFromString(svg, "image/svg+xml");
  const root = doc.documentElement;
  const viewBox = root.getAttribute("viewBox")?.trim().split(/\s+/).map(Number);
  const group = doc.getElementById("drawing");
  if (!viewBox || viewBox.length !== 4 || !group) return null;
  const clean = (node: Element) => {
    for (const child of [...node.children]) {
      if (!ALLOWED_TAGS.has(child.localName)) {
        child.remove();
        continue;
      }
      for (const attr of [...child.attributes]) {
        if (attr.name.startsWith("on") || attr.name.endsWith("href")) child.removeAttribute(attr.name);
      }
      clean(child);
    }
  };
  clean(group);
  const serializer = new XMLSerializer();
  return { markup: [...group.childNodes].map((n) => serializer.serializeToString(n)).join(""), total: viewBox as ViewBox };
}
