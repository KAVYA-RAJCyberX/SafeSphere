"use client";

import React, { useEffect, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Camera as CameraIcon, Eye, Plus, RotateCcw, Save, ScanSearch, Usb } from "lucide-react";
import { camerasApi, sitesApi } from "@/lib/api/endpoints";
import { useAuth } from "@/hooks/use-auth";
import type { Camera, PolygonPoint } from "@/types";
import { Badge, statusTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input, Select } from "@/components/ui/input";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";

type SourceType = "RTSP" | "USB" | "FILE";

interface DetectedUsbCamera {
  deviceId: string;
  label: string;
  index: number;
}

const cameraSchema = z.object({
  siteId: z.string().min(1, "Select a site"),
  name: z.string().min(2, "Camera name is required"),
  rtspUrl: z
    .string()
    .regex(/^(rtsps?:\/\/|usb:\/\/|file:\/\/).+/i, "Must start with rtsp://, rtsps://, usb://, or file://"),
  zoneName: z.string().optional(),
});

type CameraFormValues = z.infer<typeof cameraSchema>;

export default function CamerasPage() {
  const { hasRole } = useAuth();
  const canEdit = hasRole("PLATFORM_ADMIN", "TENANT_ADMIN", "SITE_MANAGER");
  const queryClient = useQueryClient();

  const [sourceType, setSourceType] = useState<SourceType>("RTSP");
  const [detectedUsb, setDetectedUsb] = useState<DetectedUsbCamera[]>([]);
  const [detecting, setDetecting] = useState(false);
  const [previewDeviceId, setPreviewDeviceId] = useState<string | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);

  const [selectedCamera, setSelectedCamera] = useState<Camera | null>(null);
  const [zoneName, setZoneName] = useState("Restricted Zone A");
  const [ruleType, setRuleType] = useState<"RESTRICTED_AREA" | "PPE_REQUIRED">("RESTRICTED_AREA");
  const [points, setPoints] = useState<PolygonPoint[]>([]);
  const [message, setMessage] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const sitesQuery = useQuery({
    queryKey: ["sites"],
    queryFn: () => sitesApi.list("", 0, 100),
  });
  const camerasQuery = useQuery({
    queryKey: ["cameras"],
    queryFn: camerasApi.list,
  });
  const zonesQuery = useQuery({
    queryKey: ["camera-zones", selectedCamera?.id],
    queryFn: () => camerasApi.listZones(selectedCamera!.id),
    enabled: Boolean(selectedCamera),
  });

  const {
    register,
    handleSubmit,
    reset,
    setValue,
    formState: { errors },
  } = useForm<CameraFormValues>({
    resolver: zodResolver(cameraSchema),
  });

  useEffect(() => {
    let stream: MediaStream | null = null;
    async function startPreview() {
      if (!previewDeviceId || !navigator.mediaDevices?.getUserMedia) return;
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          video: { deviceId: { exact: previewDeviceId } },
          audio: false,
        });
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
        }
      } catch (err) {
        setErrorMsg(err instanceof Error ? err.message : "Could not open USB camera preview");
        setPreviewDeviceId(null);
      }
    }
    startPreview();
    return () => {
      if (stream) stream.getTracks().forEach((t) => t.stop());
    };
  }, [previewDeviceId]);

  async function detectCameras() {
    setErrorMsg(null);
    setMessage(null);
    if (typeof navigator === "undefined" || !navigator.mediaDevices?.enumerateDevices) {
      setErrorMsg("Browser camera detection is unavailable in this environment.");
      return;
    }
    setDetecting(true);
    try {
      // Request temporary video permission so device labels populate
      const tempStream = await navigator.mediaDevices.getUserMedia({ video: true, audio: false });
      tempStream.getTracks().forEach((t) => t.stop());

      const devices = await navigator.mediaDevices.enumerateDevices();
      const videoInputs = devices
        .filter((d) => d.kind === "videoinput")
        .map((d, index) => ({
          deviceId: d.deviceId,
          label: d.label || `USB Camera ${index}`,
          index,
        }));
      setDetectedUsb(videoInputs);
      if (videoInputs.length === 0) {
        setMessage("No USB or built-in cameras detected.");
      } else {
        setSourceType("USB");
        setValue("name", videoInputs[0].label);
        setValue("rtspUrl", `usb://${videoInputs[0].index}`);
        setMessage(`Detected ${videoInputs.length} camera(s). Choose an option below.`);
      }
    } catch (err) {
      setErrorMsg(
        err instanceof Error
          ? `Camera permission/detection failed: ${err.message}`
          : "Camera detection failed."
      );
    } finally {
      setDetecting(false);
    }
  }

  function applySourceType(next: SourceType) {
    setSourceType(next);
    if (next === "RTSP") {
      setValue("rtspUrl", "rtsp://localhost:8554/cam1");
      setPreviewDeviceId(null);
    } else if (next === "USB") {
      setValue("rtspUrl", detectedUsb.length > 0 ? `usb://${detectedUsb[0].index}` : "usb://0");
    } else {
      setValue("rtspUrl", "file://sample_walk.mp4");
      setPreviewDeviceId(null);
    }
  }

  const createCameraMutation = useMutation({
    mutationFn: (v: CameraFormValues) =>
      camerasApi.create({
        siteId: v.siteId,
        name: v.name,
        rtspUrlEncrypted: v.rtspUrl,
        zoneName: v.zoneName,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["cameras"] });
      reset();
      setPreviewDeviceId(null);
      setErrorMsg(null);
      setMessage("Camera created successfully.");
    },
    onError: (err) => {
      setMessage(null);
      setErrorMsg(err instanceof Error ? err.message : "Failed to create camera");
    },
  });

  const saveZoneMutation = useMutation({
    mutationFn: () =>
      camerasApi.createZone(selectedCamera!.id, {
        name: zoneName,
        ruleType,
        polygonPoints: points,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["camera-zones", selectedCamera?.id] });
      setPoints([]);
      setErrorMsg(null);
      setMessage("Zone polygon saved.");
    },
    onError: (err) => {
      setMessage(null);
      setErrorMsg(err instanceof Error ? err.message : "Failed to save zone");
    },
  });

  function handleCanvasClick(e: React.MouseEvent<SVGSVGElement>) {
    if (!canEdit) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const x = Math.round(((e.clientX - rect.left) / rect.width) * 1000) / 1000;
    const y = Math.round(((e.clientY - rect.top) / rect.height) * 1000) / 1000;
    setPoints((prev) => [...prev, { x, y }]);
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Cameras & Zones</h1>
          <p className="text-sm text-muted-foreground">
            Detect USB/local cameras, connect RTSP/IP cameras, and draw polygon safety zones
          </p>
        </div>
        {canEdit && (
          <Button variant="outline" onClick={detectCameras} disabled={detecting}>
            <ScanSearch className="h-4 w-4" />
            {detecting ? "Scanning..." : "Detect USB / Local Cameras"}
          </Button>
        )}
      </div>

      {errorMsg && <ErrorState message={errorMsg} />}
      {message && (
        <div className="rounded-md border border-green-500/30 bg-green-500/10 px-4 py-2 text-sm text-green-700 dark:text-green-400">
          {message}
        </div>
      )}

      {detectedUsb.length > 0 && (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Usb className="h-4 w-4 text-primary" />
              Detected Cameras ({detectedUsb.length})
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            <div className="grid gap-2 md:grid-cols-2">
              {detectedUsb.map((cam) => (
                <div
                  key={cam.deviceId}
                  className="flex items-center justify-between rounded-md border border-border p-3 text-sm"
                >
                  <div className="min-w-0">
                    <p className="truncate font-medium">{cam.label}</p>
                    <p className="font-mono text-xs text-muted-foreground">usb://{cam.index}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() =>
                        setPreviewDeviceId(previewDeviceId === cam.deviceId ? null : cam.deviceId)
                      }
                    >
                      <Eye className="h-3.5 w-3.5" />
                      {previewDeviceId === cam.deviceId ? "Stop" : "Preview"}
                    </Button>
                    <Button
                      size="sm"
                      onClick={() => {
                        setSourceType("USB");
                        setValue("name", cam.label);
                        setValue("rtspUrl", `usb://${cam.index}`);
                      }}
                    >
                      Use This
                    </Button>
                  </div>
                </div>
              ))}
            </div>
            {previewDeviceId && (
              <video
                ref={videoRef}
                autoPlay
                playsInline
                muted
                className="aspect-video w-full max-w-md rounded-md border border-border bg-black"
              />
            )}
          </CardContent>
        </Card>
      )}

      {canEdit && (
        <Card>
          <CardHeader className="flex-row flex-wrap items-center justify-between gap-2">
            <CardTitle>Add Camera</CardTitle>
            <div className="flex gap-1.5">
              {(["RTSP", "USB", "FILE"] as SourceType[]).map((kind) => (
                <Button
                  key={kind}
                  type="button"
                  size="sm"
                  variant={sourceType === kind ? "default" : "outline"}
                  onClick={() => applySourceType(kind)}
                >
                  {kind === "RTSP" ? "IP / RTSP" : kind === "USB" ? "USB / Webcam" : "Sample Video"}
                </Button>
              ))}
            </div>
          </CardHeader>
          <CardContent>
            <form
              onSubmit={handleSubmit((v) => createCameraMutation.mutate(v))}
              className="grid gap-3 md:grid-cols-5"
            >
              <div>
                <Select {...register("siteId")} defaultValue="">
                  <option value="" disabled>
                    Select site...
                  </option>
                  {(sitesQuery.data?.content ?? []).map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name}
                    </option>
                  ))}
                </Select>
                {errors.siteId && (
                  <p className="mt-1 text-xs text-safety-critical">{errors.siteId.message}</p>
                )}
              </div>
              <div>
                <Input placeholder="Camera name" {...register("name")} />
                {errors.name && (
                  <p className="mt-1 text-xs text-safety-critical">{errors.name.message}</p>
                )}
              </div>
              <div>
                <Input
                  placeholder={
                    sourceType === "USB"
                      ? "usb://0"
                      : sourceType === "FILE"
                        ? "file://sample_walk.mp4"
                        : "rtsp://camera-host:554/stream1"
                  }
                  {...register("rtspUrl")}
                />
                {errors.rtspUrl && (
                  <p className="mt-1 text-xs text-safety-critical">{errors.rtspUrl.message}</p>
                )}
              </div>
              <Input placeholder="Zone label (optional)" {...register("zoneName")} />
              <Button type="submit" disabled={createCameraMutation.isPending}>
                <Plus className="h-4 w-4" />
                {createCameraMutation.isPending ? "Saving..." : "Add Camera"}
              </Button>
            </form>
          </CardContent>
        </Card>
      )}

      {camerasQuery.isLoading ? (
        <LoadingState />
      ) : (camerasQuery.data ?? []).length === 0 ? (
        <EmptyState
          title="No cameras added yet"
          description="Click 'Detect USB / Local Cameras' or enter an RTSP URL above."
        />
      ) : (
        <Card>
          <CardContent className="p-0 overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="border-b border-border bg-muted/40 text-left text-xs text-muted-foreground">
                <tr>
                  <th className="px-4 py-3 font-medium">Name</th>
                  <th className="px-4 py-3 font-medium">Zone</th>
                  <th className="px-4 py-3 font-medium">Status</th>
                  <th className="px-4 py-3 font-medium text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {(camerasQuery.data ?? []).map((cam) => (
                  <tr key={cam.id} className="hover:bg-muted/30">
                    <td className="px-4 py-3 font-medium">{cam.name}</td>
                    <td className="px-4 py-3 text-muted-foreground">{cam.zoneName || "—"}</td>
                    <td className="px-4 py-3">
                      <Badge tone={statusTone(cam.status)}>{cam.status}</Badge>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Button
                        variant={selectedCamera?.id === cam.id ? "default" : "outline"}
                        size="sm"
                        onClick={() => {
                          setSelectedCamera(cam);
                          setPoints([]);
                        }}
                      >
                        <CameraIcon className="h-3.5 w-3.5" />
                        Zone Editor
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </CardContent>
        </Card>
      )}

      {selectedCamera && (
        <Card>
          <CardHeader className="flex-row flex-wrap items-center justify-between gap-2">
            <div>
              <CardTitle>Zone Editor — {selectedCamera.name}</CardTitle>
              <p className="text-xs text-muted-foreground">
                Click at least 3 points on the snapshot frame to draw a polygon zone.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Input
                className="w-44"
                value={zoneName}
                onChange={(e) => setZoneName(e.target.value)}
                placeholder="Zone name"
              />
              <Select
                className="w-44"
                value={ruleType}
                onChange={(e) =>
                  setRuleType(e.target.value as "RESTRICTED_AREA" | "PPE_REQUIRED")
                }
              >
                <option value="RESTRICTED_AREA">RESTRICTED_AREA</option>
                <option value="PPE_REQUIRED">PPE_REQUIRED</option>
              </Select>
              <Button variant="outline" size="sm" onClick={() => setPoints([])}>
                <RotateCcw className="h-3.5 w-3.5" /> Reset
              </Button>
              <Button
                size="sm"
                disabled={!canEdit || points.length < 3 || saveZoneMutation.isPending}
                onClick={() => saveZoneMutation.mutate()}
              >
                <Save className="h-3.5 w-3.5" /> Save Zone ({points.length})
              </Button>
            </div>
          </CardHeader>
          <CardContent className="space-y-4">
            <svg
              viewBox="0 0 100 60"
              onClick={handleCanvasClick}
              className="aspect-[16/9] w-full max-w-3xl cursor-crosshair rounded-md border border-border bg-slate-900"
            >
              {(zonesQuery.data ?? []).map((z) => (
                <polygon
                  key={z.id}
                  points={z.polygonPoints.map((p) => `${p.x * 100},${p.y * 60}`).join(" ")}
                  fill="rgba(22, 163, 74, 0.2)"
                  stroke="#16a34a"
                  strokeWidth="0.5"
                />
              ))}
              {points.length > 0 && (
                <>
                  <polygon
                    points={points.map((p) => `${p.x * 100},${p.y * 60}`).join(" ")}
                    fill="rgba(220, 38, 38, 0.25)"
                    stroke="#dc2626"
                    strokeWidth="0.6"
                  />
                  {points.map((p, i) => (
                    <circle
                      key={i}
                      cx={p.x * 100}
                      cy={p.y * 60}
                      r="1.1"
                      fill="#f59e0b"
                    />
                  ))}
                </>
              )}
            </svg>

            <div className="flex flex-wrap gap-2">
              {(zonesQuery.data ?? []).map((z) => (
                <Badge key={z.id} tone={z.ruleType === "RESTRICTED_AREA" ? "critical" : "warning"}>
                  {z.name} ({z.ruleType})
                </Badge>
              ))}
            </div>
          </CardContent>
        </Card>
      )}
    </div>
  );
}
