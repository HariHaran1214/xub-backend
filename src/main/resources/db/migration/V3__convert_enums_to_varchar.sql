-- ═══════════════════════════════════════════════════════════
-- XUB Platform — V3: Convert Enums to VARCHAR for JPA Compatibility
-- ═══════════════════════════════════════════════════════════

-- Convert columns
ALTER TABLE users ALTER COLUMN role TYPE VARCHAR(50);
ALTER TABLE projects ALTER COLUMN status TYPE VARCHAR(50);
ALTER TABLE milestones ALTER COLUMN status TYPE VARCHAR(50);
ALTER TABLE fund_requests ALTER COLUMN status TYPE VARCHAR(50);
ALTER TABLE investor_profiles ALTER COLUMN subscription_plan TYPE VARCHAR(50);
ALTER TABLE subscriptions ALTER COLUMN plan TYPE VARCHAR(50);
ALTER TABLE subscriptions ALTER COLUMN status TYPE VARCHAR(50);
ALTER TABLE earnings ALTER COLUMN type TYPE VARCHAR(50);
ALTER TABLE ai_chat_sessions ALTER COLUMN session_type TYPE VARCHAR(50);
ALTER TABLE ai_chat_messages ALTER COLUMN role TYPE VARCHAR(50);
ALTER TABLE project_team ALTER COLUMN status TYPE VARCHAR(50);
ALTER TABLE investments ALTER COLUMN status TYPE VARCHAR(50);
ALTER TABLE tasks ALTER COLUMN status TYPE VARCHAR(50);

-- Drop types
DROP TYPE IF EXISTS user_role, project_status, milestone_status, fund_request_status, 
                subscription_plan, subscription_status, earning_type, 
                chat_session_type, chat_message_role, team_member_status, 
                investment_status, task_status CASCADE;
