"use client";

import * as React from "react";
import { useSearchParams } from "next/navigation";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Building2,
  Copy,
  FileCheck2,
  ImagePlus,
  Layers,
  MessageCircleHeart,
  Plus,
  ShieldCheck,
  SlidersHorizontal,
  Star,
  Trash2,
  User,
} from "lucide-react";
import { apiFetch, ApiError } from "@/lib/api";
import type {
  Branch,
  BranchFacilities,
  MembershipRole,
  ProfileResponse,
  SeatMapResponse,
  Shift,
  StudentFormFieldRequirement,
} from "@/lib/types";
import { formatInr, todayIsoDate } from "@/lib/utils";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input, Label, Select, Textarea } from "@/components/ui/form-controls";
import { NativeDialog } from "@/components/ui/dialog";
import { QueryErrorState } from "@/components/ui/query-error-state";
import { useToast } from "@/components/ui/toast";

type ProfileTab =
  | "personal"
  | "access"
  | "branch"
  | "library"
  | "student-form"
  | "branding"
  | "terms"
  | "feedback";

interface BranchMembershipItem {
  id: string;
  organizationId: string;
  branchId: string | null;
  userId: string;
  role: MembershipRole;
  permissions: Record<string, boolean>;
  active: boolean;
  createdAt?: string;
}

const ALL_PERMISSIONS: Array<{ key: string; label: string }> = [
  { key: "STUDENT_CREATE", label: "Admit Students" },
  { key: "STUDENT_UPDATE", label: "View & Edit Students" },
  { key: "STUDENT_APPROVE_QR", label: "Approve / Reject QR Requests" },
  { key: "ALLOCATION_ASSIGN_OR_SHIFT", label: "Assign / Shift Student Seats" },
  { key: "PAYMENT_RECORD", label: "Record Fees / Renewals / Dues" },
  { key: "PAYMENT_VIEW_HISTORY", label: "View Payment History" },
  { key: "ATTENDANCE_MARK", label: "Mark Attendance" },
  { key: "SEAT_LAYOUT_MANAGE", label: "Manage Floors & Seats" },
  { key: "SHIFT_MANAGE", label: "Manage Shifts" },
  { key: "EXPENSE_VIEW", label: "View Expenses" },
  { key: "EXPENSE_CREATE", label: "Create / Edit Expenses" },
  { key: "REPORTS_VIEW", label: "View Revenue & Daily Report" },
  { key: "REPORTS_EXPORT", label: "Export PDF / CSV Reports" },
  { key: "BRANCH_SETTINGS_UPDATE", label: "Edit Branch Settings" },
  { key: "ORG_MANAGE_STAFF", label: "Manage Staff Access" },
  { key: "ORG_MANAGE_BRANCHES", label: "Manage Multi-Branches" },
  { key: "ORG_MANAGE_BILLING", label: "Manage Billing & Plan" },
];

const STUDENT_FORM_FIELDS: Array<{ key: string; label: string }> = [
  { key: "fatherName", label: "Father / Guardian Name" },
  { key: "dob", label: "Date of Birth" },
  { key: "email", label: "Email Address" },
  { key: "address", label: "Residential Address" },
  { key: "qualification", label: "Current Qualification" },
  { key: "examGoal", label: "Target Competitive Exam (UPSC/SSC/NEET/JEE)" },
  { key: "emergencyContact", label: "Emergency Contact Number" },
  { key: "aadhaarNumber", label: "Aadhaar Number (AES-256 Encrypted)" },
  { key: "photoUpload", label: "Passport Photo Upload" },
  { key: "aadhaarDocUpload", label: "Aadhaar ID Document Upload" },
  { key: "remarks", label: "Remarks / Special Notes" },
];

const FACILITY_ITEMS: Array<{ key: keyof BranchFacilities; label: string }> = [
  { key: "wifi", label: "High-Speed Wi-Fi" },
  { key: "ac", label: "Air Conditioning (AC)" },
  { key: "water_cooler", label: "RO / Cold Water" },
  { key: "cctv", label: "24x7 CCTV Surveillance" },
  { key: "library", label: "Quiet Study Hall" },
  { key: "washroom", label: "Clean Washrooms" },
];

