const two = new Intl.NumberFormat("es-PE", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const four = new Intl.NumberFormat("es-PE", { minimumFractionDigits: 2, maximumFractionDigits: 4 });
const soles = new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN", minimumFractionDigits: 2 });

export const n2 = (x: number | null | undefined) => (x == null ? "—" : two.format(x));
export const n4 = (x: number | null | undefined) => (x == null ? "—" : four.format(x));
export const money = (x: number | null | undefined) => (x == null ? "—" : soles.format(x));
