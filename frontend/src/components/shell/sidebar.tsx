"use client";

import { ChevronsUpDown, LogOut, UserRound } from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { usePathname } from "next/navigation";

import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { activeHref, NAVIGATION, ROLE_NAMES } from "@/lib/navigation";
import { useSession } from "@/lib/session";
import { cn } from "@/lib/utils";

function initials(name: string): string {
  const parts = name.trim().split(/\s+/);
  return ((parts[0]?.[0] ?? "") + (parts[1]?.[0] ?? parts[0]?.[1] ?? "")).toUpperCase();
}

export function Sidebar() {
  const pathname = usePathname();
  const { user, logout } = useSession();
  const active = activeHref(pathname);
  return (
    <nav aria-label="Menú principal" className="flex min-h-0 flex-col overflow-y-auto border-r bg-panel px-3 py-4 max-[900px]:px-2">
      <Link href="/" className="flex items-center gap-2.5 px-2 pt-1 pb-[18px]">
        <Image src="/logo-white.png" alt="" width={34} height={34} className="hidden dark:block" priority />
        <Image src="/logo-black.png" alt="" width={34} height={34} className="dark:hidden" priority />
        <span className="min-w-0 max-[900px]:hidden">
          <b className="block text-[15px] tracking-[.01em]">AINNOVAQ</b>
          <small className="text-[11.5px] text-subtle">Metrados y presupuestos</small>
        </span>
      </Link>
      {NAVIGATION.map(({ section, items }) => {
        const visible = items.filter((i) => i.roles.includes(user.role));
        if (visible.length === 0) return null;
        return (
          <div key={section}>
            <div className="mx-2 mt-3.5 mb-1.5 text-[11px] font-semibold tracking-[.07em] text-subtle uppercase max-[900px]:mx-0 max-[900px]:h-px max-[900px]:overflow-hidden max-[900px]:bg-border max-[900px]:text-transparent">{section}</div>
            {visible.map(({ href, label, icon: Icon }) => (
              <Link
                key={href}
                href={href}
                title={label}
                aria-current={href === active ? "page" : undefined}
                className={cn(
                  "flex h-[34px] items-center gap-2.5 rounded-sm border border-transparent px-2.5 font-medium text-muted-foreground hover:bg-elevated hover:text-foreground max-[900px]:justify-center max-[900px]:px-0",
                  href === active && "border-border bg-elevated text-foreground",
                )}
              >
                <Icon />
                <span className="truncate max-[900px]:hidden">{label}</span>
              </Link>
            ))}
          </div>
        );
      })}
      <DropdownMenu>
        <DropdownMenuTrigger className="mt-auto flex items-center gap-2.5 border-t px-2 pt-3 pb-1 text-left outline-none max-[900px]:justify-center max-[900px]:px-0" title="Mi cuenta">
          <span className="grid size-[30px] shrink-0 place-items-center rounded-full border bg-elevated text-xs font-semibold">
            {initials(user.name)}
          </span>
          <span className="min-w-0 flex-1 max-[900px]:hidden">
            <b className="block truncate text-[13px]">{user.name}</b>
            <small className="block truncate text-subtle">{ROLE_NAMES[user.role]}</small>
          </span>
          <ChevronsUpDown className="text-subtle max-[900px]:hidden" />
        </DropdownMenuTrigger>
        <DropdownMenuContent side="top" align="start" className="w-56">
          <DropdownMenuLabel className="truncate font-normal text-muted-foreground">{user.email}</DropdownMenuLabel>
          <DropdownMenuSeparator />
          <DropdownMenuItem asChild>
            <Link href="/cuenta">
              <UserRound />
              Mi cuenta
            </Link>
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => void logout()}>
            <LogOut />
            Cerrar sesión
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
    </nav>
  );
}
