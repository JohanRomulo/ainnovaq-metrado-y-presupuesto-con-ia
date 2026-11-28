import { toast } from "sonner";

import { api, ApiError, unwrap } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";

export async function generateBudget(takeoffId: number, go: (path: string) => void): Promise<boolean> {
  try {
    const created = await unwrap(api.POST("/api/takeoffs/{id}/budget", { params: { path: { id: takeoffId } } }));
    if (created.id != null) go(`/presupuestos/${created.id}`);
    return true;
  } catch (e) {
    if (e instanceof ApiError && e.code === "MISSING_UNIT_COSTS") {
      go(`/presupuestos/nuevo?metrado=${takeoffId}`);
      return false;
    }
    toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    return false;
  }
}
