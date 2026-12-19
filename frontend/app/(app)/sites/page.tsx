"use client";

import React, { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Plus } from "lucide-react";
import { sitesApi } from "@/lib/api/endpoints";
import { useAuth } from "@/hooks/use-auth";
import { Badge, statusTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";

const siteSchema = z.object({
  name: z.string().min(2, "Site name is required"),
  location: z.string().optional(),
  timezone: z.string().default("Asia/Kolkata"),
});

type SiteFormValues = z.infer<typeof siteSchema>;

export default function SitesPage() {
  const { hasRole } = useAuth();
  const canCreate = hasRole("PLATFORM_ADMIN", "TENANT_ADMIN");
  const queryClient = useQueryClient();
  const [formError, setFormError] = useState<string | null>(null);

  const sitesQuery = useQuery({
    queryKey: ["sites"],
    queryFn: () => sitesApi.list("", 0, 50),
  });

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<SiteFormValues>({
    resolver: zodResolver(siteSchema),
    defaultValues: { timezone: "Asia/Kolkata" },
  });

  const createMutation = useMutation({
    mutationFn: sitesApi.create,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["sites"] });
      reset({ name: "", location: "", timezone: "Asia/Kolkata" });
      setFormError(null);
    },
    onError: (err) => {
      setFormError(err instanceof Error ? err.message : "Failed to create site");
    },
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Sites</h1>
        <p className="text-sm text-muted-foreground">
          Manage factory and warehouse locations
        </p>
      </div>

      {canCreate && (
        <Card>
          <CardHeader>
            <CardTitle>Add Site</CardTitle>
          </CardHeader>
          <CardContent>
            {formError && <div className="mb-3"><ErrorState message={formError} /></div>}
            <form
              onSubmit={handleSubmit((v) => createMutation.mutate(v))}
              className="grid gap-3 md:grid-cols-4"
            >
              <div>
                <Input placeholder="Site name (e.g. Pune Plant)" {...register("name")} />
                {errors.name && (
                  <p className="mt-1 text-xs text-safety-critical">{errors.name.message}</p>
                )}
              </div>
              <Input placeholder="Location" {...register("location")} />
              <Input placeholder="Timezone" {...register("timezone")} />
              <Button type="submit" disabled={createMutation.isPending}>
                <Plus className="h-4 w-4" />
                {createMutation.isPending ? "Saving..." : "Create Site"}
              </Button>
            </form>
          </CardContent>
        </Card>
      )}

      {sitesQuery.error && (
        <ErrorState
          message={sitesQuery.error instanceof Error ? sitesQuery.error.message : "Failed to load sites"}
        />
      )}

      {sitesQuery.isLoading ? (
        <LoadingState />
      ) : (sitesQuery.data?.content ?? []).length === 0 ? (
        <EmptyState
          title="No sites yet"
          description="Create your first factory or warehouse site above."
        />
      ) : (
        <Card>
          <CardContent className="p-0 overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="border-b border-border bg-muted/40 text-left text-xs text-muted-foreground">
                <tr>
                  <th className="px-4 py-3 font-medium">Name</th>
                  <th className="px-4 py-3 font-medium">Location</th>
                  <th className="px-4 py-3 font-medium">Timezone</th>
                  <th className="px-4 py-3 font-medium">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {(sitesQuery.data?.content ?? []).map((site) => (
                  <tr key={site.id} className="hover:bg-muted/30">
                    <td className="px-4 py-3 font-medium">{site.name}</td>
                    <td className="px-4 py-3 text-muted-foreground">{site.location || "—"}</td>
                    <td className="px-4 py-3 text-muted-foreground">{site.timezone}</td>
                    <td className="px-4 py-3">
                      <Badge tone={statusTone(site.status)}>{site.status}</Badge>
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
