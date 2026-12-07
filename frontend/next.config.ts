import type { NextConfig } from "next";
import { withSentryConfig } from "@sentry/nextjs/config";

const useStandalone =
  process.env.NEXT_OUTPUT_MODE === "standalone" || process.platform !== "win32";

const nextConfig: NextConfig = {
  ...(useStandalone ? { output: "standalone" as const } : {}),
  reactStrictMode: true,
  poweredByHeader: false,
};

export default withSentryConfig(nextConfig, {
  org: process.env.SENTRY_ORG,
  project: process.env.SENTRY_PROJECT,
  silent: !process.env.CI,
  widenClientFileUpload: true,
  sourcemaps: {
    disable: !process.env.SENTRY_AUTH_TOKEN,
  },
});
