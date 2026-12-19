"use client";

import React, { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Download } from "lucide-react";
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { analyticsApi } from "@/lib/api/endpoints";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Select } from "@/components/ui/input";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";

export default function ReportsPage() {
  const [bucket, setBucket] = useState<"day" | "week">("day");
  const [exportError, setExportError] = useState<string | null>(null);

  const summaryQuery = useQuery({
    queryKey: ["analytics-summary"],
    queryFn: () => analyticsApi.summary(10),
  });
  const seriesQuery = useQuery({
    queryKey: ["analytics-timeseries", bucket],
    queryFn: () => analyticsApi.timeSeries(bucket),
  });

  async function handleExport(kind: "csv" | "pdf") {
    setExportError(null);
    try {
      if (kind === "csv") await analyticsApi.exportCsv();
      else await analyticsApi.exportPdf();
    } catch (err) {
      setExportError(err instanceof Error ? err.message : "Export failed");
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Reports & Analytics</h1>
          <p className="text-sm text-muted-foreground">
            Aggregate safety metrics, false-positive rate, and exportable incident reports
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Select
            className="w-32"
            value={bucket}
            onChange={(e) => setBucket(e.target.value as "day" | "week")}
          >
            <option value="day">Per Day</option>
            <option value="week">Per Week</option>
          </Select>
          <Button variant="outline" size="sm" onClick={() => handleExport("csv")}>
            <Download className="h-3.5 w-3.5" /> CSV
          </Button>
          <Button size="sm" onClick={() => handleExport("pdf")}>
            <Download className="h-3.5 w-3.5" /> PDF
          </Button>
        </div>
      </div>

      {exportError && <ErrorState message={exportError} />}
      {summaryQuery.error && (
        <ErrorState
          message={
            summaryQuery.error instanceof Error
              ? summaryQuery.error.message
              : "Failed to load analytics"
          }
        />
      )}

      {summaryQuery.isLoading ? (
        <LoadingState />
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-3">
            <Card>
              <CardHeader className="pb-2">
                <CardTitle>Total Incidents</CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-3xl font-bold">{summaryQuery.data?.totalIncidents ?? 0}</p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="pb-2">
                <CardTitle>Avg Acknowledge Time</CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-3xl font-bold">
                  {Math.round(summaryQuery.data?.averageAcknowledgeSeconds ?? 0)}s
                </p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="pb-2">
                <CardTitle>False-Positive Rate</CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-3xl font-bold">
                  {((summaryQuery.data?.falsePositiveRate ?? 0) * 100).toFixed(1)}%
                </p>
              </CardContent>
            </Card>
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <Card>
              <CardHeader>
                <CardTitle>Incidents Over Time ({bucket})</CardTitle>
              </CardHeader>
              <CardContent className="h-64">
                {(seriesQuery.data ?? []).length === 0 ? (
                  <EmptyState
                    title="No data yet"
                    description="Time-series bars appear once incidents are recorded."
                  />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart
                      data={(seriesQuery.data ?? []).map((p) => ({
                        period: p.periodStart.slice(0, 10),
                        count: p.count,
                      }))}
                    >
                      <CartesianGrid strokeDasharray="3 3" opacity={0.2} />
                      <XAxis dataKey="period" fontSize={12} />
                      <YAxis allowDecimals={false} fontSize={12} />
                      <Tooltip />
                      <Bar dataKey="count" fill="#d97706" radius={[4, 4, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle>Top Repeating Zones</CardTitle>
              </CardHeader>
              <CardContent className="h-64">
                {(summaryQuery.data?.topRepeatingZones ?? []).length === 0 ? (
                  <EmptyState
                    title="No repeating zones"
                    description="Top zones appear once incidents are ingested."
                  />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={summaryQuery.data?.topRepeatingZones ?? []}>
                      <CartesianGrid strokeDasharray="3 3" opacity={0.2} />
                      <XAxis dataKey="label" fontSize={12} />
                      <YAxis allowDecimals={false} fontSize={12} />
                      <Tooltip />
                      <Bar dataKey="count" fill="#dc2626" radius={[4, 4, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                )}
              </CardContent>
            </Card>
          </div>
        </>
      )}
    </div>
  );
}
