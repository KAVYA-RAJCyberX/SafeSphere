"use client";

import React, { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { Search } from "lucide-react";
import { licencesApi } from "@/lib/api/endpoints";
import { useAuth } from "@/hooks/use-auth";
import type { Licence } from "@/types";
import { Badge, statusTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { ErrorState } from "@/components/ui/states";

export default function LicencePage() {
  const { hasRole } = useAuth();
  const isPlatformAdmin = hasRole("PLATFORM_ADMIN");
  const [licenceId, setLicenceId] = useState("");
  const [licence, setLicence] = useState<Licence | null>(null);
  const [error, setError] = useState<string | null>(null);

  const lookupMutation = useMutation({
    mutationFn: () => licencesApi.get(licenceId.trim()),
    onSuccess: (data) => {
      setLicence(data);
      setError(null);
    },
    onError: (err) => {
      setLicence(null);
      setError(err instanceof Error ? err.message : "Licence not found");
    },
  });

  const suspendMutation = useMutation({
    mutationFn: () => licencesApi.suspend(licence!.id),
    onSuccess: (data) => setLicence(data),
    onError: (err) => setError(err instanceof Error ? err.message : "Failed to suspend licence"),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Licence Management</h1>
        <p className="text-sm text-muted-foreground">
          View camera channel entitlements, expiry, grace period, and enabled AI modules
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Inspect Licence by ID</CardTitle>
        </CardHeader>
        <CardContent className="flex gap-2">
          <Input
            placeholder="Enter Licence UUID"
            value={licenceId}
            onChange={(e) => setLicenceId(e.target.value)}
          />
          <Button
            disabled={!licenceId.trim() || lookupMutation.isPending}
            onClick={() => lookupMutation.mutate()}
          >
            <Search className="h-4 w-4" /> Lookup
          </Button>
        </CardContent>
      </Card>

      {error && <ErrorState message={error} />}

      {licence && (
        <Card>
          <CardHeader className="flex-row items-center justify-between">
            <CardTitle className="font-mono text-sm">{licence.id}</CardTitle>
            <Badge tone={statusTone(licence.status)}>{licence.status}</Badge>
          </CardHeader>
          <CardContent className="space-y-4 text-sm">
            <div className="grid gap-4 sm:grid-cols-3">
              <div>
                <p className="text-xs text-muted-foreground">Max Cameras</p>
                <p className="text-xl font-bold">{licence.maxCameras}</p>
              </div>
              <div>
                <p className="text-xs text-muted-foreground">Valid Period</p>
                <p className="font-medium">
                  {licence.startDate} → {licence.expiryDate}
                </p>
              </div>
              <div>
                <p className="text-xs text-muted-foreground">Modules Active</p>
                <Badge tone={licence.modulesEnabled ? "ok" : "critical"}>
                  {licence.modulesEnabled ? "Enabled" : "Disabled"}
                </Badge>
              </div>
            </div>

            <div className="flex flex-wrap gap-2">
              {licence.modules.map((m) => (
                <Badge key={m} tone="info">
                  {m}
                </Badge>
              ))}
            </div>

            {isPlatformAdmin && licence.status !== "SUSPENDED" && (
              <Button
                variant="destructive"
                size="sm"
                disabled={suspendMutation.isPending}
                onClick={() => suspendMutation.mutate()}
              >
                Suspend Licence
              </Button>
            )}
          </CardContent>
        </Card>
      )}
    </div>
  );
}
