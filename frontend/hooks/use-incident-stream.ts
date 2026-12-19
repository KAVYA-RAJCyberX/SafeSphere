"use client";

import { useEffect, useState } from "react";
import { API_BASE_URL, getAccessToken } from "@/lib/api/client";
import type { Incident } from "@/types";

export interface LiveIncidentEvent {
  eventType: "incident-created" | "incident-updated" | "incident-escalated";
  incident: Incident;
  receivedAt: string;
}

export function useIncidentStream(enabled: boolean) {
  const [events, setEvents] = useState<LiveIncidentEvent[]>([]);
  const [connected, setConnected] = useState(false);

  useEffect(() => {
    if (!enabled) return;
    const token = getAccessToken();
    if (!token) return;

    const controller = new AbortController();
    let cancelled = false;

    async function connect() {
      try {
        const res = await fetch(`${API_BASE_URL}/api/v1/incidents/stream`, {
          headers: {
            Authorization: `Bearer ${token}`,
            Accept: "text/event-stream",
          },
          signal: controller.signal,
        });
        if (!res.ok || !res.body) {
          if (!cancelled) setConnected(false);
          return;
        }
        if (!cancelled) setConnected(true);

        const reader = res.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";
        let currentEvent = "incident-updated";

        while (!cancelled) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          const lines = buffer.split("\n");
          buffer = lines.pop() ?? "";

          for (const raw of lines) {
            const line = raw.trim();
            if (line.startsWith("event:")) {
              currentEvent = line.slice(6).trim();
            } else if (line.startsWith("data:")) {
              const data = line.slice(5).trim();
              if (!data) continue;
              try {
                const incident = JSON.parse(data) as Incident;
                const eventType = (
                  ["incident-created", "incident-updated", "incident-escalated"].includes(
                    currentEvent
                  )
                    ? currentEvent
                    : "incident-updated"
                ) as LiveIncidentEvent["eventType"];
                setEvents((prev) =>
                  [{ eventType, incident, receivedAt: new Date().toISOString() }, ...prev].slice(
                    0,
                    20
                  )
                );
              } catch {
                // ignore non-JSON keepalive
              }
            }
          }
        }
      } catch {
        if (!cancelled) setConnected(false);
      }
    }

    connect();
    return () => {
      cancelled = true;
      controller.abort();
    };
  }, [enabled]);

  return { events, connected };
}
