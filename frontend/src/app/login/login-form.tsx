"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useQueryClient } from "@tanstack/react-query";
import { Clock, OctagonAlert } from "lucide-react";
import { useRouter, useSearchParams } from "next/navigation";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { z } from "zod";

import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";
import { ME_QUERY } from "@/lib/session";

const schema = z.object({
  email: z.string().trim().min(1, "Ingresa tu correo."),
  password: z.string().min(1, "Ingresa tu contraseña."),
});

function safeNext(next: string | null): string {
  return next && next.startsWith("/") && !next.startsWith("//") ? next : "/";
}

export function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const queryClient = useQueryClient();
  const [error, setError] = useState<string | null>(null);
  const form = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema), defaultValues: { email: "", password: "" } });

  const submit = form.handleSubmit(async (values) => {
    setError(null);
    try {
      await unwrap(api.POST("/api/auth/login", { body: values }));
      await queryClient.invalidateQueries({ queryKey: ME_QUERY });
      router.replace(safeNext(params.get("next")));
    } catch (e) {
      setError(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
    }
  });

  const { errors, isSubmitting } = form.formState;
  return (
    <form onSubmit={submit} className="flex w-full max-w-[380px] flex-col gap-3.5" noValidate>
      <div>
        <h1 className="text-xl font-semibold tracking-tight">Iniciar sesión</h1>
        <p className="mt-1.5 text-subtle">Con el correo y la contraseña que te dio el Administrador.</p>
      </div>
      {error && <Notice tone="error" icon={OctagonAlert}>{error}</Notice>}
      {!error && params.get("expirada") && (
        <Notice tone="info" icon={Clock}>Tu sesión expiró. Vuelve a iniciar sesión para seguir donde estabas.</Notice>
      )}
      <div className="flex flex-col gap-1">
        <Label htmlFor="email" className="text-[11.5px] text-muted-foreground">Correo</Label>
        <Input id="email" placeholder="nombre@ainnovaq.example" autoComplete="username" aria-invalid={!!errors.email} {...form.register("email")} />
        {errors.email && <span className="text-xs text-danger">{errors.email.message}</span>}
      </div>
      <div className="flex flex-col gap-1">
        <Label htmlFor="password" className="text-[11.5px] text-muted-foreground">Contraseña</Label>
        <Input id="password" type="password" autoComplete="current-password" aria-invalid={!!errors.password} {...form.register("password")} />
        {errors.password && <span className="text-xs text-danger">{errors.password.message}</span>}
      </div>
      <Button type="submit" className="h-9" disabled={isSubmitting}>
        {isSubmitting ? "Entrando…" : "Entrar"}
      </Button>
      <p className="text-xs text-subtle">¿Olvidaste la contraseña? Pídele al Administrador que la restablezca.</p>
    </form>
  );
}
