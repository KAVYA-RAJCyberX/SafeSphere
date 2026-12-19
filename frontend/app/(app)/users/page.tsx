"use client";

import { useAuth } from "@/hooks/use-auth";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";

export default function UsersPage() {
  const { user } = useAuth();

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Users & Roles</h1>
        <p className="text-sm text-muted-foreground">
          Role-based access control for your tenant
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Current Signed-In User</CardTitle>
        </CardHeader>
        <CardContent className="flex flex-wrap items-center justify-between gap-4 text-sm">
          <div>
            <p className="font-medium">{user?.email ?? "—"}</p>
            <p className="font-mono text-xs text-muted-foreground">Tenant ID: {user?.tenantId ?? "—"}</p>
          </div>
          <Badge tone="info">{user?.role ?? "—"}</Badge>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>Role Matrix</CardTitle>
        </CardHeader>
        <CardContent className="text-xs text-muted-foreground space-y-1">
          <p><strong className="text-foreground">PLATFORM_ADMIN:</strong> Manage tenants, first tenant admins, and licences.</p>
          <p><strong className="text-foreground">TENANT_ADMIN:</strong> Manage sites, cameras, zones, and view tenant licences.</p>
          <p><strong className="text-foreground">SITE_MANAGER:</strong> Manage cameras, zones, and respond to escalated incidents.</p>
          <p><strong className="text-foreground">SAFETY_OFFICER:</strong> Acknowledge, resolve, and mark false-positive incidents.</p>
          <p><strong className="text-foreground">VIEWER:</strong> Read-only dashboard, incidents, and reports.</p>
        </CardContent>
      </Card>
    </div>
  );
}
