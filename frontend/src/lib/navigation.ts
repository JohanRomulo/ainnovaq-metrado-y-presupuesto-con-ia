import {
  BookOpen,
  FileUp,
  FolderKanban,
  Layers,
  LayoutDashboard,
  ListTree,
  Percent,
  UserCog,
  Users,
  type LucideIcon,
} from "lucide-react";

import type { Role } from "@/lib/session";

export type NavItem = { href: string; label: string; icon: LucideIcon; roles: Role[] };

const ALL: Role[] = ["ADMINISTRATOR", "ARCHITECT"];
const ADMIN: Role[] = ["ADMINISTRATOR"];

export const NAVIGATION: { section: string; items: NavItem[] }[] = [
  {
    section: "Principal",
    items: [
      { href: "/", label: "Panel", icon: LayoutDashboard, roles: ALL },
      { href: "/proyectos", label: "Proyectos", icon: FolderKanban, roles: ALL },
      { href: "/clientes", label: "Clientes", icon: Users, roles: ALL },
    ],
  },
  {
    section: "Catálogo",
    items: [
      { href: "/catalogo", label: "Partidas y costos", icon: BookOpen, roles: ALL },
      { href: "/catalogo/importar", label: "Importar suplemento", icon: FileUp, roles: ADMIN },
      { href: "/parametros", label: "Parámetros", icon: Percent, roles: ADMIN },
    ],
  },
  {
    section: "Configuración",
    items: [
      { href: "/capas", label: "Capas y bloques", icon: Layers, roles: ADMIN },
      { href: "/reglas", label: "Reglas", icon: ListTree, roles: ADMIN },
      { href: "/usuarios", label: "Usuarios", icon: UserCog, roles: ADMIN },
    ],
  },
];

export const ROLE_NAMES: Record<Role, string> = { ADMINISTRATOR: "Administrador", ARCHITECT: "Arquitecto" };

export function activeHref(pathname: string): string | undefined {
  return NAVIGATION.flatMap((s) => s.items)
    .map((i) => i.href)
    .filter((href) => (href === "/" ? pathname === "/" : pathname === href || pathname.startsWith(`${href}/`)))
    .sort((a, b) => b.length - a.length)[0];
}
