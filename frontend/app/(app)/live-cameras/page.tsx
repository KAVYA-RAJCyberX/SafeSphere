"use client";

import React, { useEffect, useRef, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Play, Square, Video } from "lucide-react";
import { camerasApi } from "@/lib/api/endpoints";
import { Badge, statusTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";

function CameraFeedCard({
  name,
  zoneName,
  status,
  isStreaming,
  onToggle,
  videoRef,
}: {
  name: string;
  zoneName: string | null;
  status: string;
  isStreaming: boolean;
  onToggle: () => void;
  videoRef?: React.RefObject<HTMLVideoElement>;
}) {
  return (
    <Card>
      <CardHeader className="flex-row items-center justify-between gap-2 pb-2">
        <CardTitle className="truncate">{name}</CardTitle>
        <Badge tone={isStreaming ? "ok" : statusTone(status)}>
          {isStreaming ? "LIVE FEED" : status}
        </Badge>
      </CardHeader>
      <CardContent className="space-y-3">
        {isStreaming ? (
          <video
            ref={videoRef}
            autoPlay
            playsInline
            muted
            className="aspect-video w-full rounded-md border border-green-500/40 bg-black object-cover"
          />
        ) : (
          <div className="flex aspect-video flex-col items-center justify-center rounded-md border border-dashed border-border bg-muted/40 text-xs text-muted-foreground">
            <Video className="mb-1 h-6 w-6" />
            <span>Zone: {zoneName || "Unassigned"}</span>
            <span className="mt-1 text-[11px] opacity-75">
              Click Start Live Feed for local USB/webcam preview
            </span>
          </div>
        )}
        <Button
          size="sm"
          variant={isStreaming ? "destructive" : "default"}
          className="w-full"
          onClick={onToggle}
        >
          {isStreaming ? (
            <>
              <Square className="h-3.5 w-3.5" /> Stop Feed
            </>
          ) : (
            <>
              <Play className="h-3.5 w-3.5" /> Start Live Feed (USB / Webcam)
            </>
          )}
        </Button>
      </CardContent>
    </Card>
  );
}

export default function LiveCamerasPage() {
  const { data, isLoading, error } = useQuery({
    queryKey: ["cameras"],
    queryFn: camerasApi.list,
  });

  const [activeCameraId, setActiveCameraId] = useState<string | null>(null);
  const [feedError, setFeedError] = useState<string | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);

  useEffect(() => {
    let stream: MediaStream | null = null;
    async function attachStream() {
      if (!activeCameraId) return;
      setFeedError(null);
      if (typeof navigator === "undefined" || !navigator.mediaDevices?.getUserMedia) {
        setFeedError("Browser camera access is unavailable in this environment.");
        setActiveCameraId(null);
        return;
      }
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: false });
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
        }
      } catch (err) {
        setFeedError(
          err instanceof Error
            ? `Could not access local camera: ${err.message}`
            : "Could not access local camera."
        );
        setActiveCameraId(null);
      }
    }
    attachStream();
    return () => {
      if (stream) stream.getTracks().forEach((t) => t.stop());
    };
  }, [activeCameraId]);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Live Cameras</h1>
        <p className="text-sm text-muted-foreground">
          Preview your local USB/webcam feed live. RTSP cameras require an active RTSP stream on
          MediaMTX (`rtsp://localhost:8554/cam1`) and the AI engine runner.
        </p>
      </div>

      {error && (
        <ErrorState message={error instanceof Error ? error.message : "Failed to load cameras"} />
      )}
      {feedError && <ErrorState message={feedError} />}

      {isLoading ? (
        <LoadingState />
      ) : (data ?? []).length === 0 ? (
        <EmptyState
          title="No cameras configured"
          description="Add cameras from the Cameras page to monitor them here."
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {(data ?? []).map((cam) => {
            const isStreaming = activeCameraId === cam.id;
            return (
              <CameraFeedCard
                key={cam.id}
                name={cam.name}
                zoneName={cam.zoneName}
                status={cam.status}
                isStreaming={isStreaming}
                videoRef={isStreaming ? videoRef : undefined}
                onToggle={() => setActiveCameraId(isStreaming ? null : cam.id)}
              />
            );
          })}
        </div>
      )}
    </div>
  );
}
