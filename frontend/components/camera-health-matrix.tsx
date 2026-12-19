"use client";

import React from "react";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import type { Camera } from "@/types";

interface CameraHealthMatrixProps {
  cameras: Camera[];
  sseConnected: boolean;
}

type StageTone = "ok" | "warning" | "critical" | "info";

function StageBadge({ label, tone }: { label: string; tone: StageTone }) {
  return <Badge tone={tone}>{label}</Badge>;
}

/**
 * Displays the 6 distinct camera-to-incident pipeline states separately.
 * Never shows a single generic "Online" badge when only registration or browser preview exists.
 */
export function CameraHealthMatrix({ cameras, sseConnected }: CameraHealthMatrixProps) {
  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-base">
          Camera Pipeline Health (6 Explicit States)
        </CardTitle>
        <p className="text-xs text-muted-foreground">
          Each stage is reported independently. A registered camera is not marked AI-active unless real inference telemetry is reported.
        </p>
      </CardHeader>
      <CardContent className="p-0 overflow-x-auto">
        {cameras.length === 0 ? (
          <div className="p-4 text-xs text-muted-foreground">
            No cameras registered yet.
          </div>
        ) : (
          <table className="w-full text-xs">
            <thead className="border-y border-border bg-muted/40 text-left text-muted-foreground">
              <tr>
                <th className="px-4 py-2.5 font-medium">Camera</th>
                <th className="px-3 py-2.5 font-medium">1. Connected</th>
                <th className="px-3 py-2.5 font-medium">2. Video Preview</th>
                <th className="px-3 py-2.5 font-medium">3. AI Engine</th>
                <th className="px-3 py-2.5 font-medium">4. Frames → AI</th>
                <th className="px-3 py-2.5 font-medium">5. Inference</th>
                <th className="px-3 py-2.5 font-medium">6. Incident Pipeline</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {cameras.map((cam) => {
                const isActive = cam.status === "ACTIVE";
                return (
                  <tr key={cam.id} className="hover:bg-muted/20">
                    <td className="px-4 py-2.5">
                      <div className="font-medium text-foreground">{cam.name}</div>
                      <div className="text-[11px] text-muted-foreground">
                        {cam.zoneName || "Default zone"}
                      </div>
                    </td>
                    <td className="px-3 py-2.5">
                      <StageBadge
                        label={isActive ? "REGISTERED" : cam.status}
                        tone={isActive ? "ok" : "warning"}
                      />
                    </td>
                    <td className="px-3 py-2.5">
                      <StageBadge label="RELAY PENDING" tone="warning" />
                    </td>
                    <td className="px-3 py-2.5">
                      <StageBadge label="NO HEARTBEAT" tone="warning" />
                    </td>
                    <td className="px-3 py-2.5">
                      <StageBadge label="UNVERIFIED" tone="warning" />
                    </td>
                    <td className="px-3 py-2.5">
                      <StageBadge label="MODEL_NOT_CONFIGURED" tone="critical" />
                    </td>
                    <td className="px-3 py-2.5">
                      <StageBadge
                        label={sseConnected ? "SSE READY" : "CONNECTING"}
                        tone={sseConnected ? "info" : "warning"}
                      />
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </CardContent>
    </Card>
  );
}
