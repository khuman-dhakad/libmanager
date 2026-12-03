-- ============================================================================
-- LibManager SaaS — V1 Initial Enterprise PostgreSQL 16 Schema
-- Multi-tenant architecture for Private Self-Study Libraries & Reading Rooms
-- Designed for 500,000+ student records, 5,000+ branches, <100ms p95 latency
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ----------------------------------------------------------------------------
-- 1. Core Utility Functions (UUIDv7, Updated-At Trigger, RLS Context Helpers)
-- ----------------------------------------------------------------------------

-- Pure SQL RFC 9562 UUIDv7 generator (48-bit Unix ms timestamp + 74 random bits)
-- Maximizes B-Tree append locality across high-volume tenant tables.
CREATE OR REPLACE FUNCTION uuid_generate_v7()
RETURNS uuid
LANGUAGE plpgsql
VOLATILE
AS $$
DECLARE
    unix_ts_ms bytea;
    uuid_bytes bytea;
BEGIN
    unix_ts_ms := substring(int8send(floor(extract(epoch FROM clock_timestamp()) * 1000)::bigint) FROM 3);
    uuid_bytes := unix_ts_ms || substring(decode(replace(gen_random_uuid()::text, '-', ''), 'hex') FROM 7 FOR 10);
    uuid_bytes := set_byte(uuid_bytes, 6, (get_byte(uuid_bytes, 6) & 15) | 112); -- version 7
    uuid_bytes := set_byte(uuid_bytes, 8, (get_byte(uuid_bytes, 8) & 63) | 128); -- RFC 4122 variant
    RETURN encode(uuid_bytes, 'hex')::uuid;
END;
$$;

CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION current_app_org_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
    SELECT NULLIF(current_setting('app.current_org_id', true), '')::uuid;
$$;

CREATE OR REPLACE FUNCTION current_app_branch_id()
RETURNS uuid
LANGUAGE sql
STABLE
AS $$
    SELECT NULLIF(current_setting('app.current_branch_id', true), '')::uuid;
$$;

CREATE OR REPLACE FUNCTION is_rls_bypassed()
RETURNS boolean
LANGUAGE sql
STABLE
AS $$
    SELECT COALESCE(NULLIF(current_setting('app.bypass_rls', true), ''), 'false') = 'true';
$$;

-- Converts shift start/end times into cyclic [0, 1440) minute multiranges.
-- Handles regular shifts, back-to-back shifts, midnight-ending shifts, 24h shifts,
-- and overnight wrap-around shifts (e.g. 22:00-06:00 -> {[0,360),[1320,1440)}).
CREATE OR REPLACE FUNCTION compute_shift_time_windows(
    p_start_time TIME,
    p_end_time TIME,
    p_is_overnight BOOLEAN
)
RETURNS int4multirange
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    s_min INTEGER;
    e_min INTEGER;
BEGIN
    s_min := (EXTRACT(HOUR FROM p_start_time)::INTEGER * 60) + EXTRACT(MINUTE FROM p_start_time)::INTEGER;
    e_min := (EXTRACT(HOUR FROM p_end_time)::INTEGER * 60) + EXTRACT(MINUTE FROM p_end_time)::INTEGER;

    IF s_min = e_min THEN
        -- Full 24-hour continuous occupancy
        RETURN int4multirange(int4range(0, 1440, '[)'));
    ELSIF p_is_overnight OR e_min < s_min THEN
        IF e_min = 0 THEN
            -- Ends exactly at midnight (e.g. 22:00 - 00:00)
            RETURN int4multirange(int4range(s_min, 1440, '[)'));
        ELSE
            -- Wraps across midnight into next morning
            RETURN int4multirange(
                int4range(0, e_min, '[)'),
                int4range(s_min, 1440, '[)')
            );
        END IF;
    ELSE
        RETURN int4multirange(int4range(s_min, e_min, '[)'));
    END IF;
END;
$$;

-- ----------------------------------------------------------------------------
-- 2. Users & Organizations
-- ----------------------------------------------------------------------------

CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    name            VARCHAR(255) NOT NULL,
    phone           VARCHAR(20) NOT NULL UNIQUE,
    whatsapp_phone  VARCHAR(20),
    email           VARCHAR(255),
    is_super_admin  BOOLEAN NOT NULL DEFAULT false,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE organizations (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    name                    VARCHAR(255) NOT NULL,
    owner_user_id           UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    plan_tier               VARCHAR(20) NOT NULL DEFAULT 'TRIAL'
                            CHECK (plan_tier IN ('TRIAL', 'BASIC', 'MINI', 'PRO')),
    billing_cycle           VARCHAR(20) NOT NULL DEFAULT 'MONTHLY'
                            CHECK (billing_cycle IN ('MONTHLY', 'YEARLY')),
    seat_bracket            VARCHAR(24) NOT NULL DEFAULT 'SEATS_1_50'
                            CHECK (seat_bracket IN ('SEATS_1_50', 'SEATS_51_100', 'SEATS_101_200', 'SEATS_201_PLUS')),
    subscription_status     VARCHAR(24) NOT NULL DEFAULT 'TRIALING'
                            CHECK (subscription_status IN ('TRIALING', 'ACTIVE', 'PAST_DUE', 'GRACE_READONLY', 'CANCELED')),
    trial_ends_at           TIMESTAMPTZ,
    current_period_start    TIMESTAMPTZ,
    current_period_end      TIMESTAMPTZ,
    wa_monthly_quota        INTEGER NOT NULL DEFAULT 300 CHECK (wa_monthly_quota >= 0),
    wa_monthly_used         INTEGER NOT NULL DEFAULT 0 CHECK (wa_monthly_used >= 0),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TRIGGER trg_organizations_updated_at
    BEFORE UPDATE ON organizations
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE INDEX idx_organizations_owner ON organizations (owner_user_id);
CREATE INDEX idx_organizations_status_trial ON organizations (subscription_status, trial_ends_at);

-- ----------------------------------------------------------------------------
-- 3. Branches & RBAC Memberships
-- ----------------------------------------------------------------------------

CREATE TABLE branches (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id         UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name                    VARCHAR(255) NOT NULL,
    address                 TEXT NOT NULL,
    city                    VARCHAR(120) NOT NULL,
    state                   VARCHAR(120) NOT NULL,
    pincode                 VARCHAR(10) NOT NULL,
    contact_phone           VARCHAR(20) NOT NULL,
    email                   VARCHAR(255),
    buffer_days             INTEGER NOT NULL DEFAULT 0 CHECK (buffer_days >= 0),
    facilities              JSONB NOT NULL DEFAULT '{"wifi":false,"ac":false,"water_cooler":false,"cctv":false,"library":false,"washroom":false}'::jsonb,
    logo_key                TEXT,
    signature_key           TEXT,
    terms_and_conditions    JSONB NOT NULL DEFAULT '[]'::jsonb,
    qr_registration_slug    VARCHAR(100) NOT NULL UNIQUE,
    is_active               BOOLEAN NOT NULL DEFAULT true,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_branches_org_id_id UNIQUE (organization_id, id)
);

CREATE TRIGGER trg_branches_updated_at
    BEFORE UPDATE ON branches
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE INDEX idx_branches_org_active ON branches (organization_id, is_active);

CREATE TABLE branch_memberships (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id       UUID REFERENCES branches(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role            VARCHAR(24) NOT NULL
                    CHECK (role IN ('ORG_OWNER', 'BRANCH_ADMIN', 'STAFF_OPERATOR')),
    permissions     JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_active       BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_membership_branch_scope CHECK (role = 'ORG_OWNER' OR branch_id IS NOT NULL),
    CONSTRAINT fk_memberships_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE
);

CREATE TRIGGER trg_branch_memberships_updated_at
    BEFORE UPDATE ON branch_memberships
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE UNIQUE INDEX uq_branch_memberships_org_wide
    ON branch_memberships (organization_id, user_id)
    WHERE branch_id IS NULL;

CREATE UNIQUE INDEX uq_branch_memberships_branch
    ON branch_memberships (organization_id, branch_id, user_id)
    WHERE branch_id IS NOT NULL;

CREATE INDEX idx_branch_memberships_user ON branch_memberships (user_id, is_active);

-- ----------------------------------------------------------------------------
-- 4. Floors, Seats & Shifts
-- ----------------------------------------------------------------------------

CREATE TABLE floors (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id       UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    prefix          VARCHAR(16) NOT NULL,
    sort_order      INTEGER NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_floors_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_floors_branch_prefix UNIQUE (branch_id, prefix),
    CONSTRAINT uq_floors_org_branch_id UNIQUE (organization_id, branch_id, id)
);

CREATE INDEX idx_floors_branch_sort ON floors (organization_id, branch_id, sort_order);

CREATE TABLE seats (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id       UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    floor_id        UUID NOT NULL REFERENCES floors(id) ON DELETE RESTRICT,
    seat_number     INTEGER NOT NULL CHECK (seat_number > 0),
    seat_code       VARCHAR(32) NOT NULL,
    is_active       BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_seats_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_seats_org_branch_floor FOREIGN KEY (organization_id, branch_id, floor_id)
        REFERENCES floors(organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_seats_branch_seat_code UNIQUE (branch_id, seat_code),
    CONSTRAINT uq_seats_org_branch_id UNIQUE (organization_id, branch_id, id)
);

CREATE INDEX idx_seats_org_branch_active ON seats (organization_id, branch_id, is_active, floor_id);

CREATE TABLE shifts (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id       UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    start_time      TIME NOT NULL,
    end_time        TIME NOT NULL,
    is_overnight    BOOLEAN NOT NULL DEFAULT false,
    default_fee     NUMERIC(10, 2) NOT NULL CHECK (default_fee >= 0),
    is_active       BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_shifts_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_shifts_org_branch_id UNIQUE (organization_id, branch_id, id)
);

CREATE INDEX idx_shifts_org_branch_active ON shifts (organization_id, branch_id, is_active);

-- ----------------------------------------------------------------------------
-- 5. Students (500,000+ rows scale target)
-- ----------------------------------------------------------------------------

CREATE TABLE students (
    id                          UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id             UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id                   UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    member_code                 VARCHAR(32) NOT NULL,
    name                        VARCHAR(255) NOT NULL,
    phone                       VARCHAR(20) NOT NULL,
    whatsapp_phone              VARCHAR(20),
    gender                      VARCHAR(16) NOT NULL CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    dob                         DATE,
    email                       VARCHAR(255),
    father_name                 VARCHAR(255),
    emergency_contact           VARCHAR(20),
    address                     TEXT,
    qualification               VARCHAR(150),
    exam_goal                   VARCHAR(150),
    remarks                     TEXT,
    aadhaar_encrypted           TEXT,
    aadhaar_last4               VARCHAR(4),
    aadhaar_doc_key             TEXT,
    photo_key                   TEXT,
    custom_form_config_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    enrollment_type             VARCHAR(16) NOT NULL DEFAULT 'FIXED'
                                CHECK (enrollment_type IN ('FIXED', 'FLOATING')),
    registration_source         VARCHAR(16) NOT NULL DEFAULT 'ADMIN'
                                CHECK (registration_source IN ('ADMIN', 'QR_SELF')),
    approval_status             VARCHAR(16) NOT NULL DEFAULT 'APPROVED'
                                CHECK (approval_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    status                      VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                                CHECK (status IN ('ACTIVE', 'EXPIRING_SOON', 'BUFFER', 'EXPIRED', 'INACTIVE')),
    end_date                    DATE,
    deleted_at                  TIMESTAMPTZ,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_students_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_students_branch_member_code UNIQUE (branch_id, member_code),
    CONSTRAINT uq_students_org_branch_id UNIQUE (organization_id, branch_id, id)
);

CREATE TRIGGER trg_students_updated_at
    BEFORE UPDATE ON students
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- High-scale dashboard, cron expiry & sub-30ms partial search indexes
CREATE INDEX idx_students_org_branch_status_end_date
    ON students (organization_id, branch_id, status, end_date)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_students_name_trgm
    ON students USING GIN (name gin_trgm_ops)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_students_phone_trgm
    ON students USING GIN (phone gin_trgm_ops)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_students_pending_approval
    ON students (organization_id, branch_id, created_at DESC)
    WHERE approval_status = 'PENDING' AND deleted_at IS NULL;

-- ----------------------------------------------------------------------------
-- 6. Seat Allocations + Database-Level Double-Booking GiST Exclusion
-- ----------------------------------------------------------------------------

CREATE TABLE seat_allocations (
    id                          UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id             UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id                   UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    student_id                  UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    seat_id                     UUID REFERENCES seats(id) ON DELETE RESTRICT,
    shift_id                    UUID REFERENCES shifts(id) ON DELETE RESTRICT,
    custom_start_time           TIME,
    custom_end_time             TIME,
    effective_is_overnight      BOOLEAN NOT NULL DEFAULT false,
    time_windows                int4multirange,
    start_date                  DATE NOT NULL,
    end_date                    DATE NOT NULL,
    buffer_end_date             DATE NOT NULL,
    is_current                  BOOLEAN NOT NULL DEFAULT true,
    shifted_from_allocation_id  UUID REFERENCES seat_allocations(id) ON DELETE SET NULL,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_allocations_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_allocations_org_branch_student FOREIGN KEY (organization_id, branch_id, student_id)
        REFERENCES students(organization_id, branch_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_allocations_org_branch_seat FOREIGN KEY (organization_id, branch_id, seat_id)
        REFERENCES seats(organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_allocations_org_branch_shift FOREIGN KEY (organization_id, branch_id, shift_id)
        REFERENCES shifts(organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_seat_allocations_dates
        CHECK (end_date >= start_date AND buffer_end_date >= end_date),
    CONSTRAINT chk_seat_allocations_time_source
        CHECK (
            seat_id IS NULL
            OR shift_id IS NOT NULL
            OR (custom_start_time IS NOT NULL AND custom_end_time IS NOT NULL)
        ),
    CONSTRAINT excl_seat_allocations_no_double_booking
        EXCLUDE USING gist (
            seat_id WITH =,
            daterange(start_date, end_date, '[]') WITH &&,
            time_windows WITH &&
        )
        WHERE (seat_id IS NOT NULL AND is_current = true)
);

CREATE OR REPLACE FUNCTION populate_seat_allocation_time_windows()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    v_start_time   TIME;
    v_end_time     TIME;
    v_is_overnight BOOLEAN;
BEGIN
    IF NEW.seat_id IS NULL THEN
        NEW.time_windows := NULL;
        IF NEW.custom_start_time IS NOT NULL AND NEW.custom_end_time IS NOT NULL THEN
            NEW.effective_is_overnight := NEW.effective_is_overnight OR (NEW.custom_end_time < NEW.custom_start_time);
        ELSE
            NEW.effective_is_overnight := false;
        END IF;
        RETURN NEW;
    END IF;

    IF NEW.shift_id IS NOT NULL THEN
        SELECT s.start_time, s.end_time, s.is_overnight
        INTO v_start_time, v_end_time, v_is_overnight
        FROM shifts s
        WHERE s.id = NEW.shift_id
          AND s.organization_id = NEW.organization_id
          AND s.branch_id = NEW.branch_id;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'Shift % not found in branch % / organization %',
                NEW.shift_id, NEW.branch_id, NEW.organization_id;
        END IF;

        NEW.effective_is_overnight := v_is_overnight;
        NEW.time_windows := compute_shift_time_windows(v_start_time, v_end_time, v_is_overnight);
    ELSIF NEW.custom_start_time IS NOT NULL AND NEW.custom_end_time IS NOT NULL THEN
        v_is_overnight := NEW.effective_is_overnight OR (NEW.custom_end_time <= NEW.custom_start_time);
        NEW.effective_is_overnight := v_is_overnight;
        NEW.time_windows := compute_shift_time_windows(NEW.custom_start_time, NEW.custom_end_time, v_is_overnight);
    ELSE
        RAISE EXCEPTION 'Fixed seat allocation requires either shift_id or custom_start_time and custom_end_time';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_seat_allocations_time_windows
    BEFORE INSERT OR UPDATE OF seat_id, shift_id, custom_start_time, custom_end_time, effective_is_overnight
    ON seat_allocations
    FOR EACH ROW EXECUTE FUNCTION populate_seat_allocation_time_windows();

CREATE INDEX idx_seat_allocations_branch_current
    ON seat_allocations (organization_id, branch_id, student_id)
    WHERE is_current = true;

CREATE INDEX idx_seat_allocations_seat_dates
    ON seat_allocations (seat_id, start_date, end_date)
    WHERE is_current = true AND seat_id IS NOT NULL;

-- ----------------------------------------------------------------------------
-- 7. Payments
-- ----------------------------------------------------------------------------

CREATE TABLE payments (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    student_id          UUID NOT NULL REFERENCES students(id) ON DELETE RESTRICT,
    allocation_id       UUID REFERENCES seat_allocations(id) ON DELETE SET NULL,
    receipt_number      VARCHAR(64) NOT NULL,
    transaction_type    VARCHAR(24) NOT NULL
                        CHECK (transaction_type IN ('NEW_ADMISSION', 'RENEWAL', 'DUE_CLEARANCE')),
    total_fee           NUMERIC(10, 2) NOT NULL CHECK (total_fee >= 0),
    amount_paid         NUMERIC(10, 2) NOT NULL CHECK (amount_paid >= 0),
    fee_due             NUMERIC(10, 2) NOT NULL CHECK (fee_due >= 0),
    payment_mode        VARCHAR(24) NOT NULL
                        CHECK (payment_mode IN ('CASH', 'UPI', 'BANK_TRANSFER', 'CARD')),
    received_by_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    payment_date        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    remarks             TEXT,
    receipt_pdf_key     TEXT,
    wa_receipt_status   VARCHAR(24) NOT NULL DEFAULT 'SKIPPED'
                        CHECK (wa_receipt_status IN ('SKIPPED', 'QUEUED', 'SENT', 'DELIVERED', 'FAILED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_payments_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_payments_org_branch_student FOREIGN KEY (organization_id, branch_id, student_id)
        REFERENCES students(organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_payments_branch_receipt_number UNIQUE (branch_id, receipt_number)
);

CREATE INDEX idx_payments_branch_payment_date
    ON payments (branch_id, payment_date DESC);

CREATE INDEX idx_payments_org_student_date
    ON payments (organization_id, student_id, payment_date DESC);

-- ----------------------------------------------------------------------------
-- 8. Attendance Logs (Monthly Declarative Range Partitioning)
-- ----------------------------------------------------------------------------

CREATE TABLE attendance_logs (
    id              UUID NOT NULL DEFAULT uuid_generate_v7(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id       UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    student_id      UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    seat_id         UUID REFERENCES seats(id) ON DELETE SET NULL,
    shift_id        UUID REFERENCES shifts(id) ON DELETE SET NULL,
    enrollment_type VARCHAR(16) NOT NULL DEFAULT 'FIXED'
                    CHECK (enrollment_type IN ('FIXED', 'FLOATING')),
    attendance_date DATE NOT NULL,
    check_in_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    check_out_at    TIMESTAMPTZ,
    source          VARCHAR(24) NOT NULL
                    CHECK (source IN ('QR_SCAN', 'ADMIN_MANUAL', 'BIOMETRIC')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id, attendance_date),
    CONSTRAINT fk_attendance_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_org_branch_student FOREIGN KEY (organization_id, branch_id, student_id)
        REFERENCES students(organization_id, branch_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_attendance_daily_checkin
        UNIQUE NULLS NOT DISTINCT (branch_id, student_id, attendance_date, shift_id)
) PARTITION BY RANGE (attendance_date);

CREATE INDEX idx_attendance_logs_branch_date_type
    ON attendance_logs (branch_id, attendance_date, enrollment_type);

CREATE INDEX idx_attendance_logs_org_student_date
    ON attendance_logs (organization_id, student_id, attendance_date DESC);

-- Helper to create a single monthly partition idempotently
CREATE OR REPLACE FUNCTION create_attendance_partition_for_month(p_month DATE)
RETURNS TEXT
LANGUAGE plpgsql
AS $$
DECLARE
    v_start_date     DATE := date_trunc('month', p_month)::DATE;
    v_end_date       DATE := (date_trunc('month', p_month) + INTERVAL '1 month')::DATE;
    v_partition_name TEXT := format('attendance_logs_%s', to_char(v_start_date, 'YYYY_MM'));
BEGIN
    EXECUTE format(
        'CREATE TABLE IF NOT EXISTS %I PARTITION OF attendance_logs FOR VALUES FROM (%L) TO (%L)',
        v_partition_name,
        v_start_date,
        v_end_date
    );
    RETURN v_partition_name;
END;
$$;

-- Helper called by scheduled maintenance job to pre-create upcoming monthly partitions
CREATE OR REPLACE FUNCTION ensure_upcoming_attendance_partitions(p_months_ahead INTEGER DEFAULT 6)
RETURNS INTEGER
LANGUAGE plpgsql
AS $$
DECLARE
    i       INTEGER;
    created INTEGER := 0;
BEGIN
    FOR i IN 0..GREATEST(p_months_ahead, 0) LOOP
        PERFORM create_attendance_partition_for_month((date_trunc('month', CURRENT_DATE) + make_interval(months => i))::DATE);
        created := created + 1;
    END LOOP;
    RETURN created;
END;
$$;

-- Pre-create partitions from 2026-01 through 2027-06 plus upcoming rolling window & default fallback
DO $$
DECLARE
    m DATE := DATE '2026-01-01';
BEGIN
    WHILE m <= DATE '2027-06-01' LOOP
        PERFORM create_attendance_partition_for_month(m);
        m := (m + INTERVAL '1 month')::DATE;
    END LOOP;
    PERFORM ensure_upcoming_attendance_partitions(6);
END;
$$;

CREATE TABLE IF NOT EXISTS attendance_logs_default
    PARTITION OF attendance_logs DEFAULT;

-- ----------------------------------------------------------------------------
-- 9. Expenses
-- ----------------------------------------------------------------------------

CREATE TABLE expenses (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    title               VARCHAR(255) NOT NULL,
    category            VARCHAR(32) NOT NULL
                        CHECK (category IN ('RENT', 'ELECTRICITY_AC', 'WIFI', 'SALARY', 'MAINTENANCE', 'WATER', 'OTHER')),
    amount              NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    payment_mode        VARCHAR(24) NOT NULL
                        CHECK (payment_mode IN ('CASH', 'UPI', 'BANK_TRANSFER', 'CARD')),
    expense_date        DATE NOT NULL,
    notes               TEXT,
    created_by_user_id  UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_expenses_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_expenses_org_branch_date
    ON expenses (organization_id, branch_id, expense_date DESC);

-- ----------------------------------------------------------------------------
-- 10. WhatsApp Message Logs (Utility Templates Only)
-- ----------------------------------------------------------------------------

CREATE TABLE whatsapp_message_logs (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    student_id          UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    template_category   VARCHAR(32) NOT NULL
                        CHECK (template_category IN ('UTILITY_RECEIPT', 'UTILITY_DUE', 'UTILITY_EXPIRY')),
    language_code       VARCHAR(8) NOT NULL DEFAULT 'en'
                        CHECK (language_code IN ('en', 'hi')),
    meta_message_id     VARCHAR(128),
    status              VARCHAR(24) NOT NULL DEFAULT 'QUEUED'
                        CHECK (status IN ('QUEUED', 'SENT', 'DELIVERED', 'READ', 'FAILED')),
    error_code          VARCHAR(64),
    billed_cost_inr     NUMERIC(8, 4) NOT NULL DEFAULT 0.1357 CHECK (billed_cost_inr >= 0),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_wa_logs_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_wa_logs_org_branch_student FOREIGN KEY (organization_id, branch_id, student_id)
        REFERENCES students(organization_id, branch_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_wa_logs_org_student_created
    ON whatsapp_message_logs (organization_id, student_id, created_at DESC);

CREATE INDEX idx_wa_logs_org_created_status
    ON whatsapp_message_logs (organization_id, created_at DESC, status);

-- ----------------------------------------------------------------------------
-- 11. SaaS Subscription Invoices
-- ----------------------------------------------------------------------------

CREATE TABLE saas_subscription_invoices (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    plan_tier           VARCHAR(20) NOT NULL
                        CHECK (plan_tier IN ('TRIAL', 'BASIC', 'MINI', 'PRO')),
    billing_cycle       VARCHAR(20) NOT NULL
                        CHECK (billing_cycle IN ('MONTHLY', 'YEARLY')),
    seat_bracket        VARCHAR(24) NOT NULL
                        CHECK (seat_bracket IN ('SEATS_1_50', 'SEATS_51_100', 'SEATS_101_200', 'SEATS_201_PLUS')),
    seat_count_snapshot INTEGER NOT NULL CHECK (seat_count_snapshot >= 0),
    amount_inr          NUMERIC(10, 2) NOT NULL CHECK (amount_inr >= 0),
    gst_inr             NUMERIC(10, 2) NOT NULL CHECK (gst_inr >= 0),
    total_inr           NUMERIC(10, 2) NOT NULL CHECK (total_inr >= 0),
    gateway             VARCHAR(24) NOT NULL
                        CHECK (gateway IN ('RAZORPAY', 'MANUAL_UPI')),
    gateway_payment_id  VARCHAR(128),
    period_start        TIMESTAMPTZ NOT NULL,
    period_end          TIMESTAMPTZ NOT NULL,
    status              VARCHAR(24) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PAID', 'PENDING', 'FAILED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_saas_invoice_period CHECK (period_end >= period_start)
);

CREATE INDEX idx_saas_invoices_org_created
    ON saas_subscription_invoices (organization_id, created_at DESC);

-- ----------------------------------------------------------------------------
-- 12. Immutable Append-Only Audit Logs
-- ----------------------------------------------------------------------------

CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id       UUID REFERENCES branches(id) ON DELETE SET NULL,
    actor_user_id   UUID REFERENCES users(id) ON DELETE SET NULL,
    actor_ip        VARCHAR(45),
    action          VARCHAR(100) NOT NULL,
    entity_type     VARCHAR(64) NOT NULL,
    entity_id       UUID NOT NULL,
    before_state    JSONB,
    after_state     JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_org_created
    ON audit_logs (organization_id, created_at DESC);

CREATE INDEX idx_audit_logs_entity
    ON audit_logs (organization_id, entity_type, entity_id);

CREATE OR REPLACE FUNCTION prevent_audit_log_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is immutable append-only: % operations are prohibited', TG_OP;
END;
$$;

CREATE TRIGGER trg_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_audit_log_mutation();

REVOKE UPDATE, DELETE, TRUNCATE ON audit_logs FROM PUBLIC;

-- ----------------------------------------------------------------------------
-- 13. Multi-Tenant Row-Level Security (RLS) Policies
--     Scoped to session settings app.current_org_id, app.current_branch_id, app.bypass_rls
-- ----------------------------------------------------------------------------

ALTER TABLE organizations ENABLE ROW LEVEL SECURITY;
ALTER TABLE organizations FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_organizations_isolation ON organizations
    USING (is_rls_bypassed() OR id = current_app_org_id())
    WITH CHECK (is_rls_bypassed() OR id = current_app_org_id());

ALTER TABLE branches ENABLE ROW LEVEL SECURITY;
ALTER TABLE branches FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_branches_isolation ON branches
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR id = current_app_branch_id())
        )
    );

ALTER TABLE branch_memberships ENABLE ROW LEVEL SECURITY;
ALTER TABLE branch_memberships FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_branch_memberships_isolation ON branch_memberships
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE floors ENABLE ROW LEVEL SECURITY;
ALTER TABLE floors FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_floors_isolation ON floors
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE seats ENABLE ROW LEVEL SECURITY;
ALTER TABLE seats FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_seats_isolation ON seats
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE shifts ENABLE ROW LEVEL SECURITY;
ALTER TABLE shifts FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_shifts_isolation ON shifts
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE students ENABLE ROW LEVEL SECURITY;
ALTER TABLE students FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_students_isolation ON students
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE seat_allocations ENABLE ROW LEVEL SECURITY;
ALTER TABLE seat_allocations FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_seat_allocations_isolation ON seat_allocations
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE payments FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_payments_isolation ON payments
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE attendance_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE attendance_logs FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_attendance_logs_isolation ON attendance_logs
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE expenses ENABLE ROW LEVEL SECURITY;
ALTER TABLE expenses FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_expenses_isolation ON expenses
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE whatsapp_message_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE whatsapp_message_logs FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_whatsapp_message_logs_isolation ON whatsapp_message_logs
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id = current_app_branch_id())
        )
    );

ALTER TABLE saas_subscription_invoices ENABLE ROW LEVEL SECURITY;
ALTER TABLE saas_subscription_invoices FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_saas_invoices_isolation ON saas_subscription_invoices
    USING (is_rls_bypassed() OR organization_id = current_app_org_id())
    WITH CHECK (is_rls_bypassed() OR organization_id = current_app_org_id());

ALTER TABLE audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_logs FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_audit_logs_isolation ON audit_logs
    USING (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id IS NULL OR branch_id = current_app_branch_id())
        )
    )
    WITH CHECK (
        is_rls_bypassed()
        OR (
            organization_id = current_app_org_id()
            AND (current_app_branch_id() IS NULL OR branch_id IS NULL OR branch_id = current_app_branch_id())
        )
    );
