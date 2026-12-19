"use client";

import React from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useTheme } from "next-themes";
import {
  AlertTriangle,
  Building2,
  Camera,
  Factory,
  FileBarChart2,
  KeyRound,
  LayoutDashboard,
  LogOut,
  Moon,
  Settings,
  ShieldAlert,
  Sun,
  Users,
  Video,
} from "lucide-react";
import { useAuth } from "@/hooks/use-auth";
import { cn } from "@/lib/utils";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import type { Role } from "@/types";

interface NavItem {
  label: string;
  href: string;
  icon: React.ComponentType<{ className?: string }>;
  roles?: Role[];
}

const NAV_ITEMS: NavItem[] = [
  { label: "Dashboard", href: "/dashboard", icon: LayoutDashboard },
  { label: "Live Cameras", href: "/live-cameras", icon: Video },
  { label: "Incidents", href: "/incidents", icon: AlertTriangle },
  { label: "Reports", href: "/reports", icon: FileBarChart2 },
  { label: "Sites", href: "/sites", icon: Factory },
  { label: "Cameras", href: "/cameras", icon: Camera },
  {
    label: "Users",
    href: "/users",
    icon: Users,
    roles: ["PLATFORM_ADMIN", "TENANT_ADMIN"],
  },
  {
    label: "Licence",
    href: "/licence",
    icon: KeyRound,
    roles: ["PLATFORM_ADMIN", "TENANT_ADMIN"],
  },
  {
    label: "Tenants",
    href: "/tenants",
    icon: Building2,
    roles: ["PLATFORM_ADMIN"],
  },
  {
    label: "Platform Admin",
    href: "/platform-admin",
    icon: ShieldAlert,
    roles: ["PLATFORM_ADMIN", "PLATFORM_SUPPORT"],
  },
  { label: "Settings", href: "/settings", icon: Settings },
];

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const { theme, setTheme } = useTheme();
  const { user, logout, hasRole } = useAuth();

  const visibleItems = NAV_ITEMS.filter(
    (item) => !item.roles || (user && hasRole(...item.roles))
  );

  async function handleLogout() {
    await logout();
    router.replace("/login");
  }

  return (
    <div className="flex min-h-screen bg-background text-foreground">
      <aside className="sticky top-0 flex h-screen w-60 shrink-0 flex-col border-r border-border bg-card">
        <div className="flex items-center gap-2 border-b border-border px-4 py-4">
          <ShieldAlert className="h-6 w-6 text-safety-critical" />
          <div>
            <p className="text-sm font-bold leading-tight">SafeSphere AI</p>
            <p className="text-[11px] text-muted-foreground">Advisory Safety Layer</p>
          </div>
        </div>

        <nav className="flex-1 space-y-1 overflow-y-auto p-3">
          {visibleItems.map((item) => {
            const Icon = item.icon;
            const active =
              pathname === item.href || pathname.startsWith(`${item.href}/`);
            return (
              <Link
                key={item.href}
                href={item.href}
                className={cn(
                  "flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium transition-colors",
                  active
                    ? "bg-primary/10 text-primary"
                    : "text-muted-foreground hover:bg-muted hover:text-foreground"
                )}
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span>{item.label}</span>
              </Link>
            );
          })}
        </nav>

        <div className="border-t border-border p-3 space-y-2">
          <div className="rounded-md bg-muted/60 px-3 py-2">
            <p className="truncate text-xs font-medium">{user?.email ?? "—"}</p>
            <Badge tone="info" className="mt-1">
              {user?.role ?? "GUEST"}
            </Badge>
          </div>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              className="flex-1"
              onClick={() => setTheme(theme === "dark" ? "light" : "dark")}
              aria-label="Toggle theme"
            >
              {theme === "dark" ? (
                <>
                  <Sun className="h-3.5 w-3.5" /> Light
                </>
              ) : (
                <>
                  <Moon className="h-3.5 w-3.5" /> Dark
                </>
              )}
            </Button>
            <Button variant="ghost" size="sm" onClick={handleLogout} aria-label="Logout">
              <LogOut className="h-3.5 w-3.5" />
            </Button>
          </div>
        </div>
      </aside>

      <div className="flex flex-1 flex-col min-w-0">
        <header className="sticky top-0 z-10 flex h-14 items-center justify-between border-b border-border bg-card/80 px-6 backdrop-blur">
          <div className="text-xs text-muted-foreground">
            Advisory software only — does not replace certified safety or fire systems.
          </div>
          <Badge tone="ok">Connected</Badge>
        </header>
        <main className="flex-1 p-6 overflow-x-hidden">{children}</main>
      </div>
    </div>
  );
}
