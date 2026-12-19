"use client";

import React, { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { tenantsApi } from "@/lib/api/endpoints";
import { useAuth } from "@/hooks/use-auth";
import { Badge, statusTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";

export default function TenantsPage() {
  const { hasRole } = useAuth();
  const queryClient = useQueryClient();
  const [name, setName] = useState("");
  const [slug, setSlug] = useState("");
  const [error, setError] = useState<string | null>(null);

  const tenantsQuery = useQuery({
    queryKey: ["tenants"],
    queryFn: () => tenantsApi.list("", 0, 50),
    enabled: hasRole("PLATFORM_ADMIN"),
  });

  const createMutation = useMutation({
    mutationFn: () => tenantsApi.create({ name, slug }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["tenants"] });
      setName("");
      setSlug("");
      setError(null);
    },
    onError: (err) => setError(err instanceof Error ? err.message : "Failed to create tenant"),
  });

  if (!hasRole("PLATFORM_ADMIN")) {
    return <ErrorState message="This page is restricted to PLATFORM_ADMIN accounts." />;
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Tenants</h1>
        <p className="text-sm text-muted-foreground">
          Platform-admin management of customer companies
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Create Tenant</CardTitle>
        </CardHeader>
        <CardContent>
          {error && <div className="mb-3"><ErrorState message={error} /></div>}
          <div className="grid gap-3 md:grid-cols-3">
            <Input placeholder="Company name" value={name} onChange={(e) => setName(e.target.value)} />
            <Input placeholder="slug (e.g. acme-india)" value={slug} onChange={(e) => setSlug(e.target.value)} />
            <Button
              disabled={!name.trim() || !slug.trim() || createMutation.isPending}
              onClick={() => createMutation.mutate()}
            >
              <Plus className="h-4 w-4" /> Create Tenant
            </Button>
          </div>
        </CardContent>
      </Card>

      {tenantsQuery.isLoading ? (
        <LoadingState />
      ) : (tenantsQuery.data?.content ?? []).length === 0 ? (
        <EmptyState title="No tenants found" description="Create your first customer tenant above." />
      ) : (
        <Card>
          <CardContent className="p-0 overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="border-b border-border bg-muted/40 text-left text-xs text-muted-foreground">
                <tr>
                  <th className="px-4 py-3 font-medium">Name</th>
                  <th className="px-4 py-3 font-medium">Slug</th>
                  <th className="px-4 py-3 font-medium">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {(tenantsQuery.data?.content ?? []).map((t) => (
                  <tr key={t.id} className="hover:bg-muted/30">
                    <td className="px-4 py-3 font-medium">{t.name}</td>
                    <td className="px-4 py-3 font-mono text-xs text-muted-foreground">{t.slug}</td>
                    <td className="px-4 py-3">
                      <Badge tone={statusTone(t.status)}>{t.status}</Badge>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </CardContent>
        </Card>
      )}
    </div>
  );
}
