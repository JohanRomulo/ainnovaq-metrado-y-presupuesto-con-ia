"use client";

type Sketch = { title: string; body: React.ReactNode };

const DIM = "var(--color-danger, #d92d20)";

function Dim({ x, y0, y1 }: { x: number; y0: number; y1: number }) {
  return (
    <g stroke={DIM} strokeWidth={1.4}>
      <line x1={x} y1={y0} x2={x} y2={y1} />
      <line x1={x - 3} y1={y0} x2={x + 3} y2={y0} />
      <line x1={x - 3} y1={y1} x2={x + 3} y2={y1} />
    </g>
  );
}

const SLAB = (y: number) => <rect x={4} y={y} width={52} height={4} fill="currentColor" opacity={0.35} />;

function sketchOf(elementClass: string): Sketch {
  if (["COLUMN", "SHEAR_WALL"].includes(elementClass)) {
    return {
      title: "Altura de entrepiso: de piso a piso (de la cara de arriba de una losa a la de la siguiente). Da el concreto, el encofrado y el tarrajeo.",
      body: (
        <>
          {SLAB(4)}
          {SLAB(36)}
          <rect x={24} y={8} width={10} height={28} fill="none" stroke="currentColor" strokeWidth={1.2} />
          <Dim x={60} y0={4} y1={36} />
        </>
      ),
    };
  }
  if (["WALL", "RETAINING_WALL"].includes(elementClass)) {
    return {
      title: "Altura libre: del piso al fondo de la viga o de la losa. Da el área del muro y su tarrajeo.",
      body: (
        <>
          {SLAB(4)}
          <rect x={20} y={8} width={18} height={6} fill="currentColor" opacity={0.6} />
          {SLAB(36)}
          <rect x={24} y={14} width={10} height={22} fill="none" stroke="currentColor" strokeWidth={1.2} strokeDasharray="2 1.5" />
          <Dim x={60} y0={14} y1={36} />
        </>
      ),
    };
  }
  if (["DOOR", "WINDOW"].includes(elementClass)) {
    const sill = elementClass === "WINDOW" ? 22 : 36;
    return {
      title:
        elementClass === "DOOR"
          ? "Alto del vano (por ejemplo 2.10 m): da el área de la puerta (ancho × alto) y lo que se descuenta del muro."
          : "Alto del vano de la ventana (sin el alféizar): da su área y lo que se descuenta del muro.",
      body: (
        <>
          <rect x={4} y={6} width={52} height={32} fill="currentColor" opacity={0.18} />
          <rect x={20} y={12} width={18} height={sill - 12} fill="var(--color-panel, #fff)" stroke="currentColor" strokeWidth={1.2} />
          <line x1={2} y1={38} x2={58} y2={38} stroke="currentColor" strokeWidth={1.2} />
          <Dim x={44} y0={12} y1={sill} />
        </>
      ),
    };
  }
  if (["BEAM", "FOUNDATION_BEAM", "STRIP_FOUNDATION", "PLINTH"].includes(elementClass)) {
    return {
      title: "Peralte: el alto de la sección, de su fondo a la cara de arriba (con la losa si se vacían juntas). Da el concreto, el encofrado y el tarrajeo.",
      body: (
        <>
          {SLAB(8)}
          <rect x={20} y={8} width={16} height={24} fill="none" stroke="currentColor" strokeWidth={1.2} />
          <Dim x={44} y0={8} y1={32} />
        </>
      ),
    };
  }
  if (elementClass === "FOOTING") {
    return {
      title: "Peralte de la zapata: su alto, de la base a la cara de arriba. Da el concreto.",
      body: (
        <>
          <rect x={24} y={4} width={10} height={16} fill="none" stroke="currentColor" strokeWidth={1.2} />
          <rect x={8} y={20} width={42} height={14} fill="none" stroke="currentColor" strokeWidth={1.2} />
          <line x1={2} y1={34} x2={58} y2={34} stroke="currentColor" strokeWidth={0.8} strokeDasharray="3 2" />
          <Dim x={54} y0={20} y1={34} />
        </>
      ),
    };
  }
  if (elementClass === "SLAB") {
    return {
      title: "Espesor de la losa (por ejemplo 0.20 m en una aligerada). Da el concreto.",
      body: (
        <>
          <rect x={4} y={16} width={46} height={10} fill="currentColor" opacity={0.35} />
          <Dim x={55} y0={16} y1={26} />
        </>
      ),
    };
  }
  return {
    title: "Altura del elemento, en metros.",
    body: (
      <>
        <rect x={22} y={8} width={14} height={28} fill="none" stroke="currentColor" strokeWidth={1.2} />
        <Dim x={44} y0={8} y1={36} />
      </>
    ),
  };
}

export function HeightSketch({ elementClass }: { elementClass: string }) {
  const { title, body } = sketchOf(elementClass);
  return (
    <svg viewBox="0 0 64 42" width={48} height={32} role="img" aria-label={title} className="shrink-0 text-subtle" data-height-sketch={elementClass}>
      <title>{title}</title>
      {body}
    </svg>
  );
}

export const heightMeaning = (elementClass: string) => sketchOf(elementClass).title;
