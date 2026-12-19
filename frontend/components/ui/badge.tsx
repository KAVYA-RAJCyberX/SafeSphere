import { cn } from "@/lib/utils";

type Tone = "neutral" | "critical" | "warning" | "ok" | "info";

const toneStyles: Record<Tone, string> = {
  neutral: "bg-muted text-muted-foreground border-border",
  critical: "bg-red-500/15 text-red-700 dark:text-red-400 border-red-500/30",
  warning: "bg-amber-500/15 text-amber-700 dark:text-amber-400 border-amber-500/30",
  ok: "bg-green-500/15 text-green-700 dark:text-green-400 border-green-500/30",
  info: "bg-blue-500/15 text-blue-700 dark:text-blue-400 border-blue-500/30",
};

export function Badge({
  children,
  tone = "neutral",
  className,
}: {
  children: React.ReactNode;
  tone?: Tone;
  className?: string;
}) {
  return (
    <span
      className={cn(
        "inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-medium",
        toneStyles[tone],
        className
      )}
    >
      {children}
    </span>
  );
}

export function statusTone(status: string): Tone {
  switch (status.toUpperCase()) {
    case "OPEN":
    case "CRITICAL":
    case "EXPIRED":
    case "SUSPENDED":
    case "OFFLINE":
      return "critical";
    case "ACKNOWLEDGED":
    case "GRACE_PERIOD":
    case "EXPIRING_SOON":
    case "WARNING":
      return "warning";
    case "RESOLVED":
    case "ACTIVE":
    case "ONLINE":
    case "OK":
      return "ok";
    case "FALSE_POSITIVE":
      return "info";
    default:
      return "neutral";
  }
}
