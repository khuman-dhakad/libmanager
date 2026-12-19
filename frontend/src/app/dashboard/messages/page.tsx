"use client";

import * as React from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { Megaphone, MessageSquare } from "lucide-react";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input, Label, Select, Textarea } from "@/components/ui/form-controls";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError } from "@/lib/api";
import type { CursorPage, MessagesOverview, Shift, StudentSummaryItem, WaTemplateCategory } from "@/lib/types";

const QUICK_CATEGORIES = [
  "Active Students",
  "Shift-wise Message",
  "All Students",
  "Upcoming Subscription End",
  "Floating Students",
  "Fixed Students",
  "Payment Due",
] as const;

export default function MessagesPage() {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [selectedCategory, setSelectedCategory] = React.useState<string>("Active Students");
  const [targetShiftId, setTargetShiftId] = React.useState("");
  const [title, setTitle] = React.useState("");
  const [body, setBody] = React.useState("");

  // Utility WhatsApp dispatch state
  const [waStudentId, setWaStudentId] = React.useState("");
  const [waCategory, setWaCategory] = React.useState<WaTemplateCategory>("UTILITY_DUE");
  const [waLang, setWaLang] = React.useState<"en" | "hi">("en");
  const [waBlockedDetail, setWaBlockedDetail] = React.useState<string | null>(null);

  const overviewQuery = useQuery({
    queryKey: ["messages-overview"],
    queryFn: () => apiFetch<MessagesOverview>("/api/v1/messages"),
  });

  const shiftsQuery = useQuery({
    queryKey: ["settings-shifts"],
    queryFn: () => apiFetch<Shift[]>("/api/v1/settings/shifts"),
  });

  const studentsQuery = useQuery({
    queryKey: ["messages-students"],
    queryFn: () => apiFetch<CursorPage<StudentSummaryItem>>("/api/v1/students?limit=50"),
  });

  const publishMutation = useMutation({
    mutationFn: () =>
      apiFetch("/api/v1/messages/announcement", {
        method: "POST",
        body: JSON.stringify({
          audienceSegment: selectedCategory,
          targetShiftId: selectedCategory === "Shift-wise Message" && targetShiftId ? targetShiftId : null,
          title: title.trim(),
          body: body.trim(),
        }),
      }),
    onSuccess: () => {
      setTitle("");
      setBody("");
      queryClient.invalidateQueries({ queryKey: ["messages-overview"] });
      notify("Free in-app student announcement published.");
    },
    onError: (err) => notify(err instanceof ApiError ? err.detail : "Publish failed", "error"),
  });

  const waDispatchMutation = useMutation({
    mutationFn: () => {
      const endpoint =
        waCategory === "UTILITY_EXPIRY"
          ? "/api/v1/messages/whatsapp-expiry"
          : "/api/v1/messages/whatsapp-due";
      return apiFetch<{ dispatched: boolean; status: string; message: string }>(endpoint, {
        method: "POST",
        body: JSON.stringify({
          studentId: waStudentId,
          templateCategory: waCategory,
          languageCode: waLang,
        }),
      });
    },
    onSuccess: (res) => {
      if (!res.dispatched) {
        setWaBlockedDetail(res.message);
        notify(res.message || "WhatsApp dispatch blocked", "error");
        return;
      }
      setWaBlockedDetail(null);
      queryClient.invalidateQueries({ queryKey: ["messages-overview"] });
      notify("WhatsApp Utility template dispatched.");
    },
    onError: (err) => {
      const msg = err instanceof ApiError ? err.detail : "WhatsApp dispatch blocked";
      setWaBlockedDetail(msg);
      notify(msg, "error");
    },
  });

  const quota = overviewQuery.data?.waMonthlyQuota ?? 0;
  const used = overviewQuery.data?.waMonthlyUsed ?? 0;
  const remaining = Math.max(0, quota - used);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-bold text-slate-900">Messages &amp; Announcements</h1>
        <div className="flex items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2 text-xs">
          <span className="text-slate-500">WhatsApp Monthly Quota:</span>
          <strong className="text-slate-900">
            {remaining} remaining ({used} / {quota} used)
          </strong>
        </div>
      </div>

      <div className="grid gap-5 lg:grid-cols-12">
        {/* Left Sidebar: Quick Action Categories */}
        <Card className="lg:col-span-4">
          <CardHeader>
            <CardTitle>Quick Action Categories</CardTitle>
          </CardHeader>
          <CardContent className="space-y-1.5">
            {QUICK_CATEGORIES.map((cat) => (
              <button
                key={cat}
                type="button"
                onClick={() => setSelectedCategory(cat)}
                className={`flex min-h-10 w-full items-center justify-between rounded-lg px-3 text-left text-sm font-medium cursor-pointer ${
                  selectedCategory === cat
                    ? "bg-slate-900 text-white"
                    : "bg-slate-50 text-slate-700 hover:bg-slate-100"
                }`}
              >
                <span>{cat}</span>
                <Badge variant="success">₹0 In-App</Badge>
              </button>
            ))}
          </CardContent>
        </Card>

        {/* Right Workspace: Free In-App Announcement vs Utility WhatsApp */}
        <div className="space-y-5 lg:col-span-8">
          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <div>
                <CardTitle className="flex items-center gap-2">
                  <Megaphone className="h-4 w-4 text-emerald-600" />
                  Free In-App Student Announcement
                </CardTitle>
                <p className="text-xs text-slate-500">
                  Target Segment: <strong>{selectedCategory}</strong>
                </p>
              </div>
              <Badge variant="success">Free In-App (₹0)</Badge>
            </CardHeader>
            <CardContent>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  if (selectedCategory === "Shift-wise Message" && !targetShiftId) {
                    notify("Please select a target shift.", "error");
                    return;
                  }
                  if (!title.trim() || !body.trim()) {
                    notify("Announcement title and message are required.", "error");
                    return;
                  }
                  publishMutation.mutate();
                }}
                className="space-y-3"
              >
                {selectedCategory === "Shift-wise Message" ? (
                  <div>
                    <Label htmlFor="msg-shift">Target Shift</Label>
                    <Select
                      id="msg-shift"
                      value={targetShiftId}
                      onChange={(e) => setTargetShiftId(e.target.value)}
                      required
                    >
                      <option value="">Select shift...</option>
                      {(shiftsQuery.data ?? []).map((s) => (
                        <option key={s.id} value={s.id}>
                          {s.name}
                        </option>
                      ))}
                    </Select>
                  </div>
                ) : null}

                <div>
                  <Label htmlFor="ann-title">Announcement Title</Label>
                  <Input
                    id="ann-title"
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    placeholder="e.g., Library Timing Notice"
                    required
                  />
                </div>
                <div>
                  <Label htmlFor="ann-body">Message</Label>
                  <Textarea
                    id="ann-body"
                    value={body}
                    onChange={(e) => setBody(e.target.value)}
                    placeholder="Write notice visible inside Student PWA..."
                    required
                  />
                </div>
                <Button type="submit" variant="success" disabled={publishMutation.isPending}>
                  {publishMutation.isPending ? "Publishing..." : "Publish Free In-App Announcement"}
                </Button>
              </form>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <div>
                <CardTitle className="flex items-center gap-2">
                  <MessageSquare className="h-4 w-4 text-blue-600" />
                  WhatsApp Cloud API Utility Dispatch
                </CardTitle>
                <p className="text-xs text-slate-500">
                  Strictly pre-approved Meta Utility templates only (₹0.1357/msg incl. GST; Marketing disabled).
                </p>
              </div>
              <Badge variant="info">WhatsApp Utility Quota</Badge>
            </CardHeader>
            <CardContent>
              {waBlockedDetail ? (
                <div
                  role="alert"
                  className="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-amber-300 bg-amber-50 px-3 py-2 text-xs text-amber-900"
                >
                  <span>Upgrade Required: {waBlockedDetail}</span>
                  <Link href="/dashboard/settings" className="font-semibold text-blue-700 underline">
                    Upgrade Plan
                  </Link>
                </div>
              ) : null}
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  waDispatchMutation.mutate();
                }}
                className="grid gap-3 sm:grid-cols-3"
              >
                <div>
                  <Label htmlFor="wa-student">Student</Label>
                  <Select
                    id="wa-student"
                    value={waStudentId}
                    onChange={(e) => {
                      setWaStudentId(e.target.value);
                      setWaBlockedDetail(null);
                    }}
                    required
                  >
                    <option value="">Choose student...</option>
                    {(studentsQuery.data?.items ?? []).map((st) => (
                      <option key={st.id} value={st.id}>
                        {st.name} ({st.memberCode})
                      </option>
                    ))}
                  </Select>
                </div>
                <div>
                  <Label htmlFor="wa-tpl">Utility Template</Label>
                  <Select
                    id="wa-tpl"
                    value={waCategory}
                    onChange={(e) => {
                      setWaCategory(e.target.value as WaTemplateCategory);
                      setWaBlockedDetail(null);
                    }}
                  >
                    <option value="UTILITY_DUE">Payment Due Notice (Mini/Pro)</option>
                    <option value="UTILITY_EXPIRY">Seat Expiry Reminder (Pro)</option>
                  </Select>
                </div>
                <div>
                  <Label htmlFor="wa-lang">Template Language</Label>
                  <Select
                    id="wa-lang"
                    value={waLang}
                    onChange={(e) => setWaLang(e.target.value as "en" | "hi")}
                  >
                    <option value="en">English (en)</option>
                    <option value="hi">हिन्दी (hi)</option>
                  </Select>
                </div>
                <div className="sm:col-span-3">
                  <Button type="submit" variant="primary" disabled={waDispatchMutation.isPending}>
                    {waDispatchMutation.isPending ? "Sending..." : "Send Utility WhatsApp Message"}
                  </Button>
                </div>
              </form>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Recent Delivery &amp; Announcement Logs</CardTitle>
            </CardHeader>
            <CardContent className="space-y-2">
              {(overviewQuery.data?.whatsappLogs ?? []).map((log) => (
                <div key={log.id} className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 text-xs">
                  <div>
                    <p className="font-semibold text-slate-900">
                      {log.studentName} ({log.memberCode}) — {log.templateCategory}
                    </p>
                    <p className="text-slate-500">Lang: {log.languageCode}</p>
                  </div>
                  <Badge variant={log.status === "FAILED" ? "danger" : "info"}>{log.status}</Badge>
                </div>
              ))}
              {(overviewQuery.data?.announcements ?? []).map((ann) => (
                <div key={ann.id} className="flex items-center justify-between rounded-lg border border-emerald-100 bg-emerald-50/40 p-2.5 text-xs">
                  <div>
                    <p className="font-semibold text-slate-900">{ann.title}</p>
                    <p className="text-slate-600">{ann.body}</p>
                  </div>
                  <Badge variant="success">₹0 • {ann.audienceSegment}</Badge>
                </div>
              ))}
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  );
}
