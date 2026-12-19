import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Badge, statusTone } from "@/components/ui/badge";
import { EmptyState, ErrorState } from "@/components/ui/states";

describe("UI status components", () => {
  it("maps safety statuses to expected tones", () => {
    expect(statusTone("OPEN")).toBe("critical");
    expect(statusTone("ACKNOWLEDGED")).toBe("warning");
    expect(statusTone("RESOLVED")).toBe("ok");
    expect(statusTone("FALSE_POSITIVE")).toBe("info");
  });

  it("renders Badge, EmptyState, and ErrorState", () => {
    render(
      <>
        <Badge tone="critical">OPEN</Badge>
        <EmptyState title="No incidents" description="All clear" />
        <ErrorState message="Backend offline" />
      </>
    );
    expect(screen.getByText("OPEN")).toBeInTheDocument();
    expect(screen.getByText("No incidents")).toBeInTheDocument();
    expect(screen.getByText("Backend offline")).toBeInTheDocument();
  });
});
