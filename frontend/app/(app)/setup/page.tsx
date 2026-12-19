"use client";

import React, { useState } from "react";
import Link from "next/link";
import { CheckCircle2, ChevronLeft, ChevronRight } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";

const STEPS = [
  { title: "1. Welcome", desc: "SafeSphere AI is an advisory safety analytics layer. It never replaces certified safety or fire systems." },
  { title: "2. Activate Subscription", desc: "Enter your customer activation code and verify your signed licence on the Licence page.", href: "/licence" },
  { title: "3. Register Installation", desc: "Bind this factory edge server installation ID to your customer tenant." },
  { title: "4. Add Factory / Site", desc: "Create your first factory or warehouse site with local timezone.", href: "/sites" },
  { title: "5. Connect First Camera", desc: "Detect a USB webcam or add an RTSP/IP camera.", href: "/cameras" },
  { title: "6. Test Camera Connection", desc: "Confirm frames are reachable on Live Cameras (browser preview) and AI Engine.", href: "/live-cameras" },
  { title: "7. Select AI Detection Modules", desc: "Enable licensed modules (ZONE, PPE, FIRE_SMOKE, VEHICLE)." },
  { title: "8. Verify AI Model Availability", desc: "Person baseline (HOG) requires validation. Helmet, vest, fire, smoke, and vehicle models are currently MODEL_NOT_CONFIGURED until trained ONNX weights are installed." },
  { title: "9. Configure Zones", desc: "Draw restricted-area and PPE polygon zones over camera snapshots.", href: "/cameras" },
  { title: "10. Run a Test", desc: "Stream approved test footage and confirm an incident appears on Incidents and Dashboard.", href: "/incidents" },
  { title: "11. Finish Setup", desc: "Your installation is ready for advisory monitoring.", href: "/dashboard" },
];

export default function SetupWizardPage() {
  const [idx, setIdx] = useState(0);
  const step = STEPS[idx];

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Customer Setup Wizard</h1>
          <p className="text-sm text-muted-foreground">Guided 11-step onboarding for new factory installations</p>
        </div>
        <Badge tone="info">
          Step {idx + 1} / {STEPS.length}
        </Badge>
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2 text-lg">
            <CheckCircle2 className="h-5 w-5 text-primary" />
            {step.title}
          </CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <p className="text-sm text-muted-foreground">{step.desc}</p>
          {idx === 7 && (
            <div className="flex flex-wrap gap-2">
              <Badge tone="warning">person: VALIDATION_REQUIRED</Badge>
              <Badge tone="critical">helmet: MODEL_NOT_CONFIGURED</Badge>
              <Badge tone="critical">safety_vest: MODEL_NOT_CONFIGURED</Badge>
              <Badge tone="critical">fire: MODEL_NOT_CONFIGURED</Badge>
              <Badge tone="critical">smoke: MODEL_NOT_CONFIGURED</Badge>
              <Badge tone="critical">vehicle: MODEL_NOT_CONFIGURED</Badge>
            </div>
          )}
          {step.href && (
            <Link href={step.href}>
              <Button variant="outline" size="sm">Open Page</Button>
            </Link>
          )}
        </CardContent>
      </Card>

      <div className="flex justify-between">
        <Button variant="outline" disabled={idx === 0} onClick={() => setIdx((i) => Math.max(0, i - 1))}>
          <ChevronLeft className="h-4 w-4" /> Previous
        </Button>
        <Button disabled={idx === STEPS.length - 1} onClick={() => setIdx((i) => Math.min(STEPS.length - 1, i + 1))}>
          Next <ChevronRight className="h-4 w-4" />
        </Button>
      </div>
    </div>
  );
}
