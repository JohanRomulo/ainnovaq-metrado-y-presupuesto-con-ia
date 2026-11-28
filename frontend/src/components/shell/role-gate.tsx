"use client";

import { ShieldOff } from "lucide-react";

import { Notice } from "@/components/notice";
import { errorMessage } from "@/lib/messages";
import { type Role, useSession } from "@/lib/session";

export function RoleGate({ roles, children }: { roles: Role[]; children: React.ReactNode }) {
  const { user } = useSession();
  if (!roles.includes(user.role)) {
    return (
      <Notice tone="error" icon={ShieldOff}>
        {errorMessage("FORBIDDEN")}
      </Notice>
    );
  }
  return children;
}
