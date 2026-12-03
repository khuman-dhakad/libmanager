-- ============================================================================
-- LibManager SaaS — V3 In-App Announcements & 11-Field Student Form Defaults
-- ============================================================================

CREATE TABLE IF NOT EXISTS in_app_announcements (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    audience_segment    VARCHAR(40) NOT NULL,
    target_shift_id     UUID REFERENCES shifts(id) ON DELETE SET NULL,
    title               VARCHAR(200) NOT NULL,
    body                TEXT NOT NULL,
    created_by_user_id  UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_announcements_org_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_announcements_org_branch_created
    ON in_app_announcements (organization_id, branch_id, created_at DESC);

ALTER TABLE in_app_announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE in_app_announcements FORCE ROW LEVEL SECURITY;
CREATE POLICY rls_in_app_announcements_isolation ON in_app_announcements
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
