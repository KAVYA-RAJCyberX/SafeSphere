import { expect, test } from "@playwright/test";

/**
 * End-to-end smoke flow: login -> create camera -> see incident page.
 * Requires running frontend (http://localhost:3000), backend, and E2E_EMAIL/E2E_PASSWORD env vars.
 */
test("login -> create camera -> see incident view", async ({ page }) => {
  const email = process.env.E2E_EMAIL;
  const password = process.env.E2E_PASSWORD;
  const tenantSlug = process.env.E2E_TENANT_SLUG || "";
  test.skip(!email || !password, "Set E2E_EMAIL and E2E_PASSWORD to run E2E test");

  await page.goto("/login");
  await page.getByPlaceholder("admin@company.com").fill(email!);
  await page.getByPlaceholder("Enter password").fill(password!);
  if (tenantSlug) {
    await page.getByPlaceholder("e.g. acme-india").fill(tenantSlug);
  }
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page).toHaveURL(/\/dashboard/);

  // Navigate to Cameras and add a camera if a site exists
  await page.getByRole("link", { name: "Cameras", exact: true }).click();
  await expect(page.getByRole("heading", { name: /Cameras & Zones/i })).toBeVisible();
  const camName = `E2E Cam ${Date.now()}`;
  const siteSelect = page.locator("select").first();
  const optionCount = await siteSelect.locator("option").count();
  if (optionCount > 1) {
    await siteSelect.selectOption({ index: 1 });
    await page.getByPlaceholder("Camera name").fill(camName);
    await page.getByPlaceholder("rtsp://camera-host:554/stream1").fill("rtsp://localhost:8554/cam1");
    await page.getByRole("button", { name: "Add Camera" }).click();
    await expect(page.getByText(camName)).toBeVisible();
  }

  // Navigate to Incidents and confirm page renders cleanly
  await page.getByRole("link", { name: "Incidents" }).click();
  await expect(page.getByRole("heading", { name: "Incidents" })).toBeVisible();
});
