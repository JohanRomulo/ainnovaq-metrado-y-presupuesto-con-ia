import type { Metadata } from "next";
import Image from "next/image";
import { Suspense } from "react";

import { ThemeToggle } from "@/components/theme-toggle";

import { LoginForm } from "./login-form";

export const metadata: Metadata = { title: "Iniciar sesión · AINNOVAQ" };

export default function LoginPage() {
  return (
    <div className="grid min-h-screen grid-cols-1 min-[860px]:grid-cols-2">
      <aside className="hidden flex-col justify-between border-r bg-panel p-10 min-[860px]:flex">
        <Brand />
        <p className="max-w-[440px] text-[22px] leading-snug font-semibold tracking-tight">
          Del plano DXF al metrado y al presupuesto, con la IA haciendo lo repetitivo y el arquitecto revisando.
        </p>
        <span className="text-xs text-subtle">AINNOVAQ · uso interno</span>
      </aside>
      <main className="relative grid place-items-center p-6">
        <div className="absolute top-4 right-4">
          <ThemeToggle />
        </div>
        <Suspense>
          <LoginForm />
        </Suspense>
      </main>
    </div>
  );
}

function Brand() {
  return (
    <div className="flex items-center gap-2.5">
      <Image src="/logo-white.png" alt="" width={42} height={42} className="hidden dark:block" priority />
      <Image src="/logo-black.png" alt="" width={42} height={42} className="dark:hidden" priority />
      <div>
        <b className="block text-[15px]">AINNOVAQ</b>
        <small className="text-[11.5px] text-subtle">Metrados y presupuestos</small>
      </div>
    </div>
  );
}
