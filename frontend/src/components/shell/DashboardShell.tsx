"use client";

import * as React from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import {
  Bell,
  Building2,
  CalendarCheck,
  ChevronLeft,
  ChevronRight,
  CreditCard,
  FileBarChart2,
  Grid2x2,
  IndianRupee,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquare,
  Plus,
  RefreshCw,
  Settings,
  UserCog,
  Users,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import { AddFixedStudentModal } from "@/components/modals/AddFixedStudentModal";
import { AddFloatingStudentModal } from "@/components/modals/AddFloatingStudentModal";
import { ShiftSeatModal } from "@/components/modals/ShiftSeatModal";
import { UpgradePlanModal } from "@/components/modals/UpgradePlanModal";
import { INDIAN_LANGUAGES, type SupportedLocale, useAppLocale } from "@/i18n/I18nProvider";
import { apiFetch, clearAuthSession, getStoredBranchId, setStoredBranchId } from "@/lib/api";
import type { Branch, DashboardOverview, ProfileResponse } from "@/lib/types";
import { cn } from "@/lib/utils";

export function DashboardShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const queryClient = useQueryClient();
  const tNav = useTranslations("nav");
  const tTop = useTranslations("topbar");
  const { locale, setLocale } = useAppLocale();

  const [collapsed, setCollapsed] = React.useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = React.useState(false);
  const [activeBranchId, setActiveBranchId] = React.useState<string>("");
  const [fixedModalOpen, setFixedModalOpen] = React.useState(false);
  const [floatingModalOpen, setFloatingModalOpen] = React.useState(false);
  const [shiftSeatOpen, setShiftSeatOpen] = React.useState(false);
  const [upgradeModalOpen, setUpgradeModalOpen] = React.useState(false);
  const [notifOpen, setNotifOpen] = React.useState(false);

  const profileQuery = useQuery({
    queryKey: ["profile"],
    queryFn: () => apiFetch<ProfileResponse>("/api/v1/profile"),
  });

  const branchesQuery = useQuery({
    queryKey: ["branches"],
    queryFn: () => apiFetch<Branch[]>("/api/v1/settings/branches"),
  });

  const overviewQuery = useQuery({
    queryKey: ["dashboard-overview", activeBranchId],
    queryFn: () => apiFetch<DashboardOverview>("/api/v1/dashboard/overview"),
  });

  React.useEffect(() => {
    const branches = branchesQuery.data;
    const stored = getStoredBranchId();
    if (branches && branches.length > 0) {
      const validStored = stored && branches.some((b) => b.id === stored) ? stored : null;
      const resolvedId = validStored ?? branches[0]!.id;
      if (resolvedId !== stored) {
        setStoredBranchId(resolvedId);
      }
      setActiveBranchId(resolvedId);
    } else if (stored) {
      setActiveBranchId(stored);
    }
  }, [branchesQuery.data]);

  React.useEffect(() => {
    if (!mobileMenuOpen && !notifOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        setMobileMenuOpen(false);
        setNotifOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [mobileMenuOpen, notifOpen]);

  const handleBranchChange = (nextBranchId: string) => {
    if (nextBranchId === "__ADD_BRANCH__") {
      const tier = profileQuery.data?.planTier;
      if (tier === "BASIC" || tier === "MINI") {
        setUpgradeModalOpen(true);
      } else {
        router.push("/dashboard/profile?tab=branch");
      }
      return;
    }
    setStoredBranchId(nextBranchId);
    setActiveBranchId(nextBranchId);
    queryClient.invalidateQueries();
  };

  const handleLogout = async () => {
    try {
      await apiFetch("/api/v1/auth/logout", { method: "POST", body: JSON.stringify({}) });
    } catch {
      // Proceed with local token cleanup even if server session already expired
    }
    clearAuthSession();
    router.replace("/login");
  };

  const navItems = [
    { href: "/dashboard", label: tNav("dashboard"), icon: LayoutDashboard },
    { href: "/dashboard/attendance", label: tNav("attendance"), icon: CalendarCheck },
    { href: "/dashboard/students", label: tNav("students"), icon: Users },
    { href: "/dashboard/seats", label: tNav("seats"), icon: Grid2x2 },
    { href: "/dashboard/messages", label: tNav("messages"), icon: MessageSquare },
    { href: "/dashboard/expenses", label: tNav("expenses"), icon: CreditCard },
    { href: "/dashboard/report", label: tNav("report"), icon: FileBarChart2 },
    { href: "/dashboard/revenue", label: tNav("revenue"), icon: IndianRupee },
    { href: "/dashboard/profile", label: tNav("profile"), icon: UserCog },
    { href: "/dashboard/settings", label: tNav("settings"), icon: Settings },
  ];

  const pendingCount = overviewQuery.data?.pendingQrRequests.length ?? 0;

  return (
    <div className="flex min-h-screen bg-slate-50 text-slate-900">
      <a href="#main-content" className="visually-hidden rounded bg-blue-600 px-3 py-2 text-white">
        Skip to main content
      </a>

      {/* Desktop + Mobile Sidebar */}
      <aside
        className={cn(
          "fixed inset-y-0 left-0 z-40 flex flex-col border-r border-slate-200 bg-slate-900 text-slate-100 transition-all duration-200 lg:static",
          collapsed ? "w-18" : "w-60",
          mobileMenuOpen ? "translate-x-0" : "-translate-x-full lg:translate-x-0"
        )}
      >
        <div className="flex h-16 items-center justify-between border-b border-slate-800 px-4">
          {!collapsed ? (
            <div className="truncate">
              <span className="text-base font-bold tracking-tight text-white">LibManager</span>
              <p className="truncate text-xs text-slate-400">
                {profileQuery.data?.organizationName ?? "Reading Room SaaS"}
              </p>
            </div>
          ) : (
            <span className="mx-auto text-lg font-bold text-white">LM</span>
          )}
          <button
            type="button"
            aria-label={collapsed ? "Expand sidebar" : "Collapse sidebar"}
            aria-expanded={!collapsed}
            onClick={() => setCollapsed((c) => !c)}
            className="hidden h-8 w-8 items-center justify-center rounded-lg text-slate-400 hover:bg-slate-800 hover:text-white lg:inline-flex cursor-pointer"
          >
            {collapsed ? <ChevronRight className="h-4 w-4" /> : <ChevronLeft className="h-4 w-4" />}
          </button>
        </div>

        <nav aria-label="Primary" className="flex-1 space-y-1 overflow-y-auto p-3">
          {navItems.map((item) => {
            const active = pathname === item.href;
            const Icon = item.icon;
            return (
              <Link
                key={item.href}
                href={item.href}
                onClick={() => setMobileMenuOpen(false)}
                className={cn(
                  "flex min-h-11 items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                  active
                    ? "bg-blue-600 text-white"
                    : "text-slate-300 hover:bg-slate-800 hover:text-white"
                )}
              >
                <Icon className="h-4 w-4 shrink-0" />
                {!collapsed ? <span className="truncate">{item.label}</span> : null}
              </Link>
            );
          })}
        </nav>

        <div className="border-t border-slate-800 p-3">
          <button
            type="button"
            onClick={handleLogout}
            className="flex min-h-11 w-full items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-slate-300 hover:bg-red-950/60 hover:text-red-200 cursor-pointer"
          >
            <LogOut className="h-4 w-4 shrink-0" />
            {!collapsed ? <span>{tNav("logout")}</span> : null}
          </button>
        </div>
      </aside>

      {mobileMenuOpen ? (
        <button
          type="button"
          aria-label="Close navigation menu"
          onClick={() => setMobileMenuOpen(false)}
          className="fixed inset-0 z-30 bg-slate-900/50 lg:hidden"
        />
      ) : null}

      <div className="flex min-w-0 flex-1 flex-col">
        {/* Global Top Action Bar */}
        <header className="sticky top-0 z-20 flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 bg-white px-4 py-2.5 shadow-2xs">
          <div className="flex items-center gap-2.5">
            <button
              type="button"
              aria-label="Open menu"
              onClick={() => setMobileMenuOpen(true)}
              className="inline-flex h-10 w-10 items-center justify-center rounded-lg border border-slate-200 text-slate-700 lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>

            <div className="flex items-center gap-1.5">
              <Building2 className="h-4 w-4 text-slate-500" />
              <label htmlFor="branch-switcher" className="visually-hidden">
                {tTop("selectBranch")}
              </label>
              <select
                id="branch-switcher"
                value={activeBranchId}
                onChange={(e) => handleBranchChange(e.target.value)}
                className="min-h-10 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-sm font-medium text-slate-800"
              >
                {(branchesQuery.data ?? []).map((b) => (
                  <option key={b.id} value={b.id}>
                    {b.name}
                  </option>
                ))}
                <option value="__ADD_BRANCH__">{tTop("addBranch")}</option>
              </select>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Button size="sm" variant="primary" onClick={() => setFixedModalOpen(true)}>
              <Plus className="h-3.5 w-3.5" />
              {tTop("addStudent").replace(/^\+\s*/, "")}
            </Button>
            <Button size="sm" variant="secondary" onClick={() => setFloatingModalOpen(true)}>
              <Plus className="h-3.5 w-3.5" />
              {tTop("addFloating").replace(/^\+\s*/, "")}
            </Button>
            <Button size="sm" variant="outline" onClick={() => setShiftSeatOpen(true)}>
              <RefreshCw className="h-3.5 w-3.5" />
              {tTop("shiftSeat")}
            </Button>

            <label htmlFor="global-lang-select" className="visually-hidden">
              Select Language
            </label>
            <select
              id="global-lang-select"
              value={locale}
              onChange={(e) => setLocale(e.target.value as SupportedLocale)}
              className="min-h-9 rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs font-medium text-slate-700"
            >
              {INDIAN_LANGUAGES.map((lang) => (
                <option key={lang.code} value={lang.code}>
                  {lang.nativeLabel}
                </option>
              ))}
            </select>

            <div className="relative">
              <button
                type="button"
                aria-label={tTop("notifications")}
                aria-expanded={notifOpen}
                onClick={() => setNotifOpen((o) => !o)}
                className="relative inline-flex h-10 w-10 items-center justify-center rounded-lg border border-slate-200 text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                <Bell className="h-4 w-4" />
                {pendingCount > 0 ? (
                  <span className="absolute -right-1 -top-1 flex h-5 min-w-5 items-center justify-center rounded-full bg-red-600 px-1 text-[11px] font-bold text-white">
                    {pendingCount}
                  </span>
                ) : null}
              </button>

              {notifOpen ? (
                <div className="absolute right-0 mt-2 w-80 rounded-xl border border-slate-200 bg-white p-3 shadow-xl z-50">
                  <div className="flex items-center justify-between border-b border-slate-100 pb-2">
                    <h2 className="text-sm font-semibold text-slate-900">{tTop("notifications")}</h2>
                    <button
                      type="button"
                      onClick={() => setNotifOpen(false)}
                      className="text-xs text-slate-500 hover:text-slate-900"
                    >
                      Close
                    </button>
                  </div>
                  <div className="mt-2 max-h-64 space-y-2 overflow-y-auto">
                    {pendingCount === 0 ? (
                      <p className="py-4 text-center text-xs text-slate-500">
                        No pending QR registration requests.
                      </p>
                    ) : (
                      overviewQuery.data?.pendingQrRequests.map((req) => (
                        <div key={req.studentId} className="rounded-lg bg-slate-50 p-2.5 text-xs">
                          <p className="font-semibold text-slate-900">{req.name}</p>
                          <p className="text-slate-600">{req.phone}</p>
                          <Link
                            href="/dashboard"
                            onClick={() => setNotifOpen(false)}
                            className="mt-1 inline-block font-medium text-blue-600 hover:underline"
                          >
                            Review &amp; Approve
                          </Link>
                        </div>
                      ))
                    )}
                  </div>
                </div>
              ) : null}
            </div>
          </div>
        </header>

        <main id="main-content" tabIndex={-1} className="flex-1 p-4 sm:p-6">
          {children}
        </main>
      </div>

      <AddFixedStudentModal open={fixedModalOpen} onClose={() => setFixedModalOpen(false)} />
      <AddFloatingStudentModal
        open={floatingModalOpen}
        onClose={() => setFloatingModalOpen(false)}
      />
      <ShiftSeatModal open={shiftSeatOpen} onClose={() => setShiftSeatOpen(false)} />
      <UpgradePlanModal open={upgradeModalOpen} onClose={() => setUpgradeModalOpen(false)} />
    </div>
  );
}
