"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { LoaderCircle, Pencil, UserPlus } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { Badge } from "@/components/badge";
import { Notice } from "@/components/notice";
import { RoleGate } from "@/components/shell/role-gate";
import { Page, PageHeader, TopBar } from "@/components/shell/top-bar";
import { Button } from "@/components/ui/button";
import { Dialog, DialogBody, DialogClose, DialogContent, DialogFooter, DialogHeader } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { errorMessage } from "@/lib/messages";
import { ME_QUERY, type Role, useSession } from "@/lib/session";

import { Field, selectClass, Switch, toastError } from "../form";

type User = components["schemas"]["UserResponse"];

export const ROLES: Record<Role, string> = { ADMINISTRATOR: "Administrador", ARCHITECT: "Arquitecto" };
const KEY = ["users"];

export const initials = (name: string) =>
  name
    .split(" ")
    .filter(Boolean)
    .map((x) => x[0])
    .slice(0, 2)
    .join("")
    .toUpperCase();

export function UsersScreen() {
  const queryClient = useQueryClient();
  const { user: me } = useSession();
  const users = useQuery({ queryKey: KEY, queryFn: () => unwrap(api.GET("/api/users")) });
  const [editing, setEditing] = useState<User | "new" | null>(null);
  const list = [...(users.data ?? [])].sort((a, b) => Number(b.active) - Number(a.active) || (a.name ?? "").localeCompare(b.name ?? ""));

  const toggle = async (u: User, on: boolean) => {
    try {
      const path = { params: { path: { id: u.id! } } };
      await unwrap(on ? api.POST("/api/users/{id}/activate", path) : api.POST("/api/users/{id}/deactivate", path));
      toast.success(on ? "Usuario activado" : "Usuario desactivado: ya no puede iniciar sesión");
      await Promise.all([queryClient.invalidateQueries({ queryKey: KEY }), queryClient.invalidateQueries({ queryKey: ["users-active"] })]);
    } catch (e) {
      toastError(e);
    }
  };

  return (
    <>
      <TopBar crumbs={["Configuración", "Usuarios"]} />
      <Page>
        <RoleGate roles={["ADMINISTRATOR"]}>
          <PageHeader
            title="Usuarios"
            text="Solo el Administrador crea usuarios y cambia roles."
            actions={
              <Button onClick={() => setEditing("new")}>
                <UserPlus />
                Nuevo usuario
              </Button>
            }
          />
          {users.isError && <Notice tone="error">{errorMessage(undefined)}</Notice>}
          <div className="overflow-x-auto rounded-xl border bg-card">
            <table className="data-table min-w-[640px] text-[13px]">
              <thead>
                <tr>
                  <th>Nombre</th>
                  <th>Correo</th>
                  <th>Rol</th>
                  <th>Activo</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {list.map((u) => {
                  const self = u.id === me.id;
                  return (
                    <tr key={u.id} className={u.active ? undefined : "text-subtle"}>
                      <td>
                        <span className="inline-flex items-center gap-2.5">
                          <span className="grid size-7 shrink-0 place-items-center rounded-full border bg-panel text-[11px] font-semibold">{initials(u.name ?? "")}</span>
                          <b>{u.name}</b>
                          {self && <span className="text-xs text-subtle">(tú)</span>}
                        </span>
                      </td>
                      <td className="break-all">{u.email}</td>
                      <td>
                        <Badge tone={u.role === "ADMINISTRATOR" ? "violet" : undefined}>{ROLES[u.role ?? "ARCHITECT"]}</Badge>
                      </td>
                      <td>
                        <Switch
                          on={!!u.active}
                          disabled={self}
                          title={self ? "No puedes desactivarte a ti mismo" : u.active ? "Desactivar" : "Activar"}
                          onChange={(on) => void toggle(u, on)}
                        />
                      </td>
                      <td className="num">
                        <Button variant="ghost" size="icon-xs" title="Editar" onClick={() => setEditing(u)}>
                          <Pencil />
                        </Button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </RoleGate>
      </Page>
      {editing && <UserDialog user={editing === "new" ? undefined : editing} self={editing !== "new" && editing.id === me.id} onClose={() => setEditing(null)} />}
    </>
  );
}

function UserDialog({ user, self, onClose }: { user?: User; self: boolean; onClose: () => void }) {
  const queryClient = useQueryClient();
  const [name, setName] = useState(user?.name ?? "");
  const [email, setEmail] = useState(user?.email ?? "");
  const [role, setRole] = useState<Role>(user?.role ?? "ARCHITECT");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);

  const emailOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim());
  const passwordOk = (!user && password.length >= 8 && password.length <= 72) || (user && (password === "" || (password.length >= 8 && password.length <= 72)));
  const problem = !name.trim() ? "Escribe el nombre" : !emailOk ? "El correo no es válido" : !passwordOk ? "La contraseña tiene de 8 a 72 caracteres" : null;

  const save = async () => {
    setBusy(true);
    try {
      const body = { name: name.trim(), email: email.trim(), role, password: password || undefined };
      if (user) await unwrap(api.PUT("/api/users/{id}", { params: { path: { id: user.id! } }, body }));
      else await unwrap(api.POST("/api/users", { body: { ...body, password } }));
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: KEY }),
        queryClient.invalidateQueries({ queryKey: ["users-active"] }),
        self && queryClient.invalidateQueries({ queryKey: ME_QUERY }),
      ]);
      toast.success(user ? (password ? "Usuario guardado: sus otras sesiones se cierran" : "Usuario guardado") : "Usuario creado");
      onClose();
    } catch (e) {
      toastError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader title={user ? "Editar usuario" : "Nuevo usuario"} />
        <DialogBody>
          <Field label="Nombre">
            <Input autoFocus value={name} maxLength={150} className="text-foreground" onChange={(ev) => setName(ev.target.value)} />
          </Field>
          <Field label="Correo" help={email.trim() && !emailOk ? "El correo no es válido" : undefined} error>
            <Input value={email} maxLength={254} autoComplete="off" aria-invalid={!!email.trim() && !emailOk} className="text-foreground" onChange={(ev) => setEmail(ev.target.value)} />
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Rol" help={self ? "No puedes cambiar tu propio rol" : undefined}>
              <select className={selectClass} value={role} disabled={self} onChange={(ev) => setRole(ev.target.value as Role)}>
                <option value="ARCHITECT">Arquitecto</option>
                <option value="ADMINISTRATOR">Administrador</option>
              </select>
            </Field>
            <Field label={user ? "Nueva contraseña" : "Contraseña inicial"} help={user ? "Vacía, no cambia; de 8 a 72 caracteres" : "De 8 a 72 caracteres"}>
              <Input type="password" value={password} autoComplete="new-password" aria-invalid={!!password && !passwordOk} className="text-foreground" onChange={(ev) => setPassword(ev.target.value)} />
            </Field>
          </div>
        </DialogBody>
        <DialogFooter>
          {problem && <span className="mr-auto self-center text-xs text-subtle">{problem}</span>}
          <DialogClose asChild>
            <Button variant="outline">Cancelar</Button>
          </DialogClose>
          <Button disabled={!!problem || busy} onClick={() => void save()}>
            {busy && <LoaderCircle className="animate-spin" />}
            {user ? "Guardar" : "Crear usuario"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
