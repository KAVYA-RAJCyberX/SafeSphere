export type Role =
  | "PLATFORM_ADMIN"
  | "PLATFORM_SUPPORT"
  | "TENANT_ADMIN"
  | "SITE_MANAGER"
  | "SAFETY_OFFICER"
  | "VIEWER";

export type SubscriptionState =
  | "ACTIVE"
  | "PAYMENT_PENDING"
  | "GRACE_PERIOD"
  | "SUSPENDED"
  | "EXPIRED"
  | "REACTIVATION_REQUIRED";

export type RemoteCommandType =
  | "ACTIVATE"
  | "SUSPEND"
  | "REACTIVATE"
  | "RENEW"
  | "UPDATE_LIMITS"
  | "UPDATE_MODULES";

export interface PlatformTenantOverview {
  tenantId: string;
  tenantName: string;
  tenantSlug: string;
  tenantStatus: string;
  subscriptionId: string | null;
  installationId: string | null;
  subscriptionState: string;
  maxCameras: number;
  registeredCameras: number;
  onlineEdgeDevices: number;
  totalEdgeDevices: number;
  lastHeartbeatAt: string | null;
  softwareVersion: string | null;
  enabledModules: string[];
  expiryDate: string | null;
  gracePeriodDays: number;
}

export interface RemoteCommand {
  id: string;
  tenantId: string;
  subscriptionId: string;
  installationId: string;
  commandType: RemoteCommandType;
  payloadBase64: string;
  signatureBase64: string;
  algorithm: string;
  nonce: string;
  issuedAt: string;
  expiresAt: string;
  status: string;
  previousState: string | null;
  newState: string | null;
  appliedAt: string | null;
  resultMessage: string | null;
}

export interface SubscriptionPlan {
  id: string;
  code: string;
  name: string;
  billingTerm: string;
  maxCameras: number;
  maxSites: number;
  maxUsers: number;
  enabledModules: string[];
  evidenceStorageGb: number;
  retentionDays: number;
  supportLevel: string;
  active: boolean;
}

export type IncidentStatus =
  | "OPEN"
  | "ACKNOWLEDGED"
  | "RESOLVED"
  | "FALSE_POSITIVE";

export type LicenceModule = "PPE" | "FIRE_SMOKE" | "ZONE" | "VEHICLE";

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
}

export interface UserProfile {
  id: string;
  tenantId: string;
  email: string;
  role: Role;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Tenant {
  id: string;
  name: string;
  slug: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface Site {
  id: string;
  tenantId: string;
  name: string;
  location: string | null;
  timezone: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface Camera {
  id: string;
  tenantId: string;
  siteId: string;
  name: string;
  zoneName: string | null;
  status: string;
}

export interface PolygonPoint {
  x: number;
  y: number;
}

export interface CameraZone {
  id: string;
  cameraId: string;
  name: string;
  ruleType: "RESTRICTED_AREA" | "PPE_REQUIRED";
  polygonPoints: PolygonPoint[];
}

export interface Incident {
  id: string;
  tenantId: string;
  eventId: string;
  status: IncidentStatus;
  assignedTo: string | null;
  notes: string | null;
  falsePositiveReason: string | null;
  acknowledgedAt: string | null;
  resolvedAt: string | null;
  escalatedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface BreakdownCount {
  key: string;
  label: string;
  count: number;
}

export interface TimeSeriesPoint {
  periodStart: string;
  count: number;
}

export interface AnalyticsSummary {
  totalIncidents: number;
  averageAcknowledgeSeconds: number;
  falsePositiveRate: number;
  byType: BreakdownCount[];
  bySite: BreakdownCount[];
  byCamera: BreakdownCount[];
  topRepeatingZones: BreakdownCount[];
}

export interface Licence {
  id: string;
  tenantId: string;
  siteId: string;
  maxCameras: number;
  modules: LicenceModule[];
  startDate: string;
  expiryDate: string;
  status: string;
  inGracePeriod: boolean;
  modulesEnabled: boolean;
  expiringSoonFlaggedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ApiErrorBody {
  timestamp?: string;
  status: number;
  error: string;
  message: string;
  path?: string;
}
