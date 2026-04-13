-- ═══════════════════════════════════════════════════════════
-- XUB Platform — Initial Database Schema
-- ═══════════════════════════════════════════════════════════

-- Enum types
CREATE TYPE user_role AS ENUM ('INVESTOR', 'IDEATOR', 'EXECUTOR', 'EXPERT');
CREATE TYPE project_status AS ENUM ('DRAFT', 'UNDER_REVIEW', 'APPROVED', 'FUNDED', 'IN_PROGRESS', 'COMPLETED', 'REJECTED');
CREATE TYPE milestone_status AS ENUM ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'APPROVED');
CREATE TYPE fund_request_status AS ENUM ('PENDING', 'APPROVED', 'REJECTED');
CREATE TYPE subscription_plan AS ENUM ('MONTHLY', 'QUARTERLY', 'HALF_YEARLY', 'YEARLY');
CREATE TYPE subscription_status AS ENUM ('ACTIVE', 'EXPIRED', 'CANCELLED');
CREATE TYPE earning_type AS ENUM ('SALARY', 'REVIEW_FEE', 'ROI');
CREATE TYPE chat_session_type AS ENUM ('RESEARCH', 'DEVELOPMENT');
CREATE TYPE chat_message_role AS ENUM ('USER', 'ASSISTANT');
CREATE TYPE team_member_status AS ENUM ('INVITED', 'ACTIVE', 'REMOVED');
CREATE TYPE investment_status AS ENUM ('ACTIVE', 'COMPLETED', 'CANCELLED');
CREATE TYPE task_status AS ENUM ('TODO', 'IN_PROGRESS', 'COMPLETED');

-- ── Users ──
CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(255) NOT NULL,
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    role            user_role NOT NULL,
    profile_pic     VARCHAR(500),
    is_active       BOOLEAN DEFAULT TRUE,
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role ON users(role);

