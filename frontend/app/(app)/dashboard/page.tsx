"use client";

import React, { useEffect, useMemo, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Activity,
  AlertTriangle,
  Camera as CameraIcon,
  Radio,
  Server,
} from "lucide-react";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { analyticsApi, camerasApi, incidentsApi, sitesApi } from "@/lib/api/endpoints";
import { useIncidentStream } from "@/hooks/use-incident-stream";
import { formatDateTime } from "@/lib/utils";
import { Badge, statusTone } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Select } from "@/components/ui/input";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import { CameraHealthMatrix } from "@/components/camera-health-matrix";

export default function DashboardPage() {
  const [selectedSiteId, setSelectedSiteId] = useState<string>("ALL");
  const queryClient = useQueryClient();

  const sitesQuery = useQuery({
    queryKey: ["sites"],
    queryFn: () => sitesApi.list("", 0, 100),
  });
  const camerasQuery = useQuery({
    queryKey: ["cameras"],
    queryFn: camerasApi.list,
  });
  const incidentsQuery = useQuery({
    queryKey: ["incidents", selectedSiteId],
    queryFn: () => incidentsApi.list(selectedSiteId),
  });
  const summaryQuery = useQuery({
    queryKey: ["analytics-summary"],
    queryFn: () => analyticsApi.summary(5),
  });
  const seriesQuery = useQuery({
    queryKey: ["analytics-timeseries", "day"],
    queryFn: () => analyticsApi.timeSeries("day"),
  });

  const { events: liveEvents, connected: sseConnected } = useIncidentStream(true);

  useEffect(() => {
    if (liveEvents.length === 0) return;
    queryClient.invalidateQueries({ queryKey: ["incidents"] });
    queryClient.invalidateQueries({ queryKey: ["analytics-summary"] });
    queryClient.invalidateQueries({ queryKey: ["analytics-timeseries"] });
  }, [liveEvents.length, queryClient]);

  const filteredCameras = useMemo(() => {
    const list = camerasQuery.data ?? [];
    if (selectedSiteId === "ALL") return list;
    return list.filter((c) => c.siteId === selectedSiteId);
  }, [camerasQuery.data, selectedSiteId]);

  const camerasOnline = filteredCameras.filter((c) => c.status === "ACTIVE").length;
  const camerasOffline = filteredCameras.length - camerasOnline;

  const incidents = incidentsQuery.data ?? [];
  const openIncidents = incidents.filter((i) => i.status === "OPEN").length;
  const todayIso = new Date().toISOString().slice(0, 10);
  const incidentsToday = incidents.filter((i) => i.createdAt.startsWith(todayIso)).length;

  const dailyData = (seriesQuery.data ?? []).map((p) => ({
    day: p.periodStart.slice(0, 10),
    count: p.count,
  }));

  const isLoading =
    camerasQuery.isLoading || incidentsQuery.isLoading || summaryQuery.isLoading;
  const firstError =
    camerasQuery.error || incidentsQuery.error || summaryQuery.error || seriesQuery.error;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Safety Operations Dashboard</h1>
          <p className="text-sm text-muted-foreground">
            Live advisory safety metrics and incident feed
          </p>
        </div>
        <div className="flex items-center gap-3">
          <Select
            className="w-52"
            value={selectedSiteId}
            onChange={(e) => setSelectedSiteId(e.target.value)}
            aria-label="Filter by site"
          >
            <option value="ALL">All Sites</option>
            {(sitesQuery.data?.content ?? []).map((s) => (
              <option key={s.id} value={s.id}>
                {s.name}
              </option>
            ))}
          </Select>
          <Badge tone={sseConnected ? "ok" : "warning"}>
            <Radio className="mr-1 h-3 w-3" />
            {sseConnected ? "SSE Live" : "SSE Connecting"}
          </Badge>
        </div>
      </div>

      {firstError && (
        <ErrorState
          message={firstError instanceof Error ? firstError.message : "Failed to load dashboard"}
        />
      )}

      {isLoading ? (
        <LoadingState label="Loading dashboard metrics..." />
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Card>
              <CardHeader className="flex-row items-center justify-between pb-2">
                <CardTitle>Open Incidents</CardTitle>
                <AlertTriangle className="h-4 w-4 text-safety-critical" />
              </CardHeader>
              <CardContent>
                <p className="text-3xl font-bold text-safety-critical">{openIncidents}</p>
                <p className="text-xs text-muted-foreground">Awaiting acknowledgement</p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex-row items-center justify-between pb-2">
                <CardTitle>Incidents Today</CardTitle>
                <Activity className="h-4 w-4 text-safety-warning" />
              </CardHeader>
              <CardContent>
                <p className="text-3xl font-bold">{incidentsToday}</p>
                <p className="text-xs text-muted-foreground">
                  Total recorded: {summaryQuery.data?.totalIncidents ?? 0}
                </p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex-row items-center justify-between pb-2">
                <CardTitle>Cameras Online</CardTitle>
                <CameraIcon className="h-4 w-4 text-safety-ok" />
              </CardHeader>
              <CardContent>
                <p className="text-3xl font-bold text-safety-ok">
                  {camerasOnline}
                  <span className="ml-2 text-sm font-normal text-muted-foreground">
                    / {camerasOffline} offline
                  </span>
                </p>
                <p className="text-xs text-muted-foreground">
                  {filteredCameras.length} camera(s) across {sitesQuery.data?.totalElements ?? 0} site(s) · AI-active: 0 (no inference telemetry)
                </p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex-row items-center justify-between pb-2">
                <CardTitle>Edge Server Health</CardTitle>
                <Server className="h-4 w-4 text-primary" />
              </CardHeader>
              <CardContent>
                <p className="text-3xl font-bold text-safety-ok">
                  {camerasOnline > 0 ? "OK" : "IDLE"}
                </p>
                <p className="text-xs text-muted-foreground">
                  Heartbeat tracked via edge ingestion API
                </p>
              </CardContent>
            </Card>
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <Card>
              <CardHeader>
                <CardTitle>Incidents by Type</CardTitle>
              </CardHeader>
              <CardContent className="h-64">
                {(summaryQuery.data?.byType ?? []).length === 0 ? (
                  <EmptyState
                    title="No incidents yet"
                    description="Type breakdown will appear once edge events are ingested."
                  />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={summaryQuery.data?.byType ?? []}>
                      <CartesianGrid strokeDasharray="3 3" opacity={0.2} />
                      <XAxis dataKey="label" fontSize={12} />
                      <YAxis allowDecimals={false} fontSize={12} />
                      <Tooltip />
                      <Bar dataKey="count" fill="#2563eb" radius={[4, 4, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle>Incidents per Day</CardTitle>
              </CardHeader>
              <CardContent className="h-64">
                {dailyData.length === 0 ? (
                  <EmptyState
                    title="No time-series data"
                    description="Daily incident trends will populate automatically."
                  />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <LineChart data={dailyData}>
                      <CartesianGrid strokeDasharray="3 3" opacity={0.2} />
                      <XAxis dataKey="day" fontSize={12} />
                      <YAxis allowDecimals={false} fontSize={12} />
                      <Tooltip />
                      <Line
                        type="monotone"
                        dataKey="count"
                        stroke="#dc2626"
                        strokeWidth={2}
                        dot={{ r: 3 }}
                      />
                    </LineChart>
                  </ResponsiveContainer>
                )}
              </CardContent>
            </Card>
          </div>

          <CameraHealthMatrix cameras={filteredCameras} sseConnected={sseConnected} />

          <Card>
            <CardHeader>
              <CardTitle>Live Incident Feed (Server-Sent Events)</CardTitle>
            </CardHeader>
            <CardContent>
              {liveEvents.length === 0 ? (
                <EmptyState
                  title="Listening for live events"
                  description="New, acknowledged, escalated, or resolved incidents stream here in real time."
                />
              ) : (
                <div className="divide-y divide-border">
                  {liveEvents.map((evt, idx) => (
                    <div
                      key={`${evt.incident.id}-${idx}`}
                      className="flex items-center justify-between gap-4 py-3 text-sm"
                    >
                      <div>
                        <p className="font-medium">
                          {evt.eventType} — {evt.incident.id.slice(0, 8)}
                        </p>
                        <p className="text-xs text-muted-foreground">
                          {formatDateTime(evt.receivedAt)}
                        </p>
                      </div>
                      <Badge tone={statusTone(evt.incident.status)}>
                        {evt.incident.status}
                      </Badge>
                    </div>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>
        </>
      )}
    </div>
  );
}
