import { ApiError, csrfToken } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";

export type PreparedFile = {
  key: string;
  name: string;
  size: number;
  blob: Blob | null;
  hash: string | null;
  state: "preparing" | "ready" | "error";
  error?: string;
};

const GZIP_MAGIC = [0x1f, 0x8b];

export const acceptedName = (name: string) => /\.dxf(\.gz)?$/i.test(name);

async function isGzip(file: File): Promise<boolean> {
  const head = new Uint8Array(await file.slice(0, 2).arrayBuffer());
  return head[0] === GZIP_MAGIC[0] && head[1] === GZIP_MAGIC[1];
}

const streamBuffer = (stream: ReadableStream<Uint8Array>) => new Response(stream).arrayBuffer();

const hex = (buffer: ArrayBuffer) => [...new Uint8Array(buffer)].map((b) => b.toString(16).padStart(2, "0")).join("");

export async function prepare(file: File): Promise<Pick<PreparedFile, "size" | "blob" | "hash">> {
  let dxf: ArrayBuffer;
  let blob: Blob;
  if (await isGzip(file)) {
    dxf = await streamBuffer(file.stream().pipeThrough(new DecompressionStream("gzip")));
    blob = file;
  } else {
    dxf = await file.arrayBuffer();
    blob = new Blob([await streamBuffer(new Blob([dxf]).stream().pipeThrough(new CompressionStream("gzip")))], { type: "application/gzip" });
  }
  const hash = hex(await crypto.subtle.digest("SHA-256", dxf));
  return { size: dxf.byteLength, blob, hash };
}

export type DrawingSetDetails = components["schemas"]["DrawingSetDetails"];

export async function upload(
  projectId: number,
  files: PreparedFile[],
  description: string,
  onProgress: (fraction: number) => void,
): Promise<DrawingSetDetails> {
  const form = new FormData();
  for (const f of files) form.append("files", f.blob!, f.name);
  const token = await csrfToken();
  const url = `/api/projects/${projectId}/drawing-sets${description.trim() ? `?description=${encodeURIComponent(description.trim())}` : ""}`;
  return new Promise((resolve, reject) => {
    const request = new XMLHttpRequest();
    request.open("POST", url);
    request.withCredentials = true;
    if (token) request.setRequestHeader("X-XSRF-TOKEN", token);
    request.upload.onprogress = (ev) => ev.lengthComputable && onProgress(ev.loaded / ev.total);
    request.onerror = () => reject(new ApiError(0, "NETWORK"));
    request.onload = () => {
      let body: Record<string, unknown> = {};
      try {
        body = JSON.parse(request.responseText || "{}");
      } catch {
      }
      if (request.status >= 200 && request.status < 300) resolve(body as DrawingSetDetails);
      else reject(new ApiError(request.status, (body.code as string | undefined) ?? (request.status === 413 ? "FILE_TOO_LARGE" : undefined), body));
    };
    request.send(form);
  });
}

export const size = (bytes: number) => (bytes >= 1048576 ? `${(bytes / 1048576).toFixed(1).replace(".", ",")} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`);
