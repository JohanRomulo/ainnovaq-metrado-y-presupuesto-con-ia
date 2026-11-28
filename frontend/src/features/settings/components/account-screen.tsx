"use client";

import { KeyRound, LoaderCircle, LogOut, Moon, Sun } from "lucide-react";
import { useTheme } from "next-themes";
import { useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import { useSession } from "@/lib/session";

import { Field, toastError } from "../form";
import { initials, ROLES } from "./users-screen";

export function AccountScreen() {
  const { user, logout } = useSession();
  const { resolvedTheme, setTheme } = useTheme();
  return (
    <>
      <TopBar crumbs={["Mi cuenta"]} />
      <Page>
        <PageHeader title="Mi cuenta" />
        <div className="grid grid-cols-2 items-start gap-3.5 max-[900px]:grid-cols-1">
          <section className="rounded-xl border bg-card">
            <div className="border-b px-4 py-3">
              <h2 className="text-[15px] font-semibold">Datos</h2>
            </div>
            <div className="flex flex-col gap-3 p-4">
              <div className="flex items-center gap-3">
                <span className="grid size-11 shrink-0 place-items-center rounded-full border bg-panel text-[15px] font-semibold">{initials(user.name)}</span>
                <div className="min-w-0">
                  <b className="block truncate">{user.name}</b>
                  <span className="block truncate text-subtle">{user.email}</span>
                </div>
                <Badge tone={user.role === "ADMINISTRATOR" ? "violet" : undefined} className="ml-auto">
                  {ROLES[user.role]}
                </Badge>
              </div>
              <Field label="Nombre">
                <Input value={user.name} disabled className="text-foreground" />
              </Field>
              <Field label="Correo" help="El nombre y el correo los cambia el Administrador">
                <Input value={user.email} disabled className="text-foreground" />
              </Field>
              <div className="flex flex-col gap-1 text-xs text-subtle">
                Tema
                <div className="flex gap-1.5">
                  <Button size="sm" variant={resolvedTheme === "dark" ? "secondary" : "outline"} onClick={() => setTheme("dark")}>
                    <Moon />
                    Oscuro
                  </Button>
                  <Button size="sm" variant={resolvedTheme === "light" ? "secondary" : "outline"} onClick={() => setTheme("light")}>
                    <Sun />
                    Claro
                  </Button>
                </div>
              </div>
            </div>
          </section>
          <PasswordCard onLogout={logout} />
        </div>
      </Page>
    </>
  );
}

function PasswordCard({ onLogout }: { onLogout: () => Promise<void> }) {
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const [busy, setBusy] = useState(false);

  const lengthOk = next.length >= 8 && next.length <= 72;
  const problem = !current ? "Escribe tu contraseña actual" : !lengthOk ? "La nueva tiene de 8 a 72 caracteres" : next !== repeat ? "La nueva no coincide al repetirla" : next === current ? "La nueva debe ser distinta de la actual" : null;

  const save = async () => {
    setBusy(true);
    try {
      await unwrap(api.PUT("/api/auth/me/password", { body: { currentPassword: current, newPassword: next } }));
      toast.success("Contraseña cambiada: se cierran tus otras sesiones");
      setCurrent("");
      setNext("");
      setRepeat("");
    } catch (e) {
      toastError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="rounded-xl border bg-card">
      <div className="border-b px-4 py-3">
        <h2 className="text-[15px] font-semibold">Cambiar contraseña</h2>
      </div>
      <form
        className="flex flex-col gap-3 p-4"
        onSubmit={(ev) => {
          ev.preventDefault();
          if (!problem && !busy) void save();
        }}
      >
        <input type="text" autoComplete="username" hidden readOnly />
        <Field label="Contraseña actual">
          <Input type="password" value={current} autoComplete="current-password" className="text-foreground" onChange={(ev) => setCurrent(ev.target.value)} />
        </Field>
        <Field label="Nueva contraseña" help="De 8 a 72 caracteres" error={!!next && !lengthOk}>
          <Input type="password" value={next} autoComplete="new-password" aria-invalid={!!next && !lengthOk} className="text-foreground" onChange={(ev) => setNext(ev.target.value)} />
        </Field>
        <Field label="Repite la nueva" help={repeat && next !== repeat ? "No coincide" : undefined} error>
          <Input type="password" value={repeat} autoComplete="new-password" aria-invalid={!!repeat && next !== repeat} className="text-foreground" onChange={(ev) => setRepeat(ev.target.value)} />
        </Field>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <Button type="button" variant="ghost" className="text-danger" onClick={() => void onLogout()}>
            <LogOut />
            Cerrar sesión
          </Button>
          <Button type="submit" disabled={!!problem || busy} title={problem ?? undefined}>
            {busy ? <LoaderCircle className="animate-spin" /> : <KeyRound />}
            Cambiar contraseña
          </Button>
        </div>
      </form>
    </section>
  );
}
