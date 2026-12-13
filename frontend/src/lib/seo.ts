export const SITE_URL =
  process.env.NEXT_PUBLIC_SITE_URL?.trim().replace(/\/+$/, "") || "https://libmanager.in";

export const SITE_NAME = "LibManager";
export const ORGANIZATION_LEGAL_NAME = "LibManager Technologies Private Limited";
export const SUPPORT_EMAIL = "support@libmanager.in";
export const GRIEVANCE_EMAIL = "grievance@libmanager.in";

export function canonicalUrl(pathname: string): string {
  const clean = pathname.startsWith("/") ? pathname : `/${pathname}`;
  return `${SITE_URL}${clean === "/" ? "" : clean}`;
}
