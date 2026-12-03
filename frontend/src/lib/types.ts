export type PlanTier = "TRIAL" | "BASIC" | "MINI" | "PRO";
export type BillingCycle = "MONTHLY" | "YEARLY";
export type SeatBracket = "SEATS_1_50" | "SEATS_51_100" | "SEATS_101_200" | "SEATS_201_PLUS";
export type SubscriptionStatus = "TRIALING" | "ACTIVE" | "PAST_DUE" | "GRACE_READONLY" | "CANCELED";
export type MembershipRole = "ORG_OWNER" | "BRANCH_ADMIN" | "STAFF_OPERATOR";
export type Gender = "MALE" | "FEMALE" | "OTHER";
export type EnrollmentType = "FIXED" | "FLOATING";
export type StudentStatus = "ACTIVE" | "EXPIRING_SOON" | "BUFFER" | "EXPIRED" | "INACTIVE";
export type ApprovalStatus = "PENDING" | "APPROVED" | "REJECTED";
export type PaymentMode = "CASH" | "UPI" | "BANK_TRANSFER" | "CARD";
export type TransactionType = "NEW_ADMISSION" | "RENEWAL" | "DUE_CLEARANCE";
export type ExpenseCategory = "RENT" | "ELECTRICITY_AC" | "WIFI" | "SALARY" | "MAINTENANCE" | "WATER" | "OTHER";
export type StudentFormFieldRequirement = "DISABLED" | "OPTIONAL" | "REQUIRED";
export type WaTemplateCategory = "UTILITY_RECEIPT" | "UTILITY_DUE" | "UTILITY_EXPIRY";
export type WaMessageStatus = "QUEUED" | "SENT" | "DELIVERED" | "READ" | "FAILED";
export type AttendanceSource = "QR_SCAN" | "ADMIN_MANUAL" | "BIOMETRIC";

export interface AuthSession {
  accessToken: string;
  accessExpiresInSeconds: number;
  refreshToken: string;
  refreshExpiresInSeconds: number;
  userId: string;
  organizationId: string;
  branchId: string | null;
  role: MembershipRole;
}

export interface BranchFacilities {
  wifi: boolean;
  ac: boolean;
  water_cooler: boolean;
  cctv: boolean;
  library: boolean;
  washroom: boolean;
}

export interface Branch {
  id: string;
  organizationId: string;
  name: string;
  address: string;
  city: string;
  state: string;
  pincode: string;
  contactPhone: string;
  email: string | null;
  bufferDays: number;
  facilities: BranchFacilities;
  logoKey: string | null;
  signatureKey: string | null;
  termsAndConditions: string[];
  qrRegistrationSlug: string;
  studentFormConfig: Record<string, StudentFormFieldRequirement>;
  active: boolean;
  createdAt: string;
}

export interface Shift {
  id: string;
  name: string;
  startTime: string;
  endTime: string;
  overnight: boolean;
  defaultFee: number;
  active: boolean;
}

export interface SeatDescriptor {
  seatId: string;
  floorId: string;
  seatNumber: number;
  seatCode: string;
  active: boolean;
}

export interface DashboardOverview {
  totalStudents: number;
  activeStudents: number;
  fullDayBookedSeats: number;
  totalSeats: number;
  todayAttendanceCount: number;
  attendanceDeltaVsYesterday: number;
  todayRevenue: number;
  revenueDeltaVsYesterday: number;
  paymentDueTotal: number;
  dueList: Array<{
    studentId: string;
    memberCode: string;
    studentName: string;
    phone: string;
    dueAmount: number;
    receiptNumber: string;
  }>;
  pendingQrRequests: Array<{
    studentId: string;
    memberCode: string;
    name: string;
    phone: string;
    requestedAt: string;
  }>;
  recentStudents: Array<{
    studentId: string;
    memberCode: string;
    name: string;
    phone: string;
    status: StudentStatus;
    endDate: string | null;
  }>;
  monthlyStudentGrowth: Array<{ month: string; count: number }>;
  revenueLast3Months: Array<{ month: string; revenue: number }>;
  upcomingSubscriptionEnd: {
    oneToThreeDays: number;
    fourToFiveDays: number;
    bufferDays: number;
    expired: number;
  };
}

export interface StudentSummaryItem {
  id: string;
  memberCode: string;
  name: string;
  phone: string;
  gender: Gender;
  enrollmentType: EnrollmentType;
  approvalStatus: ApprovalStatus;
  status: StudentStatus;
  endDate: string | null;
  seatCode: string;
  shiftSummary: string;
  activeShiftCount: number;
}

