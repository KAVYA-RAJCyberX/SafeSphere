"use client";

import React, { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ShieldAlert, RefreshCw, PauseCircle, PlayCircle, Search } from "lucide-react";
import { subscriptionsApi } from "@/lib/api/endpoints";
import { useAuth } from "@/hooks/use-auth";
import { Badge, statusTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import type { PlatformTenantOverview, RemoteCommandType } from "@/types";

export default function PlatformAdminPage() {
  const { hasRole } = useAuth();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState("");
  const [stateFilter, setStateFilter] = useState("ALL");
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const canView = hasRole("PLATFORM_ADMIN", "PLATFORM_SUPPORT");
  const isOwner = hasRole("PLATFORM_ADMIN");

  const overviewQuery = useQuery({
    queryKey: ["platform-overview"],
    queryFn: subscriptionsApi.overview,
    enabled: canView,
  });

  const plansQuery = useQuery({
    queryKey: ["subscription-plans"],
    queryFn: subscriptionsApi.listPlans,
    enabled: canView,
  });

  const commandMutation = useMutation({
    mutationFn: async ({
      row,
      commandType,
    }: {
      row: PlatformTenantOverview;
      commandType: RemoteCommandType;
    }) => {
      if (!row.subscriptionId) {
        throw new Error("No subscription linked to this tenant yet.");
      }
      const issued = await subscriptionsApi.issueCommand(row.subscriptionId, {
        commandType,
        reason: `Platform owner action: ${commandType}`,
      });
      return subscriptionsApi.verifyApplyCommand(issued.id, {
        payloadBase64: issued.payloadBase64,
        signatureBase64: issued.signatureBase64,
        algorithm: issued.algorithm,
      });
    },
    onSuccess: (res) => {
      setError(null);
      setFeedback(
        `Signed command ${res.commandType} applied (${res.previousState ?? "—"} -> ${res.newState ?? "—"}).`
      );
      queryClient.invalidateQueries({ queryKey: ["platform-overview"] });
    },
    onError: (err) => {
      setFeedback(null);
      setError(err instanceof Error ? err.message : "Failed to apply command");
    },
  });

  const filtered = useMemo(() => {
    const rows = overviewQuery.data ?? [];
    return rows.filter((r) => {
      const q = search.trim().toLowerCase();
      const matchesQuery =
        !q ||
        r.tenantName.toLowerCase().includes(q) ||
        r.tenantSlug.toLowerCase().includes(q) ||
        (r.installationId ?? "").toLowerCase().includes(q);
      const matchesState =
        stateFilter === "ALL" || r.subscriptionState === stateFilter;
      return matchesQuery && matchesState;
    });
  }, [overviewQuery.data, search, stateFilter]);

  const kpis = useMemo(() => {
    const rows = overviewQuery.data ?? [];
    return {
      totalCustomers: rows.length,
      activeSubs: rows.filter((r) => r.subscriptionState === "ACTIVE").length,
      suspendedSubs: rows.filter((r) => r.subscriptionState === "SUSPENDED").length,
      expiredSubs: rows.filter((r) => r.subscriptionState === "EXPIRED").length,
      onlineEdge: rows.reduce((sum, r) => sum + (r.onlineEdgeDevices ?? 0), 0),
      totalEdge: rows.reduce((sum, r) => sum + (r.totalEdgeDevices ?? 0), 0),
      registeredCameras: rows.reduce((sum, r) => sum + (r.registeredCameras ?? 0), 0),
      maxCameras: rows.reduce((sum, r) => sum + (r.maxCameras ?? 0), 0),
    };
  }, [overviewQuery.data]);

  if (!canView) {
    return (
      <ErrorState message="This page is restricted to PLATFORM_ADMIN and PLATFORM_SUPPORT accounts." />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight flex items-center gap-2">
            <ShieldAlert className="h-6 w-6 text-primary" />
            Platform Subscription & Remote Management
          </h1>
          <p className="text-sm text-muted-foreground">
            Manage customer subscriptions with signed, replay-protected commands. No camera credentials or licence secrets are displayed here.
          </p>
        </div>
        <Button
          variant="outline"
          size="sm"
          onClick={() => queryClient.invalidateQueries({ queryKey: ["platform-overview"] })}
        >
          <RefreshCw className="h-4 w-4" /> Refresh
        </Button>
      </div>

      <Card className="border-amber-500/30 bg-amber-500/5">
        <CardContent className="py-3 text-xs text-muted-foreground">
          <strong>Safety notice:</strong> Suspending a subscription never disables certified fire alarms, emergency systems, or customer cameras, and never deletes incidents or evidence data.
        </CardContent>
      </Card>

      {feedback && (
        <div className="rounded-md border border-emerald-500/40 bg-emerald-500/10 px-4 py-2 text-sm">
          {feedback}
        </div>
      )}
      {error && <ErrorState message={error} />}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardHeader className="pb-1">
            <CardTitle className="text-xs font-medium text-muted-foreground">Customers</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold">{kpis.totalCustomers}</p>
            <p className="text-xs text-muted-foreground">
              {kpis.activeSubs} active · {kpis.suspendedSubs} suspended · {kpis.expiredSubs} expired
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader className="pb-1">
            <CardTitle className="text-xs font-medium text-muted-foreground">Edge Installations</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold">
              {kpis.onlineEdge} / {kpis.totalEdge}
            </p>
            <p className="text-xs text-muted-foreground">Online / registered edge servers</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader className="pb-1">
            <CardTitle className="text-xs font-medium text-muted-foreground">Camera Usage</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold">
              {kpis.registeredCameras} / {kpis.maxCameras}
            </p>
            <p className="text-xs text-muted-foreground">Registered vs licensed capacity</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader className="pb-1">
            <CardTitle className="text-xs font-medium text-muted-foreground">Configured Plans</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold">{(plansQuery.data ?? []).length}</p>
            <p className="text-xs text-muted-foreground">Active commercial tiers</p>
          </CardContent>
        </Card>
      </div>

      <div className="grid gap-3 md:grid-cols-3">
        <div className="relative md:col-span-2">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" />
          <Input
            className="pl-9"
            placeholder="Search customer name, slug, or installation ID..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </div>
        <select
          className="h-9 rounded-md border border-input bg-background px-3 text-sm"
          value={stateFilter}
          onChange={(e) => setStateFilter(e.target.value)}
        >
          <option value="ALL">All States</option>
          <option value="ACTIVE">ACTIVE</option>
          <option value="PAYMENT_PENDING">PAYMENT_PENDING</option>
          <option value="GRACE_PERIOD">GRACE_PERIOD</option>
          <option value="SUSPENDED">SUSPENDED</option>
          <option value="EXPIRED">EXPIRED</option>
          <option value="REACTIVATION_REQUIRED">REACTIVATION_REQUIRED</option>
          <option value="NONE">NONE</option>
        </select>
      </div>

      {overviewQuery.isLoading ? (
        <LoadingState />
      ) : filtered.length === 0 ? (
        <EmptyState
          title="No matching customer installations"
          description="Create a tenant and subscription via the API to manage it here."
        />
      ) : (
        <Card>
          <CardContent className="p-0 overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="border-b border-border bg-muted/40 text-left text-xs text-muted-foreground">
                <tr>
                  <th className="px-4 py-3 font-medium">Customer</th>
                  <th className="px-4 py-3 font-medium">Installation ID</th>
                  <th className="px-4 py-3 font-medium">State</th>
                  <th className="px-4 py-3 font-medium">Cameras</th>
                  <th className="px-4 py-3 font-medium">Edge / Version</th>
                  <th className="px-4 py-3 font-medium">Modules</th>
                  <th className="px-4 py-3 font-medium">Expiry</th>
                  {isOwner && <th className="px-4 py-3 font-medium">Signed Actions</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {filtered.map((row) => (
                  <tr key={row.tenantId} className="hover:bg-muted/30">
                    <td className="px-4 py-3">
                      <div className="font-medium">{row.tenantName}</div>
                      <div className="font-mono text-xs text-muted-foreground">{row.tenantSlug}</div>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">
                      {row.installationId ?? "—"}
                    </td>
                    <td className="px-4 py-3">
                      <Badge tone={statusTone(row.subscriptionState)}>
                        {row.subscriptionState}
                      </Badge>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">
                      {row.registeredCameras} / {row.maxCameras}
                    </td>
                    <td className="px-4 py-3 text-xs">
                      <div className="font-mono">
                        {row.onlineEdgeDevices}/{row.totalEdgeDevices} online
                      </div>
                      <div className="text-[11px] text-muted-foreground">
                        {row.softwareVersion ?? "v—"}
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap gap-1">
                        {row.enabledModules.length > 0 ? (
                          row.enabledModules.map((m) => (
                            <Badge key={m} tone="info">{m}</Badge>
                          ))
                        ) : (
                          <span className="text-xs text-muted-foreground">—</span>
                        )}
                      </div>
                    </td>
                    <td className="px-4 py-3 text-xs">
                      {row.expiryDate ?? "—"}
                    </td>
                    {isOwner && (
                      <td className="px-4 py-3">
                        {row.subscriptionId ? (
                          <div className="flex items-center gap-2">
                            {row.subscriptionState !== "SUSPENDED" ? (
                              <Button
                                size="sm"
                                variant="outline"
                                disabled={commandMutation.isPending}
                                onClick={() =>
                                  commandMutation.mutate({ row, commandType: "SUSPEND" })
                                }
                              >
                                <PauseCircle className="h-3.5 w-3.5" /> Suspend
                              </Button>
                            ) : (
                              <Button
                                size="sm"
                                variant="outline"
                                disabled={commandMutation.isPending}
                                onClick={() =>
                                  commandMutation.mutate({ row, commandType: "REACTIVATE" })
                                }
                              >
                                <PlayCircle className="h-3.5 w-3.5" /> Reactivate
                              </Button>
                            )}
                          </div>
                        ) : (
                          <span className="text-xs text-muted-foreground">No subscription</span>
                        )}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle className="text-base">Configured Subscription Plans</CardTitle>
        </CardHeader>
        <CardContent>
          {(plansQuery.data ?? []).length === 0 ? (
            <p className="text-xs text-muted-foreground">No plans configured.</p>
          ) : (
            <div className="grid gap-3 md:grid-cols-3">
              {(plansQuery.data ?? []).map((plan) => (
                <div
                  key={plan.id}
                  className="rounded-md border border-border p-3 text-xs space-y-1"
                >
                  <div className="flex items-center justify-between">
                    <span className="font-semibold">{plan.name}</span>
                    <Badge tone="info">{plan.billingTerm}</Badge>
                  </div>
                  <div className="text-muted-foreground">
                    Up to {plan.maxCameras} cameras · {plan.maxSites} sites · {plan.maxUsers} users
                  </div>
                  <div className="text-muted-foreground">
                    {plan.evidenceStorageGb} GB storage · {plan.retentionDays} days retention · {plan.supportLevel}
                  </div>
                </div>
              ))}
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