-- ── Investor Profiles ──
CREATE TABLE investor_profiles (
    id                  BIGSERIAL PRIMARY KEY,
    user_id             BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    subscription_plan   subscription_plan,
    subscription_expiry TIMESTAMP WITH TIME ZONE,
    portfolio_value     BIGINT DEFAULT 0,
    total_invested      BIGINT DEFAULT 0,
    created_at          TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- ── Ideator Profiles ──
CREATE TABLE ideator_profiles (
    id               BIGSERIAL PRIMARY KEY,
    user_id          BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    bio              TEXT,
    sector_expertise VARCHAR(255),
    created_at       TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- ── Executor Profiles ──
CREATE TABLE executor_profiles (
    id                  BIGSERIAL PRIMARY KEY,
    user_id             BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    skills              TEXT[] DEFAULT '{}',
    experience_level    VARCHAR(50),
    portfolio_url       VARCHAR(500),
    rating              DECIMAL(3,2) DEFAULT 0.00,
    completed_projects  INT DEFAULT 0,
    created_at          TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- ── Expert Profiles ──
CREATE TABLE expert_profiles (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    specialization  VARCHAR(255),
    rating          DECIMAL(3,2) DEFAULT 0.00,
    total_reviews   INT DEFAULT 0,
    badges          TEXT[] DEFAULT '{}',
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- ── Projects ──
CREATE TABLE projects (
    id              BIGSERIAL PRIMARY KEY,
    ideator_id      BIGINT NOT NULL REFERENCES users(id),
    title           VARCHAR(500) NOT NULL,
    sector          VARCHAR(100) NOT NULL,
    description     TEXT NOT NULL,
    fund_required   BIGINT NOT NULL,
    status          project_status DEFAULT 'DRAFT',
    ai_score        INT,
    ai_summary      TEXT,
    expert_id       BIGINT REFERENCES users(id),
    expert_score    INT,
    expert_notes    TEXT,
    created_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_projects_ideator ON projects(ideator_id);
CREATE INDEX idx_projects_status ON projects(status);
CREATE INDEX idx_projects_sector ON projects(sector);

-- ── Investments ──
CREATE TABLE investments (
    id               BIGSERIAL PRIMARY KEY,
    investor_id      BIGINT NOT NULL REFERENCES users(id),
    project_id       BIGINT NOT NULL REFERENCES projects(id),
    amount_invested  BIGINT NOT NULL,
    escrow_held      BIGINT NOT NULL,
    escrow_released  BIGINT NOT NULL,
    status           investment_status DEFAULT 'ACTIVE',
    invested_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_investments_investor ON investments(investor_id);
CREATE INDEX idx_investments_project ON investments(project_id);

-- ── Milestones ──
CREATE TABLE milestones (
    id           BIGSERIAL PRIMARY KEY,
    project_id   BIGINT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    title        VARCHAR(500) NOT NULL,
    description  TEXT,
    fund_amount  BIGINT DEFAULT 0,
    status       milestone_status DEFAULT 'PENDING',
    due_date     TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_milestones_project ON milestones(project_id);

-- ── Fund Requests ──
CREATE TABLE fund_requests (
    id                BIGSERIAL PRIMARY KEY,
    project_id        BIGINT NOT NULL REFERENCES projects(id),
    ideator_id        BIGINT NOT NULL REFERENCES users(id),
    milestone_id      BIGINT REFERENCES milestones(id),
    amount_requested  BIGINT NOT NULL,
    status            fund_request_status DEFAULT 'PENDING',
    requested_at      TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    reviewed_at       TIMESTAMP WITH TIME ZONE
);
CREATE INDEX idx_fund_requests_project ON fund_requests(project_id);

-- ── Project Team ──
CREATE TABLE project_team (
    id           BIGSERIAL PRIMARY KEY,
    project_id   BIGINT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    executor_id  BIGINT NOT NULL REFERENCES users(id),
    role_title   VARCHAR(255) NOT NULL,
    budget       BIGINT DEFAULT 0,
    status       team_member_status DEFAULT 'INVITED',
    joined_at    TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_project_team_project ON project_team(project_id);
CREATE INDEX idx_project_team_executor ON project_team(executor_id);

-- ── Tasks ──
CREATE TABLE tasks (
    id             BIGSERIAL PRIMARY KEY,
    project_id     BIGINT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    executor_id    BIGINT REFERENCES users(id),
    milestone_id   BIGINT REFERENCES milestones(id),
    title          VARCHAR(500) NOT NULL,
    steps          JSONB DEFAULT '[]',
    status         task_status DEFAULT 'TODO',
    ai_guidance    TEXT,
    created_at     TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at     TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_tasks_project ON tasks(project_id);
CREATE INDEX idx_tasks_executor ON tasks(executor_id);

-- ── Earnings ──
CREATE TABLE earnings (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT NOT NULL REFERENCES users(id),
    project_id    BIGINT REFERENCES projects(id),
    amount        BIGINT NOT NULL,
    fee_deducted  BIGINT DEFAULT 0,
    net_amount    BIGINT NOT NULL,
    type          earning_type NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_earnings_user ON earnings(user_id);

-- ── Subscriptions ──
CREATE TABLE subscriptions (
    id                       BIGSERIAL PRIMARY KEY,
    investor_id              BIGINT NOT NULL REFERENCES users(id),
    plan                     subscription_plan NOT NULL,
    razorpay_subscription_id VARCHAR(255),
    start_date               TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    end_date                 TIMESTAMP WITH TIME ZONE,
    status                   subscription_status DEFAULT 'ACTIVE',
    created_at               TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_subscriptions_investor ON subscriptions(investor_id);

-- ── AI Chat Sessions ──
CREATE TABLE ai_chat_sessions (
    id                    BIGSERIAL PRIMARY KEY,
    user_id               BIGINT NOT NULL REFERENCES users(id),
    project_id            BIGINT REFERENCES projects(id),
    session_type          chat_session_type NOT NULL,
    title                 VARCHAR(500),
    shared_with_expert    BOOLEAN DEFAULT FALSE,
    created_at            TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at            TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_ai_sessions_user ON ai_chat_sessions(user_id);

-- ── AI Chat Messages ──
CREATE TABLE ai_chat_messages (
    id          BIGSERIAL PRIMARY KEY,
    session_id  BIGINT NOT NULL REFERENCES ai_chat_sessions(id) ON DELETE CASCADE,
    role        chat_message_role NOT NULL,
    content     TEXT NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_ai_messages_session ON ai_chat_messages(session_id);

-- ── Notifications ──
CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT NOT NULL REFERENCES users(id),
    type       VARCHAR(100) NOT NULL,
    title      VARCHAR(500) NOT NULL,
    message    TEXT,
    is_read    BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);
CREATE INDEX idx_notifications_user ON notifications(user_id);
CREATE INDEX idx_notifications_unread ON notifications(user_id, is_read) WHERE is_read = FALSE;
