"use client";

import { create } from "zustand";

const chains = new Map<number, Promise<unknown>>();

export const useSaving = create<{ pending: number }>(() => ({ pending: 0 }));

export function enqueue<T>(drawingSetId: number, task: () => Promise<T>): Promise<T> {
  useSaving.setState((s) => ({ pending: s.pending + 1 }));
  const previous = chains.get(drawingSetId) ?? Promise.resolve();
  const next = previous.catch(() => undefined).then(task);
  const settled = next.finally(() => useSaving.setState((s) => ({ pending: Math.max(0, s.pending - 1) })));
  chains.set(drawingSetId, settled.catch(() => undefined));
  return next;
}

type Bundle<T> = { ids: number[]; result: Promise<T> };

const bundles = new Map<string, Bundle<unknown>>();

export function bundle<T>(drawingSetId: number, key: string, ids: number[], run: (ids: number[]) => Promise<T>): Promise<T> {
  const id = `${drawingSetId}:${key}`;
  const waiting = bundles.get(id) as Bundle<T> | undefined;
  if (waiting) {
    for (const e of ids) if (!waiting.ids.includes(e)) waiting.ids.push(e);
    return waiting.result;
  }
  const gathered: Bundle<T> = { ids: [...ids], result: Promise.resolve() as Promise<T> };
  gathered.result = enqueue(drawingSetId, () => {
    bundles.delete(id);
    return run(gathered.ids);
  });
  bundles.set(id, gathered as Bundle<unknown>);
  return gathered.result;
}
