"use client";

import * as React from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { BookOpen, CheckCircle2, MapPin, Phone } from "lucide-react";
import { apiFetch, ApiError } from "@/lib/api";
import type { BranchFacilities, Gender, StudentFormFieldRequirement } from "@/lib/types";
import { formatInr } from "@/lib/utils";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input, Label, Select, Textarea } from "@/components/ui/form-controls";

interface PublicShiftOption {
  id: string;
  name: string;
  startTime: string;
  endTime: string;
  defaultFee: number;
}

interface PublicBranchInfo {
  branchId: string;
  branchName: string;
  address: string;
  city: string;
  state: string;
  contactPhone: string;
  facilities: BranchFacilities;
  termsAndConditions: string[];
  studentFormConfig: Record<string, StudentFormFieldRequirement>;
  shifts: PublicShiftOption[];
}

interface PublicRegistrationResult {
  studentId: string;
  memberCode: string;
  approvalStatus: string;
  message: string;
}

export default function PublicQrJoinPage() {
  const params = useParams<{ slug: string }>();
  const slug = typeof params?.slug === "string" ? params.slug : "";

  const [branch, setBranch] = React.useState<PublicBranchInfo | null>(null);
  const [loading, setLoading] = React.useState(true);
  const [loadError, setLoadError] = React.useState<string | null>(null);

  // Form fields
  const [name, setName] = React.useState("");
  const [phone, setPhone] = React.useState("");
  const [sameAsPhone, setSameAsPhone] = React.useState(true);
  const [whatsappPhone, setWhatsappPhone] = React.useState("");
  const [gender, setGender] = React.useState<Gender>("MALE");
  const [preferredShiftId, setPreferredShiftId] = React.useState("");
  const [fatherName, setFatherName] = React.useState("");
  const [dob, setDob] = React.useState("");
  const [email, setEmail] = React.useState("");
  const [address, setAddress] = React.useState("");
  const [qualification, setQualification] = React.useState("");
  const [examGoal, setExamGoal] = React.useState("");
  const [emergencyContact, setEmergencyContact] = React.useState("");
  const [aadhaarNumber, setAadhaarNumber] = React.useState("");
  const [remarks, setRemarks] = React.useState("");
  const [acceptedTerms, setAcceptedTerms] = React.useState(false);

  const [submitting, setSubmitting] = React.useState(false);
  const [submitError, setSubmitError] = React.useState<string | null>(null);
  const [submitted, setSubmitted] = React.useState<PublicRegistrationResult | null>(null);

  React.useEffect(() => {
    if (!slug) return;
    let mounted = true;
    setLoading(true);
    apiFetch<PublicBranchInfo>(`/api/v1/public/register/${encodeURIComponent(slug)}`, {
      skipAuthRefresh: true,
    })
      .then((data) => {
        if (!mounted) return;
        setBranch(data);
        if (data.shifts.length > 0) {
          setPreferredShiftId(data.shifts[0]!.id);
        }
      })
      .catch((err: unknown) => {
        if (!mounted) return;
        setLoadError(err instanceof ApiError ? err.detail : "Library registration link is invalid.");
      })
      .finally(() => {
        if (mounted) setLoading(false);
      });
    return () => {
      mounted = false;
    };
  }, [slug]);

  const rule = (key: string): StudentFormFieldRequirement =>
    branch?.studentFormConfig?.[key] ?? "OPTIONAL";

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanedPhone = phone.replace(/\D/g, "");
    if (!/^[6-9]\d{9}$/.test(cleanedPhone)) {
      setSubmitError("Enter a valid 10-digit Indian mobile number.");
      return;
    }
    const cleanedWa = sameAsPhone ? cleanedPhone : whatsappPhone.replace(/\D/g, "");
    if (!sameAsPhone && !/^[6-9]\d{9}$/.test(cleanedWa)) {
      setSubmitError("Enter a valid 10-digit WhatsApp number or select Same as Phone.");
      return;
    }
    const cleanedAadhaar = aadhaarNumber.replace(/\s+/g, "");
    if (cleanedAadhaar && !/^\d{12}$/.test(cleanedAadhaar)) {
      setSubmitError("Aadhaar number must be exactly 12 digits.");
      return;
    }
    if (!acceptedTerms && (branch?.termsAndConditions?.length ?? 0) > 0) {
      setSubmitError("Please accept the library terms and conditions.");
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      const res = await apiFetch<PublicRegistrationResult>(
        `/api/v1/public/register/${encodeURIComponent(slug)}`,
        {
          method: "POST",
          skipAuthRefresh: true,
          body: JSON.stringify({
            name: name.trim(),
            phone: cleanedPhone,
            whatsappPhone: cleanedWa,
            gender,
            dob: dob || null,
            email: email.trim() || null,
            fatherName: fatherName.trim() || null,
            emergencyContact: emergencyContact.trim() || null,
            address: address.trim() || null,
            qualification: qualification.trim() || null,
            examGoal: examGoal.trim() || null,
            aadhaarNumber: cleanedAadhaar || null,
            preferredShiftId: preferredShiftId || null,
            remarks: remarks.trim() || null,
          }),
        }
      );
      setSubmitted(res);
    } catch (err) {
      setSubmitError(err instanceof ApiError ? err.detail : "Registration submission failed.");
    } finally {
      setSubmitting(false);
    }
  };

  if (loading) {
    return (
      <main className="flex min-h-dvh items-center justify-center bg-slate-50 p-4">
        <p className="text-sm text-slate-500">Loading library registration form...</p>
      </main>
    );
  }

  if (loadError || !branch) {
    return (
      <main className="flex min-h-dvh items-center justify-center bg-slate-50 p-4">
        <Card className="w-full max-w-md">
          <CardHeader>
            <CardTitle>Registration Unavailable</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-sm text-slate-600">{loadError ?? "Branch link not found."}</p>
          </CardContent>
        </Card>
      </main>
    );
  }

  if (submitted) {
    return (
      <main className="flex min-h-dvh items-center justify-center bg-slate-50 p-4">
        <Card className="w-full max-w-md border-emerald-200">
          <CardContent className="space-y-4 pt-6 text-center">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-emerald-100 text-emerald-700">
              <CheckCircle2 className="h-8 w-8" />
            </div>
            <h1 className="text-xl font-bold text-slate-900">Registration Submitted</h1>
            <p className="text-sm text-slate-600">{submitted.message}</p>
            <div className="rounded-xl bg-slate-50 p-4">
              <p className="text-xs uppercase text-slate-500">Your Member Code</p>
              <p className="mt-1 font-mono text-lg font-bold text-blue-700">{submitted.memberCode}</p>
              <Badge variant="warning" className="mt-2">
                {submitted.approvalStatus}
              </Badge>
            </div>
            <p className="text-xs text-slate-500">
              Once the branch admin assigns your seat and approves your admission, sign in to the
              Student Portal using your mobile OTP.
            </p>
            <Link
              href="/student"
              className="inline-flex min-h-11 w-full items-center justify-center rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
            >
              Go to Student Portal
            </Link>
          </CardContent>
        </Card>
      </main>
    );
  }

  return (
    <main className="min-h-dvh bg-slate-50 px-4 py-6 sm:py-10">
      <div className="mx-auto max-w-2xl space-y-5">
        {/* Library Info Header */}
        <Card>
          <CardContent className="pt-6 space-y-3">
            <div className="flex items-start gap-3">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-blue-600 text-white">
                <BookOpen className="h-6 w-6" />
              </div>
              <div>
                <h1 className="text-xl font-bold text-slate-900">{branch.branchName}</h1>
                <p className="mt-0.5 flex items-center gap-1.5 text-sm text-slate-600">
                  <MapPin className="h-4 w-4 shrink-0 text-slate-400" />
                  <span>
                    {branch.address}, {branch.city}, {branch.state}
                  </span>
                </p>
                <p className="mt-0.5 flex items-center gap-1.5 text-xs text-slate-500">
                  <Phone className="h-3.5 w-3.5" />
                  <span>{branch.contactPhone}</span>
                </p>
              </div>
            </div>
            <div className="flex flex-wrap gap-1.5 pt-1">
              {branch.facilities.wifi ? <Badge variant="info">Wi-Fi</Badge> : null}
              {branch.facilities.ac ? <Badge variant="info">AC Hall</Badge> : null}
              {branch.facilities.water_cooler ? <Badge variant="info">RO Water</Badge> : null}
              {branch.facilities.cctv ? <Badge variant="info">CCTV</Badge> : null}
              {branch.facilities.washroom ? <Badge variant="info">Washroom</Badge> : null}
            </div>
          </CardContent>
        </Card>

        {/* Registration Form */}
        <Card>
          <CardHeader>
            <CardTitle>Student Self-Registration Form</CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <Label htmlFor="qr-name">
                    Full Name <span className="text-red-600">*</span>
                  </Label>
                  <Input
                    id="qr-name"
                    required
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                  />
                </div>
                <div>
                  <Label htmlFor="qr-gender">
                    Gender <span className="text-red-600">*</span>
                  </Label>
                  <Select
                    id="qr-gender"
                    value={gender}
                    onChange={(e) => setGender(e.target.value as Gender)}
                  >
                    <option value="MALE">Male</option>
                    <option value="FEMALE">Female</option>
                    <option value="OTHER">Other</option>
                  </Select>
                </div>
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <Label htmlFor="qr-phone">
                    Mobile Number <span className="text-red-600">*</span>
                  </Label>
                  <Input
                    id="qr-phone"
                    type="tel"
                    autoComplete="tel"
                    required
                    placeholder="+919876543210"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                  />
                </div>
                <div>
                  <div className="mb-1 flex items-center justify-between">
                    <Label htmlFor="qr-wa" className="mb-0">
                      WhatsApp Number
                    </Label>
                    <label className="flex items-center gap-1.5 text-xs text-slate-600 cursor-pointer">
                      <input
                        type="checkbox"
                        checked={sameAsPhone}
                        onChange={(e) => setSameAsPhone(e.target.checked)}
                      />
                      Same as Phone
                    </label>
                  </div>
                  <Input
                    id="qr-wa"
                    type="tel"
                    disabled={sameAsPhone}
                    value={sameAsPhone ? phone : whatsappPhone}
                    onChange={(e) => setWhatsappPhone(e.target.value)}
                  />
                </div>
              </div>

              {branch.shifts.length > 0 ? (
                <div>
                  <Label htmlFor="qr-shift">Preferred Study Shift</Label>
                  <Select
                    id="qr-shift"
                    value={preferredShiftId}
                    onChange={(e) => setPreferredShiftId(e.target.value)}
                  >
                    {branch.shifts.map((sh) => (
                      <option key={sh.id} value={sh.id}>
                        {sh.name} ({sh.startTime.slice(0, 5)}–{sh.endTime.slice(0, 5)}) —{" "}
                        {formatInr(sh.defaultFee)}/mo
                      </option>
                    ))}
                  </Select>
                </div>
              ) : null}

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                {rule("fatherName") !== "DISABLED" ? (
                  <div>
                    <Label htmlFor="qr-father">
                      Father / Guardian Name{" "}
                      {rule("fatherName") === "REQUIRED" ? <span className="text-red-600">*</span> : null}
                    </Label>
                    <Input
                      id="qr-father"
                      required={rule("fatherName") === "REQUIRED"}
                      value={fatherName}
                      onChange={(e) => setFatherName(e.target.value)}
                    />
                  </div>
                ) : null}

                {rule("dob") !== "DISABLED" ? (
                  <div>
                    <Label htmlFor="qr-dob">
                      Date of Birth{" "}
                      {rule("dob") === "REQUIRED" ? <span className="text-red-600">*</span> : null}
                    </Label>
                    <Input
                      id="qr-dob"
                      type="date"
                      required={rule("dob") === "REQUIRED"}
                      value={dob}
                      onChange={(e) => setDob(e.target.value)}
                    />
                  </div>
                ) : null}

                {rule("email") !== "DISABLED" ? (
                  <div>
                    <Label htmlFor="qr-email">
                      Email{" "}
                      {rule("email") === "REQUIRED" ? <span className="text-red-600">*</span> : null}
                    </Label>
                    <Input
                      id="qr-email"
                      type="email"
                      required={rule("email") === "REQUIRED"}
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                    />
                  </div>
                ) : null}

                {rule("emergencyContact") !== "DISABLED" ? (
                  <div>
                    <Label htmlFor="qr-emergency">
                      Emergency Contact{" "}
                      {rule("emergencyContact") === "REQUIRED" ? (
                        <span className="text-red-600">*</span>
                      ) : null}
                    </Label>
                    <Input
                      id="qr-emergency"
                      type="tel"
                      required={rule("emergencyContact") === "REQUIRED"}
                      value={emergencyContact}
                      onChange={(e) => setEmergencyContact(e.target.value)}
                    />
                  </div>
                ) : null}

                {rule("qualification") !== "DISABLED" ? (
                  <div>
                    <Label htmlFor="qr-qual">
                      Qualification{" "}
                      {rule("qualification") === "REQUIRED" ? (
                        <span className="text-red-600">*</span>
                      ) : null}
                    </Label>
                    <Input
                      id="qr-qual"
                      required={rule("qualification") === "REQUIRED"}
                      placeholder="e.g., B.Tech / B.A. / 12th"
                      value={qualification}
                      onChange={(e) => setQualification(e.target.value)}
                    />
                  </div>
                ) : null}

                {rule("examGoal") !== "DISABLED" ? (
                  <div>
                    <Label htmlFor="qr-exam">
                      Target Exam{" "}
                      {rule("examGoal") === "REQUIRED" ? <span className="text-red-600">*</span> : null}
                    </Label>
                    <Input
                      id="qr-exam"
                      required={rule("examGoal") === "REQUIRED"}
                      placeholder="e.g., UPSC / SSC CGL / NEET / CA"
                      value={examGoal}
                      onChange={(e) => setExamGoal(e.target.value)}
                    />
                  </div>
                ) : null}

                {rule("aadhaarNumber") !== "DISABLED" ? (
                  <div>
                    <Label htmlFor="qr-aadhaar">
                      Aadhaar Number{" "}
                      {rule("aadhaarNumber") === "REQUIRED" ? (
                        <span className="text-red-600">*</span>
                      ) : null}
                    </Label>
                    <Input
                      id="qr-aadhaar"
                      inputMode="numeric"
                      required={rule("aadhaarNumber") === "REQUIRED"}
                      placeholder="12-digit Aadhaar (AES-256 encrypted)"
                      value={aadhaarNumber}
                      onChange={(e) => setAadhaarNumber(e.target.value)}
                    />
                  </div>
                ) : null}
              </div>

              {rule("address") !== "DISABLED" ? (
                <div>
                  <Label htmlFor="qr-addr">
                    Residential Address{" "}
                    {rule("address") === "REQUIRED" ? <span className="text-red-600">*</span> : null}
                  </Label>
                  <Textarea
                    id="qr-addr"
                    required={rule("address") === "REQUIRED"}
                    value={address}
                    onChange={(e) => setAddress(e.target.value)}
                  />
                </div>
              ) : null}

              {rule("remarks") !== "DISABLED" ? (
                <div>
                  <Label htmlFor="qr-remarks">
                    Remarks{" "}
                    {rule("remarks") === "REQUIRED" ? <span className="text-red-600">*</span> : null}
                  </Label>
                  <Input
                    id="qr-remarks"
                    required={rule("remarks") === "REQUIRED"}
                    value={remarks}
                    onChange={(e) => setRemarks(e.target.value)}
                  />
                </div>
              ) : null}

              {branch.termsAndConditions.length > 0 ? (
                <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 space-y-2">
                  <p className="text-sm font-semibold text-slate-900">Library Terms &amp; Rules</p>
                  <ul className="list-disc pl-5 space-y-1 text-xs text-slate-600">
                    {branch.termsAndConditions.map((ruleText, i) => (
                      <li key={i}>{ruleText}</li>
                    ))}
                  </ul>
                  <label className="flex min-h-11 items-center gap-2 pt-2 text-sm font-medium text-slate-800 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={acceptedTerms}
                      onChange={(e) => setAcceptedTerms(e.target.checked)}
                    />
                    <span>I agree to abide by the library rules</span>
                  </label>
                </div>
              ) : null}

              {submitError ? (
                <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{submitError}</p>
              ) : null}

              <Button type="submit" variant="primary" size="lg" className="w-full" disabled={submitting}>
                {submitting ? "Submitting Registration..." : "Submit Admission Request"}
              </Button>
            </form>
          </CardContent>
        </Card>
      </div>
    </main>
  );
}