function ProfileContent() {
  const { notify } = useToast();
  const queryClient = useQueryClient();
  const searchParams = useSearchParams();
  const initialTab = (searchParams.get("tab") as ProfileTab | null) ?? "personal";

  const [activeTab, setActiveTab] = React.useState<ProfileTab>(initialTab);

  React.useEffect(() => {
    const qTab = searchParams.get("tab") as ProfileTab | null;
    if (qTab) setActiveTab(qTab);
  }, [searchParams]);

  const profileQuery = useQuery({
    queryKey: ["profile"],
    queryFn: () => apiFetch<ProfileResponse>("/api/v1/profile"),
  });

  const branchesQuery = useQuery({
    queryKey: ["branches"],
    queryFn: () => apiFetch<Branch[]>("/api/v1/settings/branches"),
  });

  const currentBranch = React.useMemo(() => {
    const list = branchesQuery.data ?? [];
    if (typeof window !== "undefined") {
      const storedId = window.localStorage.getItem("libmanager_active_branch_id");
      const found = list.find((b) => b.id === storedId);
      if (found) return found;
    }
    return list[0] ?? null;
  }, [branchesQuery.data]);

  const seatMapQuery = useQuery({
    queryKey: ["seat-map", currentBranch?.id, todayIsoDate()],
    queryFn: () => apiFetch<SeatMapResponse>(`/api/v1/seats/map?date=${todayIsoDate()}`),
    enabled: activeTab === "library",
  });

  const shiftsQuery = useQuery({
    queryKey: ["shifts", currentBranch?.id],
    queryFn: () => apiFetch<Shift[]>("/api/v1/settings/shifts"),
    enabled: activeTab === "library",
  });

  const accessQuery = useQuery({
    queryKey: ["staff-access"],
    queryFn: () => apiFetch<BranchMembershipItem[]>("/api/v1/settings/access"),
    enabled: activeTab === "access",
    retry: false,
  });

  const formConfigQuery = useQuery({
    queryKey: ["student-form-config", currentBranch?.id],
    queryFn: () =>
      apiFetch<Record<string, StudentFormFieldRequirement>>("/api/v1/settings/student-form"),
    enabled: activeTab === "student-form",
  });

  // Tab 1: Personal Details state
  const [pName, setPName] = React.useState("");
  const [pWaPhone, setPWaPhone] = React.useState("");
  const [pEmail, setPEmail] = React.useState("");
  const [pOrgName, setPOrgName] = React.useState("");
  const [savingProfile, setSavingProfile] = React.useState(false);

  React.useEffect(() => {
    if (profileQuery.data) {
      setPName(profileQuery.data.name ?? "");
      setPWaPhone(profileQuery.data.whatsappPhone ?? "");
      setPEmail(profileQuery.data.email ?? "");
      setPOrgName(profileQuery.data.organizationName ?? "");
    }
  }, [profileQuery.data]);

  // Tab 2: Staff Access modals
  const [inviteOpen, setInviteOpen] = React.useState(false);
  const [editMember, setEditMember] = React.useState<BranchMembershipItem | null>(null);
  const [staffName, setStaffName] = React.useState("");
  const [staffPhone, setStaffPhone] = React.useState("");
  const [staffEmail, setStaffEmail] = React.useState("");
  const [staffRole, setStaffRole] = React.useState<MembershipRole>("STAFF_OPERATOR");
  const [staffBranchId, setStaffBranchId] = React.useState("");
  const [staffPerms, setStaffPerms] = React.useState<Record<string, boolean>>({});
  const [staffActive, setStaffActive] = React.useState(true);

  // Tab 3: Create Branch modal
  const [addBranchOpen, setAddBranchOpen] = React.useState(false);
  const [nbName, setNbName] = React.useState("");
  const [nbAddress, setNbAddress] = React.useState("");
  const [nbCity, setNbCity] = React.useState("");
  const [nbState, setNbState] = React.useState("");
  const [nbPincode, setNbPincode] = React.useState("");
  const [nbPhone, setNbPhone] = React.useState("");
  const [nbEmail, setNbEmail] = React.useState("");

  // Tab 4: Current Branch Details + Floors + Seats + Shifts
  const [bName, setBName] = React.useState("");
  const [bAddress, setBAddress] = React.useState("");
  const [bCity, setBCity] = React.useState("");
  const [bState, setBState] = React.useState("");
  const [bPincode, setBPincode] = React.useState("");
  const [bPhone, setBPhone] = React.useState("");
  const [bEmail, setBEmail] = React.useState("");
  const [bBufferDays, setBBufferDays] = React.useState("3");
  const [bFacilities, setBFacilities] = React.useState<BranchFacilities>({
    wifi: true,
    ac: true,
    water_cooler: true,
    cctv: true,
    library: true,
    washroom: true,
  });

  // Tab 7: Terms & Conditions
  const [termsList, setTermsList] = React.useState<string[]>([]);
  const [newTermText, setNewTermText] = React.useState("");

  React.useEffect(() => {
    if (currentBranch) {
      setBName(currentBranch.name);
      setBAddress(currentBranch.address);
      setBCity(currentBranch.city);
      setBState(currentBranch.state);
      setBPincode(currentBranch.pincode);
      setBPhone(currentBranch.contactPhone);
      setBEmail(currentBranch.email ?? "");
      setBBufferDays(String(currentBranch.bufferDays));
      setBFacilities(currentBranch.facilities);
      setTermsList(currentBranch.termsAndConditions ?? []);
    }
  }, [currentBranch]);

  const [floorName, setFloorName] = React.useState("");
  const [floorPrefix, setFloorPrefix] = React.useState("S");
  const [floorOrder, setFloorOrder] = React.useState("1");

  const [bulkFloorId, setBulkFloorId] = React.useState("");
  const [bulkPrefix, setBulkPrefix] = React.useState("S");
  const [bulkStart, setBulkStart] = React.useState("1");
  const [bulkEnd, setBulkEnd] = React.useState("50");

  React.useEffect(() => {
    const firstFloor = seatMapQuery.data?.floors?.[0];
    if (firstFloor && !bulkFloorId) {
      setBulkFloorId(firstFloor.floorId);
      setBulkPrefix(firstFloor.prefix || "S");
    }
  }, [seatMapQuery.data?.floors, bulkFloorId]);

  const [shiftModalOpen, setShiftModalOpen] = React.useState(false);
  const [editingShift, setEditingShift] = React.useState<Shift | null>(null);
  const [shName, setShName] = React.useState("");
  const [shStart, setShStart] = React.useState("06:00");
  const [shEnd, setShEnd] = React.useState("14:00");
  const [shOvernight, setShOvernight] = React.useState(false);
  const [shFee, setShFee] = React.useState("600");
  const [shActive, setShActive] = React.useState(true);

  // Tab 5: Student form config
  const [formConfig, setFormConfig] = React.useState<Record<string, StudentFormFieldRequirement>>({});
  React.useEffect(() => {
    if (formConfigQuery.data) {
      setFormConfig(formConfigQuery.data);
    }
  }, [formConfigQuery.data]);

  // Tab 6: Logo & Signature previews
  const [logoPreviewUrl, setLogoPreviewUrl] = React.useState<string | null>(null);
  const [sigPreviewUrl, setSigPreviewUrl] = React.useState<string | null>(null);
  const [uploadingAsset, setUploadingAsset] = React.useState<"BRANCH_LOGO" | "BRANCH_SIGNATURE" | null>(
    null
  );

  // Tab 8: Feedback
  const [fbRating, setFbRating] = React.useState(5);
  const [fbCategory, setFbCategory] = React.useState("Feature Request");
  const [fbMessage, setFbMessage] = React.useState("");
  const [fbSending, setFbSending] = React.useState(false);

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingProfile(true);
    try {
      await apiFetch("/api/v1/profile", {
        method: "PUT",
        body: JSON.stringify({
          name: pName.trim(),
          whatsappPhone: pWaPhone.trim() || null,
          email: pEmail.trim() || null,
          organizationName: pOrgName.trim(),
        }),
      });
      notify("Personal & organization details updated");
      await queryClient.invalidateQueries({ queryKey: ["profile"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Update failed", "error");
    } finally {
      setSavingProfile(false);
    }
  };

  const handleInviteStaff = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await apiFetch("/api/v1/settings/access", {
        method: "POST",
        body: JSON.stringify({
          name: staffName.trim(),
          phone: staffPhone.trim(),
          email: staffEmail.trim() || null,
          role: staffRole,
          branchId: staffBranchId || currentBranch?.id || null,
          permissions: staffPerms,
        }),
      });
      notify("Staff member invited cleanly");
      setInviteOpen(false);
      await queryClient.invalidateQueries({ queryKey: ["staff-access"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to invite staff", "error");
    }
  };

  const handleUpdateAccess = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editMember) return;
    try {
      await apiFetch(`/api/v1/settings/access/${editMember.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          role: staffRole,
          permissions: staffPerms,
          active: staffActive,
        }),
      });
      notify("Permissions updated");
      setEditMember(null);
      await queryClient.invalidateQueries({ queryKey: ["staff-access"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to update access", "error");
    }
  };

  const handleCreateBranch = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await apiFetch("/api/v1/settings/branches", {
        method: "POST",
        body: JSON.stringify({
          name: nbName.trim(),
          address: nbAddress.trim(),
          city: nbCity.trim(),
          state: nbState.trim(),
          pincode: nbPincode.trim(),
          contactPhone: nbPhone.trim(),
          email: nbEmail.trim() || null,
          bufferDays: 3,
          facilities: bFacilities,
          termsAndConditions: termsList,
        }),
      });
      notify("New branch created");
      setAddBranchOpen(false);
      await queryClient.invalidateQueries({ queryKey: ["branches"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to create branch", "error");
    }
  };

  const handleSaveBranchDetails = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await apiFetch("/api/v1/settings/branches/current", {
        method: "PUT",
        body: JSON.stringify({
          name: bName.trim(),
          address: bAddress.trim(),
          city: bCity.trim(),
          state: bState.trim(),
          pincode: bPincode.trim(),
          contactPhone: bPhone.trim(),
          email: bEmail.trim() || null,
          bufferDays: Number(bBufferDays),
          facilities: bFacilities,
          termsAndConditions: termsList,
        }),
      });
      notify("Branch details saved");
      await queryClient.invalidateQueries({ queryKey: ["branches"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to update branch", "error");
    }
  };

  const handleCreateFloor = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const created = await apiFetch<{ id: string }>("/api/v1/settings/branches/floors", {
        method: "POST",
        body: JSON.stringify({
          name: floorName.trim(),
          prefix: floorPrefix.trim() || "S",
          sortOrder: Number(floorOrder) || 1,
        }),
      });
      notify("Floor added");
      setFloorName("");
      setBulkFloorId(created.id);
      await queryClient.invalidateQueries({ queryKey: ["seat-map"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Failed to create floor", "error");
    }
  };

  const handleBulkSeats = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const res = await apiFetch<{
        createdCount: number;
        newBracket: string;
        bracketChanged: boolean;
      }>("/api/v1/settings/branches/seats/bulk", {
        method: "POST",
        body: JSON.stringify({
          floorId: bulkFloorId,
          prefix: bulkPrefix.trim() || "S",
          startNumber: Number(bulkStart),
          endNumber: Number(bulkEnd),
        }),
      });
      notify(
        `Generated ${res.createdCount} seats (${res.newBracket.replace("_", " ")} bracket${res.bracketChanged ? " updated" : ""})`
      );
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["seat-map"] }),
        queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] }),
      ]);
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Seat generation failed", "error");
    }
  };

  const openNewShift = () => {
    setEditingShift(null);
    setShName("");
    setShStart("06:00");
    setShEnd("14:00");
    setShOvernight(false);
    setShFee("600");
    setShActive(true);
    setShiftModalOpen(true);
  };

  const openEditShift = (sh: Shift) => {
    setEditingShift(sh);
    setShName(sh.name);
    setShStart(sh.startTime.slice(0, 5));
    setShEnd(sh.endTime.slice(0, 5));
    setShOvernight(sh.overnight);
    setShFee(String(sh.defaultFee));
    setShActive(sh.active);
    setShiftModalOpen(true);
  };

  const handleSaveShift = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const payload = {
        name: shName.trim(),
        startTime: shStart,
        endTime: shEnd,
        overnight: shOvernight,
        defaultFee: Number(shFee),
        active: shActive,
      };
      if (editingShift) {
        await apiFetch(`/api/v1/settings/shifts/${editingShift.id}`, {
          method: "PUT",
          body: JSON.stringify(payload),
        });
        notify("Shift updated");
      } else {
        await apiFetch("/api/v1/settings/shifts", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        notify("Shift created");
      }
      setShiftModalOpen(false);
      await queryClient.invalidateQueries({ queryKey: ["shifts"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to save shift", "error");
    }
  };

  const handleSaveFormConfig = async () => {
    try {
      await apiFetch("/api/v1/settings/student-form", {
        method: "PUT",
        body: JSON.stringify(formConfig),
      });
      notify("Student registration form fields saved");
      await queryClient.invalidateQueries({ queryKey: ["student-form-config"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Failed to save form config", "error");
    }
  };

  const handleAssetUpload = async (
    category: "BRANCH_LOGO" | "BRANCH_SIGNATURE",
    file: File | undefined
  ) => {
    if (!file) return;
    setUploadingAsset(category);
    try {
      const ext = file.name.split(".").pop()?.toLowerCase() ?? "png";
      const presign = await apiFetch<{ objectKey: string; url: string }>(
        "/api/v1/settings/assets/presign",
        {
          method: "POST",
          body: JSON.stringify({
            category,
            contentType: file.type || "image/png",
            fileExtension: ext,
          }),
        }
      );

      const putRes = await fetch(presign.url, {
        method: "PUT",
        headers: { "Content-Type": file.type || "image/png" },
        body: file,
      });
      if (!putRes.ok) {
        throw new Error(`Storage upload returned HTTP ${putRes.status}`);
      }

      const confirmed = await apiFetch<{ objectKey: string; url: string }>(
        "/api/v1/settings/assets/presign",
        {
          method: "POST",
          body: JSON.stringify({
            category,
            confirmObjectKey: presign.objectKey,
          }),
        }
      );

      if (category === "BRANCH_LOGO") setLogoPreviewUrl(confirmed.url);
      else setSigPreviewUrl(confirmed.url);
      notify(`${category === "BRANCH_LOGO" ? "Branch Logo" : "Signature"} uploaded`);
      await queryClient.invalidateQueries({ queryKey: ["branches"] });
    } catch (err) {
      notify(
        err instanceof Error ? err.message : "Presigned upload failed (check S3/R2 storage CORS)",
        "error"
      );
    } finally {
      setUploadingAsset(null);
    }
  };

  const handleSaveTerms = async () => {
    try {
      await apiFetch("/api/v1/settings/terms", {
        method: "PUT",
        body: JSON.stringify({ terms: termsList }),
      });
      notify("Terms and conditions updated");
      await queryClient.invalidateQueries({ queryKey: ["branches"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to update terms", "error");
    }
  };

  const handleFeedbackSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFbSending(true);
    try {
      await apiFetch("/api/v1/settings/feedback", {
        method: "POST",
        body: JSON.stringify({
          rating: fbRating,
          category: fbCategory,
          message: fbMessage.trim(),
        }),
      });
      notify("Thank you! Your feedback has been submitted to our product team.");
      setFbMessage("");
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to send feedback", "error");
    } finally {
      setFbSending(false);
    }
  };

  const tabs: Array<{ id: ProfileTab; label: string; icon: React.ComponentType<{ className?: string }> }> = [
    { id: "personal", label: "Personal Details", icon: User },
    { id: "access", label: "Manage Access", icon: ShieldCheck },
    { id: "branch", label: "Manage Branch", icon: Building2 },
    { id: "library", label: "Library Details", icon: Layers },
    { id: "student-form", label: "Student Form", icon: SlidersHorizontal },
    { id: "branding", label: "Logo & Signature", icon: ImagePlus },
    { id: "terms", label: "Terms & Conditions", icon: FileCheck2 },
    { id: "feedback", label: "Feedback", icon: MessageCircleHeart },
  ];

  const publicJoinUrl =
    currentBranch && typeof window !== "undefined"
      ? `${window.location.origin}/join/${currentBranch.qrRegistrationSlug}`
      : "";

  if (profileQuery.isError || branchesQuery.isError) {
    return (
      <QueryErrorState
        error={profileQuery.error ?? branchesQuery.error}
        onRetry={() => {
          void profileQuery.refetch();
          void branchesQuery.refetch();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-slate-900">Profile &amp; Branch Configuration</h1>
        <p className="text-sm text-slate-500">
          Manage owner account, RBAC staff permissions, floors, bulk seats, shifts, and branding
        </p>
      </div>

      {/* Horizontal Scrollable 8 Tabs */}
      <div
        className="flex gap-1.5 overflow-x-auto border-b border-slate-200 pb-2"
        role="tablist"
        aria-label="Profile sections"
      >
        {tabs.map((tab) => {
          const Icon = tab.icon;
          const active = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => setActiveTab(tab.id)}
              className={`inline-flex min-h-11 shrink-0 items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors cursor-pointer ${
                active
                  ? "bg-blue-600 text-white"
                  : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
              }`}
            >
              <Icon className="h-4 w-4" />
              {tab.label}
            </button>
          );
        })}
      </div>

      {/* 1. Personal Details */}
      {activeTab === "personal" ? (
        <Card className="max-w-2xl">
          <CardHeader>
            <CardTitle>Owner &amp; Organization Profile</CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleSaveProfile} className="space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <Label htmlFor="prof-name">Your Full Name</Label>
                  <Input
                    id="prof-name"
                    required
                    value={pName}
                    onChange={(e) => setPName(e.target.value)}
                  />
                </div>
                <div>
                  <Label htmlFor="prof-phone">Registered Mobile (Read-Only)</Label>
                  <Input id="prof-phone" disabled value={profileQuery.data?.phone ?? ""} />
                </div>
              </div>
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <Label htmlFor="prof-wa">WhatsApp Business Contact</Label>
                  <Input
                    id="prof-wa"
                    placeholder="+91..."
                    value={pWaPhone}
                    onChange={(e) => setPWaPhone(e.target.value)}
                  />
                </div>
                <div>
                  <Label htmlFor="prof-email">Email Address</Label>
                  <Input
                    id="prof-email"
                    type="email"
                    value={pEmail}
                    onChange={(e) => setPEmail(e.target.value)}
                  />
                </div>
              </div>
              <div>
                <Label htmlFor="prof-org">Organization Name</Label>
                <Input
                  id="prof-org"
                  required
                  value={pOrgName}
                  onChange={(e) => setPOrgName(e.target.value)}
                />
              </div>
              <Button type="submit" variant="primary" disabled={savingProfile}>
                {savingProfile ? "Saving..." : "Save Profile"}
              </Button>
            </form>
          </CardContent>
        </Card>
      ) : null}

      {/* 2. Manage Access (RBAC Matrix) */}
      {activeTab === "access" ? (
        <Card>
          <CardHeader className="flex flex-row items-center justify-between gap-2">
            <div>
              <CardTitle>Staff &amp; Branch Admin Access</CardTitle>
              <p className="text-xs text-slate-500 mt-1">
                Assign fine-grained RBAC permissions across branches
              </p>
            </div>
            <Button
              variant="primary"
              onClick={() => {
                setStaffName("");
                setStaffPhone("");
                setStaffEmail("");
                setStaffRole("STAFF_OPERATOR");
                setStaffBranchId(currentBranch?.id ?? "");
                setStaffPerms({
                  STUDENT_CREATE: true,
                  STUDENT_UPDATE: true,
                  STUDENT_APPROVE_QR: true,
                  ALLOCATION_ASSIGN_OR_SHIFT: true,
                  PAYMENT_RECORD: true,
                  ATTENDANCE_MARK: true,
                });
                setInviteOpen(true);
              }}
            >
              <Plus className="h-4 w-4" />
              Invite Staff
            </Button>
          </CardHeader>
          <CardContent className="p-0">
            {accessQuery.error instanceof ApiError && accessQuery.error.status === 403 ? (
              <p className="p-6 text-sm text-amber-800">{accessQuery.error.detail}</p>
            ) : (
              <div
                className="table-wrapper"
                role="region"
                tabIndex={0}
                aria-label="Staff RBAC access list"
              >
                <table className="w-full border-collapse text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                    <tr>
                      <th scope="col" className="px-4 py-3 font-semibold">User ID</th>
                      <th scope="col" className="px-4 py-3 font-semibold">Role</th>
                      <th scope="col" className="px-4 py-3 font-semibold">Enabled Permissions</th>
                      <th scope="col" className="px-4 py-3 font-semibold">Status</th>
                      <th scope="col" className="px-4 py-3 font-semibold text-right">Manage</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {(accessQuery.data ?? []).map((member) => {
                      const activeCount = Object.values(member.permissions ?? {}).filter(Boolean).length;
                      return (
                        <tr key={member.id} className="hover:bg-slate-50">
                          <td className="px-4 py-3 font-mono text-xs text-slate-700">{member.userId}</td>
                          <td className="px-4 py-3">
                            <Badge variant={member.role === "ORG_OWNER" ? "purple" : "info"}>
                              {member.role}
                            </Badge>
                          </td>
                          <td className="px-4 py-3 text-slate-600">{activeCount} permissions enabled</td>
                          <td className="px-4 py-3">
                            <Badge variant={member.active ? "success" : "danger"}>
                              {member.active ? "ACTIVE" : "DISABLED"}
                            </Badge>
                          </td>
                          <td className="px-4 py-3 text-right">
                            <Button
                              variant="outline"
                              size="sm"
                              onClick={() => {
                                setEditMember(member);
                                setStaffRole(member.role);
                                setStaffPerms({ ...(member.permissions ?? {}) });
                                setStaffActive(member.active);
                              }}
                            >
                              Edit Permissions
                            </Button>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </CardContent>
        </Card>
      ) : null}

      {/* 3. Manage Branch */}
      {activeTab === "branch" ? (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-base font-semibold text-slate-900">Your Library Branches</h2>
            <Button variant="primary" onClick={() => setAddBranchOpen(true)}>
              <Plus className="h-4 w-4" />
              Add Branch
            </Button>
          </div>
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {(branchesQuery.data ?? []).map((branch) => {
              const isSelected = currentBranch?.id === branch.id;
              return (
                <Card key={branch.id} className={isSelected ? "border-blue-500 ring-1 ring-blue-500" : ""}>
                  <CardHeader className="flex flex-row items-start justify-between gap-2">
                    <div>
                      <CardTitle>{branch.name}</CardTitle>
                      <p className="text-xs text-slate-500 mt-1">
                        {branch.address}, {branch.city}, {branch.state} - {branch.pincode}
                      </p>
                    </div>
                    {isSelected ? <Badge variant="info">Active</Badge> : null}
                  </CardHeader>
                  <CardContent className="space-y-3 text-sm">
                    <p className="text-slate-600">Contact: {branch.contactPhone}</p>
                    <div className="rounded-lg bg-slate-50 p-3">
                      <p className="text-xs font-medium text-slate-500">Public QR Registration Link</p>
                      <div className="mt-1 flex items-center justify-between gap-2">
                        <code className="truncate text-xs text-blue-700">
                          /join/{branch.qrRegistrationSlug}
                        </code>
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            if (typeof window !== "undefined") {
                              navigator.clipboard.writeText(
                                `${window.location.origin}/join/${branch.qrRegistrationSlug}`
                              );
                              notify("Copied QR registration link");
                            }
                          }}
                        >
                          <Copy className="h-3.5 w-3.5" />
                          Copy
                        </Button>
                      </div>
                    </div>
                  </CardContent>
                </Card>
              );
            })}
          </div>
          {publicJoinUrl ? (
            <p className="text-xs text-slate-500">
              Active branch QR self-registration URL: <span className="font-mono">{publicJoinUrl}</span>
            </p>
          ) : null}
        </div>
      ) : null}

      {/* 4. Library Details (Facilities, Buffer Days, Floors, Bulk Seats, Shifts) */}
      {activeTab === "library" ? (
        <div className="space-y-6">
          <Card>
            <CardHeader>
              <CardTitle>Branch Info, Buffer Days &amp; Facilities</CardTitle>
            </CardHeader>
            <CardContent>
              <form onSubmit={handleSaveBranchDetails} className="space-y-4">
                <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
                  <div>
                    <Label htmlFor="br-name">Branch Name</Label>
                    <Input id="br-name" required value={bName} onChange={(e) => setBName(e.target.value)} />
                  </div>
                  <div>
                    <Label htmlFor="br-phone">Contact Phone</Label>
                    <Input id="br-phone" required value={bPhone} onChange={(e) => setBPhone(e.target.value)} />
                  </div>
                  <div>
                    <Label htmlFor="br-buffer">Buffer Days after Expiry</Label>
                    <Input
                      id="br-buffer"
                      type="number"
                      min={0}
                      max={30}
                      value={bBufferDays}
                      onChange={(e) => setBBufferDays(e.target.value)}
                    />
                  </div>
                </div>
                <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                  <div className="sm:col-span-2">
                    <Label htmlFor="br-addr">Address</Label>
                    <Input id="br-addr" required value={bAddress} onChange={(e) => setBAddress(e.target.value)} />
                  </div>
                  <div>
                    <Label htmlFor="br-email">Branch Email</Label>
                    <Input id="br-email" type="email" value={bEmail} onChange={(e) => setBEmail(e.target.value)} />
                  </div>
                </div>
                <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                  <div>
                    <Label htmlFor="br-city">City</Label>
                    <Input id="br-city" required value={bCity} onChange={(e) => setBCity(e.target.value)} />
                  </div>
                  <div>
                    <Label htmlFor="br-state">State</Label>
                    <Input id="br-state" required value={bState} onChange={(e) => setBState(e.target.value)} />
                  </div>
                  <div>
                    <Label htmlFor="br-pin">Pincode</Label>
                    <Input id="br-pin" required value={bPincode} onChange={(e) => setBPincode(e.target.value)} />
                  </div>
                </div>
                <div>
                  <p className="mb-2 text-sm font-medium text-slate-700">Available Facilities</p>
                  <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
                    {FACILITY_ITEMS.map((fac) => (
                      <label
                        key={fac.key}
                        className="flex min-h-11 items-center gap-2 rounded-lg border border-slate-200 px-3 py-2 text-sm text-slate-700 cursor-pointer"
                      >
                        <input
                          type="checkbox"
                          checked={bFacilities[fac.key]}
                          onChange={(e) =>
                            setBFacilities((prev) => ({ ...prev, [fac.key]: e.target.checked }))
                          }
                        />
                        <span>{fac.label}</span>
                      </label>
                    ))}
                  </div>
                </div>
                <Button type="submit" variant="primary">
                  Save Branch Details
                </Button>
              </form>
            </CardContent>
          </Card>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            {/* Create Floor */}
            <Card>
              <CardHeader>
                <CardTitle>Floors / Reading Halls ({seatMapQuery.data?.floors?.length ?? 0})</CardTitle>
              </CardHeader>
              <CardContent className="space-y-4">
                <form onSubmit={handleCreateFloor} className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                  <div className="sm:col-span-2">
                    <Label htmlFor="fl-name">Floor Name</Label>
                    <Input
                      id="fl-name"
                      required
                      placeholder="First Floor AC Hall"
                      value={floorName}
                      onChange={(e) => setFloorName(e.target.value)}
                    />
                  </div>
                  <div>
                    <Label htmlFor="fl-prefix">Prefix</Label>
                    <Input
                      id="fl-prefix"
                      required
                      placeholder="S"
                      value={floorPrefix}
                      onChange={(e) => setFloorPrefix(e.target.value)}
                    />
                  </div>
                  <div>
                    <Label htmlFor="fl-order">Sort Order</Label>
                    <Input
                      id="fl-order"
                      type="number"
                      min={1}
                      value={floorOrder}
                      onChange={(e) => setFloorOrder(e.target.value)}
                    />
                  </div>
                  <div className="flex items-end sm:col-span-2">
                    <Button type="submit" variant="outline" className="w-full">
                      <Plus className="h-4 w-4" />
                      Add Floor
                    </Button>
                  </div>
                </form>
                <div className="space-y-1.5 text-sm">
                  {(seatMapQuery.data?.floors ?? []).map((fl) => (
                    <div
                      key={fl.floorId}
                      className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2"
                    >
                      <span className="font-medium text-slate-800">{fl.floorName}</span>
                      <Badge>
                        {fl.prefix}-* ({fl.seats.length} seats)
                      </Badge>
                    </div>
                  ))}
                </div>
              </CardContent>
            </Card>

            {/* Bulk Seat Generator */}
            <Card>
              <CardHeader>
                <CardTitle>Bulk Seat Generator (e.g., S-1 to S-167)</CardTitle>
              </CardHeader>
              <CardContent>
                <form onSubmit={handleBulkSeats} className="space-y-3">
                  <div>
                    <Label htmlFor="blk-floor">Target Floor</Label>
                    <Select
                      id="blk-floor"
                      required
                      value={bulkFloorId}
                      onChange={(e) => setBulkFloorId(e.target.value)}
                    >
                      {(seatMapQuery.data?.floors ?? []).map((fl) => (
                        <option key={fl.floorId} value={fl.floorId}>
                          {fl.floorName} ({fl.seats.length} existing seats)
                        </option>
                      ))}
                    </Select>
                  </div>
                  <div className="grid grid-cols-3 gap-3">
                    <div>
                      <Label htmlFor="blk-prefix">Prefix</Label>
                      <Input
                        id="blk-prefix"
                        value={bulkPrefix}
                        onChange={(e) => setBulkPrefix(e.target.value)}
                      />
                    </div>
                    <div>
                      <Label htmlFor="blk-start">Start #</Label>
                      <Input
                        id="blk-start"
                        type="number"
                        min={1}
                        required
                        value={bulkStart}
                        onChange={(e) => setBulkStart(e.target.value)}
                      />
                    </div>
                    <div>
                      <Label htmlFor="blk-end">End #</Label>
                      <Input
                        id="blk-end"
                        type="number"
                        min={1}
                        required
                        value={bulkEnd}
                        onChange={(e) => setBulkEnd(e.target.value)}
                      />
                    </div>
                  </div>
                  <Button type="submit" variant="primary">
                    Generate Seats
                  </Button>
                </form>
              </CardContent>
            </Card>
          </div>

          {/* Shift Timings */}
          <Card>
            <CardHeader className="flex flex-row items-center justify-between gap-2">
              <CardTitle>Configured Study Shifts</CardTitle>
              <Button variant="primary" size="sm" onClick={openNewShift}>
                <Plus className="h-4 w-4" />
                Add Shift
              </Button>
            </CardHeader>
            <CardContent className="p-0">
              <div
                className="table-wrapper"
                role="region"
                tabIndex={0}
                aria-label="Library shifts table"
              >
                <table className="w-full border-collapse text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                    <tr>
                      <th scope="col" className="px-4 py-3 font-semibold">Shift Name</th>
                      <th scope="col" className="px-4 py-3 font-semibold">Timing</th>
                      <th scope="col" className="px-4 py-3 font-semibold">Overnight</th>
                      <th scope="col" className="px-4 py-3 font-semibold text-right">Monthly Fee</th>
                      <th scope="col" className="px-4 py-3 font-semibold">Status</th>
                      <th scope="col" className="px-4 py-3 font-semibold text-right">Edit</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {(shiftsQuery.data ?? []).map((sh) => (
                      <tr key={sh.id} className="hover:bg-slate-50">
                        <td className="px-4 py-3 font-medium text-slate-900">{sh.name}</td>
                        <td className="px-4 py-3 font-mono text-xs text-slate-600">
                          {sh.startTime.slice(0, 5)} – {sh.endTime.slice(0, 5)}
                        </td>
                        <td className="px-4 py-3 text-slate-600">{sh.overnight ? "Yes" : "No"}</td>
                        <td className="px-4 py-3 text-right font-semibold text-slate-900">
                          {formatInr(sh.defaultFee)}
                        </td>
                        <td className="px-4 py-3">
                          <Badge variant={sh.active ? "success" : "default"}>
                            {sh.active ? "ACTIVE" : "INACTIVE"}
                          </Badge>
                        </td>
                        <td className="px-4 py-3 text-right">
                          <Button variant="outline" size="sm" onClick={() => openEditShift(sh)}>
                            Edit
                          </Button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </CardContent>
          </Card>
        </div>
      ) : null}

      {/* 5. Student Form Config */}
      {activeTab === "student-form" ? (
        <Card>
          <CardHeader className="flex flex-row items-center justify-between gap-2">
            <div>
              <CardTitle>QR Self-Registration Student Form Fields</CardTitle>
              <p className="mt-1 text-xs text-slate-500">
                Customize the 11 optional fields collected on `/join/{currentBranch?.qrRegistrationSlug}`
              </p>
            </div>
            <Button variant="primary" onClick={handleSaveFormConfig}>
              Save Field Rules
            </Button>
          </CardHeader>
          <CardContent>
            <div className="divide-y divide-slate-100">
              {STUDENT_FORM_FIELDS.map((field) => {
                const val = formConfig[field.key] ?? "OPTIONAL";
                return (
                  <div
                    key={field.key}
                    className="flex flex-wrap items-center justify-between gap-3 py-3"
                  >
                    <span className="text-sm font-medium text-slate-800">{field.label}</span>
                    <div className="flex gap-1.5" role="group" aria-label={field.label}>
                      {(["DISABLED", "OPTIONAL", "REQUIRED"] as const).map((req) => (
                        <Button
                          key={req}
                          size="sm"
                          variant={val === req ? "primary" : "outline"}
                          onClick={() =>
                            setFormConfig((prev) => ({
                              ...prev,
                              [field.key]: req,
                            }))
                          }
                        >
                          {req}
                        </Button>
                      ))}
                    </div>
                  </div>
                );
              })}
            </div>
          </CardContent>
        </Card>
      ) : null}

      {/* 6. Logo & Signature */}
      {activeTab === "branding" ? (
        <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
          <Card>
            <CardHeader>
              <CardTitle>Branch Logo (Printed on PDF Receipts)</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <p className="text-xs text-slate-500">
                Current key: <span className="font-mono">{currentBranch?.logoKey ?? "Not uploaded"}</span>
              </p>
              {logoPreviewUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={logoPreviewUrl}
                  alt="Uploaded branch logo"
                  className="h-24 w-auto rounded-lg border border-slate-200 object-contain p-2"
                />
              ) : null}
              <div>
                <Label htmlFor="upload-logo">Upload PNG / JPG Logo</Label>
                <Input
                  id="upload-logo"
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  disabled={uploadingAsset !== null}
                  onChange={(e) => handleAssetUpload("BRANCH_LOGO", e.target.files?.[0])}
                />
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Authorized Signature (Printed on Receipts)</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <p className="text-xs text-slate-500">
                Current key:{" "}
                <span className="font-mono">{currentBranch?.signatureKey ?? "Not uploaded"}</span>
              </p>
              {sigPreviewUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={sigPreviewUrl}
                  alt="Uploaded branch signature"
                  className="h-20 w-auto rounded-lg border border-slate-200 object-contain p-2"
                />
              ) : null}
              <div>
                <Label htmlFor="upload-sig">Upload Signature Image</Label>
                <Input
                  id="upload-sig"
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  disabled={uploadingAsset !== null}
                  onChange={(e) => handleAssetUpload("BRANCH_SIGNATURE", e.target.files?.[0])}
                />
              </div>
            </CardContent>
          </Card>
        </div>
      ) : null}

      {/* 7. Terms & Conditions */}
      {activeTab === "terms" ? (
        <Card className="max-w-3xl">
          <CardHeader className="flex flex-row items-center justify-between gap-2">
            <CardTitle>Library Terms &amp; Conditions</CardTitle>
            <Button variant="primary" onClick={handleSaveTerms}>
              Save Terms
            </Button>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex gap-2">
              <label htmlFor="new-term" className="visually-hidden">
                Add rule
              </label>
              <Input
                id="new-term"
                placeholder="e.g., Strict silence must be maintained inside the study hall."
                value={newTermText}
                onChange={(e) => setNewTermText(e.target.value)}
              />
              <Button
                variant="outline"
                onClick={() => {
                  if (!newTermText.trim()) return;
                  setTermsList((prev) => [...prev, newTermText.trim()]);
                  setNewTermText("");
                }}
              >
                <Plus className="h-4 w-4" />
                Add
              </Button>
            </div>

            <div className="space-y-2">
              {termsList.map((rule, idx) => (
                <div key={idx} className="flex items-center gap-2">
                  <span className="w-6 text-xs font-mono text-slate-400">{idx + 1}.</span>
                  <Input
                    value={rule}
                    onChange={(e) =>
                      setTermsList((prev) => prev.map((r, i) => (i === idx ? e.target.value : r)))
                    }
                  />
                  <Button
                    variant="ghost"
                    size="icon"
                    aria-label={`Remove rule ${idx + 1}`}
                    onClick={() => setTermsList((prev) => prev.filter((_, i) => i !== idx))}
                  >
                    <Trash2 className="h-4 w-4 text-red-600" />
                  </Button>
                </div>
              ))}
              {termsList.length === 0 ? (
                <p className="text-sm text-slate-400">No terms added yet.</p>
              ) : null}
            </div>
          </CardContent>
        </Card>
      ) : null}

      {/* 8. Feedback */}
      {activeTab === "feedback" ? (
        <Card className="max-w-2xl">
          <CardHeader>
            <CardTitle>Share Feedback or Feature Request</CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleFeedbackSubmit} className="space-y-4">
              <div>
                <p className="mb-2 text-sm font-medium text-slate-700">How is your experience?</p>
                <div className="flex gap-2" role="group" aria-label="Star rating">
                  {[1, 2, 3, 4, 5].map((score) => (
                    <button
                      key={score}
                      type="button"
                      aria-label={`${score} stars`}
                      onClick={() => setFbRating(score)}
                      className="rounded-lg p-2 hover:bg-amber-50 cursor-pointer"
                    >
                      <Star
                        className={`h-6 w-6 ${
                          score <= fbRating ? "fill-amber-400 text-amber-400" : "text-slate-300"
                        }`}
                      />
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <Label htmlFor="fb-cat">Category</Label>
                <Select
                  id="fb-cat"
                  value={fbCategory}
                  onChange={(e) => setFbCategory(e.target.value)}
                >
                  <option value="Feature Request">Feature Request</option>
                  <option value="Bug Report">Bug Report</option>
                  <option value="Billing & WhatsApp">Billing &amp; WhatsApp</option>
                  <option value="Praise">Praise</option>
                </Select>
              </div>
              <div>
                <Label htmlFor="fb-msg">Message</Label>
                <Textarea
                  id="fb-msg"
                  required
                  placeholder="Tell us what would make your study hall operations faster..."
                  value={fbMessage}
                  onChange={(e) => setFbMessage(e.target.value)}
                />
              </div>
              <Button type="submit" variant="primary" disabled={fbSending}>
                {fbSending ? "Sending..." : "Submit Feedback"}
              </Button>
            </form>
          </CardContent>
        </Card>
      ) : null}

      {/* Invite / Edit Staff Modal */}
      <NativeDialog
        open={inviteOpen || editMember !== null}
        onClose={() => {
          setInviteOpen(false);
          setEditMember(null);
        }}
        title={editMember ? "Edit Staff Permissions" : "Invite Staff / Branch Admin"}
        size="lg"
      >
        <form onSubmit={editMember ? handleUpdateAccess : handleInviteStaff} className="space-y-4">
          {!editMember ? (
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div>
                <Label htmlFor="stf-name">Staff Name</Label>
                <Input
                  id="stf-name"
                  required
                  value={staffName}
                  onChange={(e) => setStaffName(e.target.value)}
                />
              </div>
              <div>
                <Label htmlFor="stf-phone">Mobile Phone</Label>
                <Input
                  id="stf-phone"
                  required
                  value={staffPhone}
                  onChange={(e) => setStaffPhone(e.target.value)}
                />
              </div>
              <div>
                <Label htmlFor="stf-email">Email</Label>
                <Input
                  id="stf-email"
                  type="email"
                  value={staffEmail}
                  onChange={(e) => setStaffEmail(e.target.value)}
                />
              </div>
              <div>
                <Label htmlFor="stf-br">Branch</Label>
                <Select
                  id="stf-br"
                  value={staffBranchId}
                  onChange={(e) => setStaffBranchId(e.target.value)}
                >
                  {(branchesQuery.data ?? []).map((b) => (
                    <option key={b.id} value={b.id}>
                      {b.name}
                    </option>
                  ))}
                </Select>
              </div>
            </div>
          ) : (
            <label className="flex min-h-11 items-center gap-2 text-sm font-medium text-slate-800 cursor-pointer">
              <input
                type="checkbox"
                checked={staffActive}
                onChange={(e) => setStaffActive(e.target.checked)}
              />
              Membership Active
            </label>
          )}
          <div>
            <Label htmlFor="stf-role">Role</Label>
            <Select
              id="stf-role"
              value={staffRole}
              onChange={(e) => setStaffRole(e.target.value as MembershipRole)}
            >
              <option value="BRANCH_ADMIN">BRANCH_ADMIN</option>
              <option value="STAFF_OPERATOR">STAFF_OPERATOR</option>
              <option value="ORG_OWNER">ORG_OWNER</option>
            </Select>
          </div>
          <div>
            <p className="mb-2 text-sm font-medium text-slate-700">Granular Permission Matrix</p>
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              {ALL_PERMISSIONS.map((perm) => (
                <label
                  key={perm.key}
                  className="flex min-h-10 items-center gap-2 rounded-lg border border-slate-200 px-3 py-1.5 text-xs text-slate-700 cursor-pointer"
                >
                  <input
                    type="checkbox"
                    checked={Boolean(staffPerms[perm.key])}
                    onChange={(e) =>
                      setStaffPerms((prev) => ({ ...prev, [perm.key]: e.target.checked }))
                    }
                  />
                  <span>{perm.label}</span>
                </label>
              ))}
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button
              variant="outline"
              onClick={() => {
                setInviteOpen(false);
                setEditMember(null);
              }}
            >
              Cancel
            </Button>
            <Button type="submit" variant="primary">
              {editMember ? "Save Permissions" : "Send Invite"}
            </Button>
          </div>
        </form>
      </NativeDialog>

      {/* Add Branch Modal */}
      <NativeDialog
        open={addBranchOpen}
        onClose={() => setAddBranchOpen(false)}
        title="Add New Library Branch"
        size="md"
      >
        <form onSubmit={handleCreateBranch} className="space-y-3">
          <div>
            <Label htmlFor="nb-name">Branch Name</Label>
            <Input id="nb-name" required value={nbName} onChange={(e) => setNbName(e.target.value)} />
          </div>
          <div>
            <Label htmlFor="nb-addr">Address</Label>
            <Input
              id="nb-addr"
              required
              value={nbAddress}
              onChange={(e) => setNbAddress(e.target.value)}
            />
          </div>
          <div className="grid grid-cols-3 gap-2">
            <div>
              <Label htmlFor="nb-city">City</Label>
              <Input id="nb-city" required value={nbCity} onChange={(e) => setNbCity(e.target.value)} />
            </div>
            <div>
              <Label htmlFor="nb-state">State</Label>
              <Input
                id="nb-state"
                required
                value={nbState}
                onChange={(e) => setNbState(e.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="nb-pin">Pincode</Label>
              <Input
                id="nb-pin"
                required
                value={nbPincode}
                onChange={(e) => setNbPincode(e.target.value)}
              />
            </div>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <Label htmlFor="nb-phone">Phone</Label>
              <Input id="nb-phone" required value={nbPhone} onChange={(e) => setNbPhone(e.target.value)} />
            </div>
            <div>
              <Label htmlFor="nb-email">Email</Label>
              <Input
                id="nb-email"
                type="email"
                value={nbEmail}
                onChange={(e) => setNbEmail(e.target.value)}
              />
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="outline" onClick={() => setAddBranchOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="primary">
              Create Branch
            </Button>
          </div>
        </form>
      </NativeDialog>

      {/* Shift Create / Edit Modal */}
      <NativeDialog
        open={shiftModalOpen}
        onClose={() => setShiftModalOpen(false)}
        title={editingShift ? "Edit Study Shift" : "Create Study Shift"}
        size="md"
      >
        <form onSubmit={handleSaveShift} className="space-y-4">
          <div>
            <Label htmlFor="sh-name">Shift Name</Label>
            <Input
              id="sh-name"
              required
              placeholder="e.g., Morning Shift"
              value={shName}
              onChange={(e) => setShName(e.target.value)}
            />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <Label htmlFor="sh-start">Start Time</Label>
              <Input
                id="sh-start"
                type="time"
                required
                value={shStart}
                onChange={(e) => setShStart(e.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="sh-end">End Time</Label>
              <Input
                id="sh-end"
                type="time"
                required
                value={shEnd}
                onChange={(e) => setShEnd(e.target.value)}
              />
            </div>
          </div>
          <div>
            <Label htmlFor="sh-fee">Monthly Fee (INR)</Label>
            <Input
              id="sh-fee"
              type="number"
              min={0}
              required
              value={shFee}
              onChange={(e) => setShFee(e.target.value)}
            />
          </div>
          <div className="flex gap-4">
            <label className="flex min-h-10 items-center gap-2 text-sm text-slate-700 cursor-pointer">
              <input
                type="checkbox"
                checked={shOvernight}
                onChange={(e) => setShOvernight(e.target.checked)}
              />
              <span>Overnight Shift (crosses midnight)</span>
            </label>
            <label className="flex min-h-10 items-center gap-2 text-sm text-slate-700 cursor-pointer">
              <input
                type="checkbox"
                checked={shActive}
                onChange={(e) => setShActive(e.target.checked)}
              />
              <span>Active</span>
            </label>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="outline" onClick={() => setShiftModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="primary">
              {editingShift ? "Update Shift" : "Create Shift"}
            </Button>
          </div>
        </form>
      </NativeDialog>
    </div>
  );
}

export default function ProfilePage() {
  return (
    <React.Suspense
      fallback={<div className="p-6 text-sm text-slate-500">Loading profile configuration...</div>}
    >
      <ProfileContent />
    </React.Suspense>
  );
}
