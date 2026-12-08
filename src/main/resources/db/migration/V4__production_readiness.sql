-- ═══════════════════════════════════════════════════════════
-- XUB Platform — V4: Production Readiness & Blueprint Parity
-- ═══════════════════════════════════════════════════════════

-- Users: verification, KYC, payout & security settings
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone VARCHAR(20);
ALTER TABLE users ADD COLUMN IF NOT EXISTS email_verified BOOLEAN DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone_verified BOOLEAN DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS kyc_status VARCHAR(30) DEFAULT 'PENDING';
ALTER TABLE users ADD COLUMN IF NOT EXISTS kyc_reference VARCHAR(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_enabled BOOLEAN DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS bank_account_last4 VARCHAR(10);
ALTER TABLE users ADD COLUMN IF NOT EXISTS bank_ifsc VARCHAR(20);
ALTER TABLE users ADD COLUMN IF NOT EXISTS upi_id VARCHAR(100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS linkedin_url VARCHAR(500);

-- Mark default seed accounts as verified so demo & smoke workflows work out of the box
UPDATE users
SET email_verified = TRUE, phone_verified = TRUE, kyc_status = 'VERIFIED'
WHERE email IN ('investor@xub.com', 'ideator@xub.com', 'executor@xub.com', 'expert@xub.com');

-- Investor profiles
ALTER TABLE investor_profiles ADD COLUMN IF NOT EXISTS investment_range VARCHAR(100);
ALTER TABLE investor_profiles ADD COLUMN IF NOT EXISTS sectors_of_interest TEXT[] DEFAULT '{}';

-- Ideator profiles
ALTER TABLE ideator_profiles ADD COLUMN IF NOT EXISTS idea_stage VARCHAR(50);

-- Executor profiles
ALTER TABLE executor_profiles ADD COLUMN IF NOT EXISTS bio TEXT;
ALTER TABLE executor_profiles ADD COLUMN IF NOT EXISTS domain_preference VARCHAR(255);
ALTER TABLE executor_profiles ADD COLUMN IF NOT EXISTS skill_gaps JSONB DEFAULT '[]';

-- Expert profiles
ALTER TABLE expert_profiles ADD COLUMN IF NOT EXISTS credentials TEXT;
ALTER TABLE expert_profiles ADD COLUMN IF NOT EXISTS avg_turnaround_hours INT DEFAULT 24;

-- Projects: full wizard, AI validation report, risk explanation, funding progress
ALTER TABLE projects ADD COLUMN IF NOT EXISTS target_market TEXT;
ALTER TABLE projects ADD COLUMN IF NOT EXISTS timeline_months INT DEFAULT 6;
ALTER TABLE projects ADD COLUMN IF NOT EXISTS required_skills TEXT[] DEFAULT '{}';
ALTER TABLE projects ADD COLUMN IF NOT EXISTS document_urls JSONB DEFAULT '[]';
ALTER TABLE projects ADD COLUMN IF NOT EXISTS ai_validation_report JSONB;
ALTER TABLE projects ADD COLUMN IF NOT EXISTS risk_level VARCHAR(30);
ALTER TABLE projects ADD COLUMN IF NOT EXISTS risk_explanation TEXT;
ALTER TABLE projects ADD COLUMN IF NOT EXISTS revision_notes TEXT;
ALTER TABLE projects ADD COLUMN IF NOT EXISTS location VARCHAR(100) DEFAULT 'India';
ALTER TABLE projects ADD COLUMN IF NOT EXISTS expert_assigned_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE projects ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE projects ADD COLUMN IF NOT EXISTS funded_amount BIGINT DEFAULT 0;

UPDATE projects p
SET funded_amount = COALESCE((SELECT SUM(i.amount_invested) FROM investments i WHERE i.project_id = p.id), 0)
WHERE p.funded_amount IS NULL OR p.funded_amount = 0;

-- Fund requests: evidence, AI completion verification, rejection reason
ALTER TABLE fund_requests ADD COLUMN IF NOT EXISTS completion_notes TEXT;
ALTER TABLE fund_requests ADD COLUMN IF NOT EXISTS evidence_urls JSONB DEFAULT '[]';
ALTER TABLE fund_requests ADD COLUMN IF NOT EXISTS demo_url VARCHAR(500);
ALTER TABLE fund_requests ADD COLUMN IF NOT EXISTS ai_confidence_score INT;
ALTER TABLE fund_requests ADD COLUMN IF NOT EXISTS ai_verification_notes TEXT;
ALTER TABLE fund_requests ADD COLUMN IF NOT EXISTS rejection_reason TEXT;

-- Tasks: detailed description, estimated hours, required skills
ALTER TABLE tasks ADD COLUMN IF NOT EXISTS description TEXT;
ALTER TABLE tasks ADD COLUMN IF NOT EXISTS estimated_hours INT DEFAULT 8;
ALTER TABLE tasks ADD COLUMN IF NOT EXISTS required_skills TEXT[] DEFAULT '{}';

-- Notifications: urgency prioritisation & deep-link action
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS priority VARCHAR(20) DEFAULT 'INFO';
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS action_url VARCHAR(500);

-- Subscriptions: payment tracking & amount paid
ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS amount_paid BIGINT DEFAULT 0;
ALTER TABLE subscriptions ADD COLUMN IF NOT EXISTS razorpay_payment_id VARCHAR(255);

UPDATE investor_profiles
SET subscription_expiry = NOW() + INTERVAL '1 year'
WHERE subscription_plan IS NOT NULL AND subscription_expiry IS NULL;

INSERT INTO subscriptions (investor_id, plan, start_date, end_date, status, amount_paid)
SELECT ip.user_id, ip.subscription_plan, NOW(), COALESCE(ip.subscription_expiry, NOW() + INTERVAL '1 year'), 'ACTIVE', 7999
FROM investor_profiles ip
WHERE ip.subscription_plan IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM subscriptions s WHERE s.investor_id = ip.user_id AND s.status = 'ACTIVE');

-- Payout requests (Executor & Expert withdrawals)
CREATE TABLE IF NOT EXISTS payout_requests (
    id                 BIGSERIAL PRIMARY KEY,
    user_id            BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    amount             BIGINT NOT NULL,
    fee_deducted       BIGINT DEFAULT 0,
    net_amount         BIGINT NOT NULL,
    status             VARCHAR(30) DEFAULT 'PROCESSING',
    razorpay_payout_id VARCHAR(255),
    requested_at       TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    processed_at       TIMESTAMP WITH TIME ZONE
);
CREATE INDEX IF NOT EXISTS idx_payout_requests_user ON payout_requests(user_id);

-- File uploads (AWS S3 or local vault metadata)
CREATE TABLE IF NOT EXISTS file_uploads (
    id                BIGSERIAL PRIMARY KEY,
    uploader_id       BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    project_id        BIGINT REFERENCES projects(id) ON DELETE CASCADE,
    category          VARCHAR(50) NOT NULL,
    original_filename VARCHAR(500) NOT NULL,
    content_type      VARCHAR(150) NOT NULL,
    file_size         BIGINT NOT NULL,
    storage_key       VARCHAR(500) NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_file_uploads_uploader ON file_uploads(uploader_id);
CREATE INDEX IF NOT EXISTS idx_file_uploads_project ON file_uploads(project_id);

-- Audit logs (Compliance & observability)
CREATE TABLE IF NOT EXISTS audit_logs (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT REFERENCES users(id) ON DELETE SET NULL,
    action      VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100),
    entity_id   BIGINT,
    details     TEXT,
    created_at  TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_audit_logs_user ON audit_logs(user_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_action ON audit_logs(action);
