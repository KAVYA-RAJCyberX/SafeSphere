"use client";

import React, { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, Flag, ShieldCheck } from "lucide-react";
import { incidentsApi } from "@/lib/api/endpoints";
import { useAuth } from "@/hooks/use-auth";
import { formatDateTime } from "@/lib/utils";
import type { Incident, IncidentStatus } from "@/types";
import { Badge, statusTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input, Select } from "@/components/ui/input";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";

export default function IncidentsPage() {
  const { user, hasRole } = useAuth();
  const canUpdate = hasRole("PLATFORM_ADMIN", "TENANT_ADMIN", "SITE_MANAGER", "SAFETY_OFFICER");
  const queryClient = useQueryClient();

  const [statusFilter, setStatusFilter] = useState<string>("ALL");
  const [dateFilter, setDateFilter] = useState<string>("");
  const [selected, setSelected] = useState<Incident | null>(null);
  const [notes, setNotes] = useState("");
  const [fpReason, setFpReason] = useState("");
  const [actionError, setActionError] = useState<string | null>(null);

  const incidentsQuery = useQuery({
    queryKey: ["incidents"],
    queryFn: () => incidentsApi.list(),
  });

  const filtered = useMemo(() => {
    return (incidentsQuery.data ?? []).filter((inc) => {
      if (statusFilter !== "ALL" && inc.status !== statusFilter) return false;
      if (dateFilter && !inc.createdAt.startsWith(dateFilter)) return false;
      return true;
    });
  }, [incidentsQuery.data, statusFilter, dateFilter]);

  const updateMutation = useMutation({
    mutationFn: ({ status }: { status: IncidentStatus }) =>
      incidentsApi.updateStatus(selected!.id, {
        status,
        assignedTo: user?.id ?? null,
        notes: notes.trim() || null,
        falsePositiveReason: status === "FALSE_POSITIVE" ? fpReason.trim() || "operator_marked" : null,
      }),
    onSuccess: (updated) => {
      queryClient.invalidateQueries({ queryKey: ["incidents"] });
      queryClient.invalidateQueries({ queryKey: ["analytics-summary"] });
      setSelected(updated);
      setActionError(null);
      setNotes("");
      setFpReason("");
    },
    onError: (err) => {
      setActionError(err instanceof Error ? err.message : "Status update rejected");
    },
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Incidents</h1>
          <p className="text-sm text-muted-foreground">
            Review advisory safety alerts, assign responders, and record false-positive feedback
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Select
            className="w-44"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            aria-label="Filter by status"
          >
            <option value="ALL">All Statuses</option>
            <option value="OPEN">OPEN</option>
            <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
            <option value="RESOLVED">RESOLVED</option>
            <option value="FALSE_POSITIVE">FALSE_POSITIVE</option>
          </Select>
          <Input
            type="date"
            className="w-40"
            value={dateFilter}
            onChange={(e) => setDateFilter(e.target.value)}
            aria-label="Filter by date"
          />
        </div>
      </div>

      {incidentsQuery.error && (
        <ErrorState
          message={
            incidentsQuery.error instanceof Error
              ? incidentsQuery.error.message
              : "Failed to load incidents"
          }
        />
      )}

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="lg:col-span-2">
          {incidentsQuery.isLoading ? (
            <LoadingState />
          ) : filtered.length === 0 ? (
            <EmptyState
              title="No matching incidents"
              description="No incidents match the current filters."
            />
          ) : (
            <Card>
              <CardContent className="p-0 overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="border-b border-border bg-muted/40 text-left text-xs text-muted-foreground">
                    <tr>
                      <th className="px-4 py-3 font-medium">Incident</th>
                      <th className="px-4 py-3 font-medium">Status</th>
                      <th className="px-4 py-3 font-medium">Created</th>
                      <th className="px-4 py-3 font-medium">Escalated</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border">
                    {filtered.map((inc) => (
                      <tr
                        key={inc.id}
                        onClick={() => {
                          setSelected(inc);
                          setActionError(null);
                        }}
                        className={`cursor-pointer hover:bg-muted/40 ${
                          selected?.id === inc.id ? "bg-primary/5" : ""
                        }`}
                      >
                        <td className="px-4 py-3 font-mono text-xs">{inc.id.slice(0, 8)}</td>
                        <td className="px-4 py-3">
                          <Badge tone={statusTone(inc.status)}>{inc.status}</Badge>
                        </td>
                        <td className="px-4 py-3 text-xs text-muted-foreground">
                          {formatDateTime(inc.createdAt)}
                        </td>
                        <td className="px-4 py-3 text-xs">
                          {inc.escalatedAt ? (
                            <Badge tone="critical">Escalated</Badge>
                          ) : (
                            <span className="text-muted-foreground">—</span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </CardContent>
            </Card>
          )}
        </div>

        <Card>
          <CardHeader>
            <CardTitle>Incident Detail</CardTitle>
          </CardHeader>
          <CardContent>
            {!selected ? (
              <p className="text-xs text-muted-foreground">
                Select an incident from the table to view its timeline and take action.
              </p>
            ) : (
              <div className="space-y-4 text-sm">
                <div className="flex items-center justify-between">
                  <span className="font-mono text-xs">{selected.id}</span>
                  <Badge tone={statusTone(selected.status)}>{selected.status}</Badge>
                </div>

                <div className="space-y-1 rounded-md bg-muted/40 p-3 text-xs">
                  <p>Created: {formatDateTime(selected.createdAt)}</p>
                  <p>Acknowledged: {formatDateTime(selected.acknowledgedAt)}</p>
                  <p>Resolved: {formatDateTime(selected.resolvedAt)}</p>
                  <p>Escalated: {formatDateTime(selected.escalatedAt)}</p>
                  {selected.notes && <p className="pt-1 font-medium">Notes: {selected.notes}</p>}
                  {selected.falsePositiveReason && (
                    <p className="text-blue-600 dark:text-blue-400">
                      False-positive reason: {selected.falsePositiveReason}
                    </p>
                  )}
                </div>

                {actionError && <ErrorState message={actionError} />}

                {canUpdate &&
                  (selected.status === "OPEN" || selected.status === "ACKNOWLEDGED") && (
                    <div className="space-y-3">
                      <Input
                        placeholder="Operator notes..."
                        value={notes}
                        onChange={(e) => setNotes(e.target.value)}
                      />
                      <Input
                        placeholder="False-positive reason (if marking FP)"
                        value={fpReason}
                        onChange={(e) => setFpReason(e.target.value)}
                      />
                      <div className="flex flex-wrap gap-2">
                        {selected.status === "OPEN" && (
                          <Button
                            variant="warning"
                            size="sm"
                            disabled={updateMutation.isPending}
                            onClick={() => updateMutation.mutate({ status: "ACKNOWLEDGED" })}
                          >
                            <ShieldCheck className="h-3.5 w-3.5" /> Acknowledge
                          </Button>
                        )}
                        {selected.status === "ACKNOWLEDGED" && (
                          <Button
                            variant="success"
                            size="sm"
                            disabled={updateMutation.isPending}
                            onClick={() => updateMutation.mutate({ status: "RESOLVED" })}
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" /> Resolve
                          </Button>
                        )}
                        <Button
                          variant="outline"
                          size="sm"
                          disabled={updateMutation.isPending}
                          onClick={() => updateMutation.mutate({ status: "FALSE_POSITIVE" })}
                        >
                          <Flag className="h-3.5 w-3.5" /> False Positive
                        </Button>
                      </div>
                    </div>
                  )}
              </div>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
