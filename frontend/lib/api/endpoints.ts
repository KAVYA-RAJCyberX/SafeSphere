import { apiRequest, downloadFile } from "@/lib/api/client";
import type {
  AnalyticsSummary,
  Camera,
  Incident,
  IncidentStatus,
  Licence,
  LicenceModule,
  PageResponse,
  Site,
  Tenant,
  TimeSeriesPoint,
  TokenResponse,
  UserProfile,
} from "@/types";

export const authApi = {
  login: (payload: { email: string; password: string; tenantSlug?: string }) =>
    apiRequest<TokenResponse>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify(payload),
    }, false),
  logout: (refreshToken?: string | null) =>
    apiRequest<void>("/api/v1/auth/logout", {
      method: "POST",
      body: JSON.stringify({ refreshToken: refreshToken || null }),
    }),
  me: () => apiRequest<UserProfile>("/api/v1/auth/me"),
  registerFirstAdmin: (payload: {
    tenantName: string;
    tenantSlug: string;
    adminEmail: string;
    password: string;
  }) =>
    apiRequest<UserProfile>("/api/v1/auth/register-first-admin", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};

export const tenantsApi = {
  list: (search = "", page = 0, size = 20) =>
    apiRequest<PageResponse<Tenant>>(
      `/api/v1/tenants?page=${page}&size=${size}&search=${encodeURIComponent(search)}`
    ),
  create: (payload: { name: string; slug: string }) =>
    apiRequest<Tenant>("/api/v1/tenants", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};

export const sitesApi = {
  list: (search = "", page = 0, size = 50) =>
    apiRequest<PageResponse<Site>>(
      `/api/v1/sites?page=${page}&size=${size}&search=${encodeURIComponent(search)}`
    ),
  create: (payload: { name: string; location?: string; timezone?: string }) =>
    apiRequest<Site>("/api/v1/sites", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};

export const camerasApi = {
  list: () => apiRequest<Camera[]>("/api/v1/cameras"),
  get: (id: string) => apiRequest<Camera>(`/api/v1/cameras/${id}`),
  playback: (id: string) =>
    apiRequest<{
      cameraId: string;
      streamKey: string;
      hlsUrl: string;
      webrtcUrl: string;
      protocol: string;
      advisoryNote: string;
    }>(`/api/v1/cameras/${id}/playback`),
  create: (payload: {
    siteId: string;
    name: string;
    rtspUrlEncrypted: string;
    zoneName?: string;
  }) =>
    apiRequest<Camera>("/api/v1/cameras", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  listZones: (cameraId: string) =>
    apiRequest<import("@/types").CameraZone[]>(`/api/v1/cameras/${cameraId}/zones`),
  createZone: (
    cameraId: string,
    payload: {
      name: string;
      ruleType: "RESTRICTED_AREA" | "PPE_REQUIRED";
      polygonPoints: import("@/types").PolygonPoint[];
    }
  ) =>
    apiRequest<import("@/types").CameraZone>(`/api/v1/cameras/${cameraId}/zones`, {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};

export const incidentsApi = {
  list: (siteId?: string) =>
    apiRequest<Incident[]>(
      siteId && siteId !== "ALL"
        ? `/api/v1/incidents?siteId=${encodeURIComponent(siteId)}`
        : "/api/v1/incidents"
    ),
  get: (id: string) => apiRequest<Incident>(`/api/v1/incidents/${id}`),
  evidenceUrl: (id: string) =>
    apiRequest<{
      configured: boolean;
      method: string;
      objectKey: string;
      url: string | null;
      expiresAt: string;
      message: string;
    }>(`/api/v1/incidents/${id}/evidence-url`),
  updateStatus: (
    id: string,
    payload: {
      status: IncidentStatus;
      assignedTo?: string | null;
      notes?: string | null;
      falsePositiveReason?: string | null;
    }
  ) =>
    apiRequest<Incident>(`/api/v1/incidents/${id}/status`, {
      method: "PATCH",
      body: JSON.stringify(payload),
    }),
};

export const analyticsApi = {
  summary: (topZonesLimit = 5) =>
    apiRequest<AnalyticsSummary>(`/api/v1/analytics/summary?topZonesLimit=${topZonesLimit}`),
  timeSeries: (bucket: "day" | "week" = "day") =>
    apiRequest<TimeSeriesPoint[]>(`/api/v1/analytics/incidents/timeseries?bucket=${bucket}`),
  exportCsv: () => downloadFile("/api/v1/analytics/reports/incidents.csv", "incidents-report.csv"),
  exportPdf: () => downloadFile("/api/v1/analytics/reports/incidents.pdf", "incidents-report.pdf"),
};

export const licencesApi = {
  get: (id: string) => apiRequest<Licence>(`/api/v1/licences/${id}`),
  create: (payload: {
    tenantId: string;
    siteId: string;
    maxCameras: number;
    modules: LicenceModule[];
    startDate: string;
    expiryDate: string;
  }) =>
    apiRequest<Licence>("/api/v1/licences", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  extend: (id: string, newExpiryDate: string) =>
    apiRequest<Licence>(`/api/v1/licences/${id}/extend`, {
      method: "POST",
      body: JSON.stringify({ newExpiryDate }),
    }),
  suspend: (id: string) =>
    apiRequest<Licence>(`/api/v1/licences/${id}/suspend`, {
      method: "POST",
    }),
};

export const subscriptionsApi = {
  listPlans: () =>
    apiRequest<import("@/types").SubscriptionPlan[]>("/api/v1/subscriptions/plans"),
  overview: () =>
    apiRequest<import("@/types").PlatformTenantOverview[]>("/api/v1/subscriptions/overview"),
  issueCommand: (
    subscriptionId: string,
    payload: {
      commandType: import("@/types").RemoteCommandType;
      reason?: string;
      newExpiryDate?: string;
      maxCameras?: number;
      enabledModules?: string[];
    }
  ) =>
    apiRequest<import("@/types").RemoteCommand>(
      `/api/v1/subscriptions/${subscriptionId}/commands`,
      { method: "POST", body: JSON.stringify(payload) }
    ),
  verifyApplyCommand: (
    commandId: string,
    payload: {
      payloadBase64: string;
      signatureBase64: string;
      algorithm: string;
    }
  ) =>
    apiRequest<import("@/types").RemoteCommand>(
      `/api/v1/subscriptions/commands/${commandId}/verify-apply`,
      { method: "POST", body: JSON.stringify(payload) }
    ),
};
