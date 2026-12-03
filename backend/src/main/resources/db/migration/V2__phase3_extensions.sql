-- ============================================================================
-- LibManager SaaS — V2 Phase 3 Extensions
-- Branch student form configuration, daily rotating QR secret, Razorpay orders,
-- feedback submissions, and async CSV bulk import jobs.
-- ============================================================================

ALTER TABLE branches
    ADD COLUMN IF NOT EXISTS student_form_config JSONB NOT NULL DEFAULT
        '{"fatherName":"OPTIONAL","dob":"OPTIONAL","email":"OPTIONAL","address":"OPTIONAL","qualification":"OPTIONAL","examGoal":"OPTIONAL","emergencyContact":"OPTIONAL","aadhaarNumber":"OPTIONAL","photoUpload":"OPTIONAL","aadhaarDocUpload":"OPTIONAL"}'::jsonb,
    ADD COLUMN IF NOT EXISTS qr_checkin_secret VARCHAR(64) NOT NULL DEFAULT
        replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');

ALTER TABLE saas_subscription_invoices
    ADD COLUMN IF NOT EXISTS gateway_order_id VARCHAR(128);

CREATE INDEX IF NOT EXISTS idx_saas_invoices_gateway_order
    ON saas_subscription_invoices (gateway_order_id)
    WHERE gateway_order_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS feedback_submissions (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id       UUID REFERENCES branches(id) ON DELETE SET NULL,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rating          INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    category        VARCHAR(50) NOT NULL,
    message         TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_feedback_org_created
    ON feedback_submissions (organization_id, created_at DESC);

ALTER TABLE feedback_submissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE feedback_submissions FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_feedback_submissions_isolation ON feedback_submissions
    USING (is_rls_bypassed() OR organization_id = current_app_org_id())
    WITH CHECK (is_rls_bypassed() OR organization_id = current_app_org_id());

CREATE TABLE IF NOT EXISTS bulk_import_jobs (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    created_by_user_id  UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status              VARCHAR(24) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    total_rows          INTEGER NOT NULL DEFAULT 0 CHECK (total_rows >= 0),
    imported_rows       INTEGER NOT NULL DEFAULT 0 CHECK (imported_rows >= 0),
    failed_rows         INTEGER NOT NULL DEFAULT 0 CHECK (failed_rows >= 0),
    error_report_key    TEXT,
    error_summary       TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMPTZ,
    CONSTRAINT fk_bulk_import_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_bulk_import_org_branch_created
    ON bulk_import_jobs (organization_id, branch_id, created_at DESC);

ALTER TABLE bulk_import_jobs ENABLE ROW LEVEL SECURITY;
ALTER TABLE bulk_import_jobs FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_bulk_import_jobs_isolation ON bulk_import_jobs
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