export interface StudentDetail {
  id: string;
  memberCode: string;
  name: string;
  phone: string;
  whatsappPhone: string | null;
  gender: Gender;
  dob: string | null;
  email: string | null;
  fatherName: string | null;
  emergencyContact: string | null;
  address: string | null;
  qualification: string | null;
  examGoal: string | null;
  remarks: string | null;
  aadhaarLast4: string | null;
  photoDownloadUrl: string | null;
  aadhaarDocDownloadUrl: string | null;
  enrollmentType: EnrollmentType;
  registrationSource: string;
  approvalStatus: ApprovalStatus;
  status: StudentStatus;
  endDate: string | null;
  allocations: Array<{
    allocationId: string;
    seatId: string | null;
    seatCode: string;
    shiftId: string | null;
    shiftName: string;
    startTime: string | null;
    endTime: string | null;
    startDate: string;
    endDate: string;
    current: boolean;
  }>;
  payments: Array<{
    paymentId: string;
    receiptNumber: string;
    transactionType: TransactionType;
    totalFee: number;
    amountPaid: number;
    feeDue: number;
    paymentMode: PaymentMode;
    paymentDate: string;
    receiptPdfKey: string | null;
    waReceiptStatus: string;
  }>;
}

export interface CursorPage<T> {
  items: T[];
  nextCursor: string | null;
  hasMore: boolean;
}

export interface SeatMapResponse {
  date: string;
  filterShiftId: string | null;
  totalActiveSeats: number;
  occupiedSeatsCount: number;
  occupancyPercentage: number;
  floors: Array<{
    floorId: string;
    floorName: string;
    prefix: string;
    sortOrder: number;
    seats: Array<{
      seatId: string;
      seatNumber: number;
      seatCode: string;
      active: boolean;
      occupancyStatus: "AVAILABLE" | "PARTIAL_SHIFT" | "FULL_DAY" | "EXPIRING_SOON" | "EXPIRED" | "INACTIVE";
      occupiedMinutesOfDay: number;
      occupants: Array<{
        allocationId: string;
        studentId: string;
        studentName: string;
        memberCode: string;
        shiftName: string;
        startTime: string | null;
        endTime: string | null;
        endDate: string;
        studentStatus: StudentStatus;
      }>;
    }>;
  }>;
}

export interface AttendanceItem {
  id: string;
  studentId: string;
  memberCode: string;
  studentName: string;
  enrollmentType: EnrollmentType;
  attendanceDate: string;
  checkInAt: string;
  checkOutAt: string | null;
  source: AttendanceSource;
  shiftId: string | null;
}

export interface MessagesOverview {
  waMonthlyQuota: number;
  waMonthlyUsed: number;
  announcements: Array<{
    id: string;
    audienceSegment: string;
    targetShiftId: string | null;
    title: string;
    body: string;
    createdAt: string;
  }>;
  whatsappLogs: Array<{
    id: string;
    studentId: string;
    studentName: string;
    memberCode: string;
    templateCategory: WaTemplateCategory;
    languageCode: string;
    status: WaMessageStatus;
    errorCode: string | null;
    billedCostInr: number;
    createdAt: string;
  }>;
}

export interface ExpenseAnalytics {
  thisMonthExpense: number;
  totalExpenses: number;
  transactionCount: number;
  topCategory: ExpenseCategory | null;
  expenseTrend: Array<{ month: string; total: number }>;
  paymentBreakdown: Record<PaymentMode, number>;
  items: Array<{
    id: string;
    title: string;
    category: ExpenseCategory;
    amount: number;
    paymentMode: PaymentMode;
    expenseDate: string;
    notes: string | null;
  }>;
}

export interface DailyReport {
  date: string;
  todaysCollection: number;
  duePaid: number;
  subscriptionRenew: number;
  newStudents: number;
  subscriptionEnded: number;
  activities: Array<{ timeIst: string; action: string; details: string }>;
}

export interface MonthlyRevenueSummary {
  month: string;
  totalRevenue: number;
  upiPayment: number;
  cashPayment: number;
  paymentSourceBreakdown: Record<PaymentMode, number>;
  weeklyRevenueSeries: Array<{ weekNumber: number; revenue: number }>;
  transactions: Array<{
    paymentId: string;
    receiptNumber: string;
    studentId: string;
    memberCode: string;
    studentName: string;
    transactionType: TransactionType;
    amountPaid: number;
    feeDue: number;
    paymentMode: PaymentMode;
    paymentDate: string;
  }>;
}

export interface ProfileResponse {
  userId: string;
  name: string;
  phone: string;
  whatsappPhone: string | null;
  email: string | null;
  organizationId: string;
  organizationName: string;
  planTier: PlanTier;
  seatBracket: SeatBracket;
  subscriptionStatus: SubscriptionStatus;
  trialEndsAt: string | null;
  waMonthlyQuota: number;
  waMonthlyUsed: number;
}
