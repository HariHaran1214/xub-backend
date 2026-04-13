-- ═══════════════════════════════════════════════════════════
-- XUB Platform — Seed Data for Testing
-- ═══════════════════════════════════════════════════════════
-- Password for all seed users: "Password123!" (bcrypt hashed)

INSERT INTO users (name, email, password_hash, role, is_active) VALUES
('Arjun Mehta', 'investor@xub.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'INVESTOR', true),
('Priya Sharma', 'ideator@xub.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'IDEATOR', true),
('Rohan Kumar', 'executor@xub.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'EXECUTOR', true),
('Dr. Sunita Patel', 'expert@xub.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'EXPERT', true);

-- Investor profile
INSERT INTO investor_profiles (user_id, subscription_plan, portfolio_value, total_invested)
VALUES (1, 'YEARLY', 2450000, 1500000);

-- Ideator profile
INSERT INTO ideator_profiles (user_id, bio, sector_expertise)
VALUES (2, 'Serial innovator passionate about sustainable technology', 'Cleantech');

-- Executor profile
INSERT INTO executor_profiles (user_id, skills, experience_level, rating, completed_projects)
VALUES (3, ARRAY['React', 'TypeScript', 'Node.js', 'Spring Boot', 'PostgreSQL'], 'MID_LEVEL', 4.50, 5);

-- Expert profile
INSERT INTO expert_profiles (user_id, specialization, rating, total_reviews, badges)
VALUES (4, 'Agritech', 4.90, 28, ARRAY['Top Reviewer', 'Domain Expert', 'Fast Reviewer']);

-- Sample project
INSERT INTO projects (ideator_id, title, sector, description, fund_required, status, ai_score, ai_summary, expert_id, expert_score)
VALUES (
    2,
    'AI-Powered Agri Assistant',
    'Agritech',
    'An intelligent agricultural assistant that uses satellite imagery and IoT sensor data to provide real-time crop health monitoring, pest detection, and yield optimization recommendations for small and medium-scale farmers.',
    500000,
    'FUNDED',
    85,
    'Strong problem-solution fit with growing agritech market (CAGR 12%). Clear differentiation through AI + IoT integration. Moderate execution risk mitigated by experienced team.',
    4,
    88
);

-- Sample investment
INSERT INTO investments (investor_id, project_id, amount_invested, escrow_held, escrow_released, status)
VALUES (1, 1, 500000, 350000, 150000, 'ACTIVE');

-- Sample milestones
INSERT INTO milestones (project_id, title, description, fund_amount, status, due_date) VALUES
(1, 'MVP Development', 'Build core dashboard UI and sensor integration', 100000, 'COMPLETED', NOW() + INTERVAL '30 days'),
(1, 'Beta Testing', 'Deploy to 50 pilot farms and collect feedback', 100000, 'IN_PROGRESS', NOW() + INTERVAL '60 days'),
(1, 'Market Launch', 'Full product launch to target regions', 150000, 'PENDING', NOW() + INTERVAL '120 days');

-- Sample project team
INSERT INTO project_team (project_id, executor_id, role_title, budget, status)
VALUES (1, 3, 'Frontend Developer', 25000, 'ACTIVE');

-- Sample task
INSERT INTO tasks (project_id, executor_id, milestone_id, title, steps, status, ai_guidance)
VALUES (
    1, 3, 2,
    'Build Dashboard UI',
    '[{"step": "Create component structure", "completed": true}, {"step": "Implement data visualization charts", "completed": true}, {"step": "Integrate with sensor API", "completed": false}]',
    'IN_PROGRESS',
    'Focus on responsive design patterns. Use Recharts for data visualization. Ensure the dashboard loads within 2 seconds for optimal UX.'
);

-- Sample earnings
INSERT INTO earnings (user_id, project_id, amount, fee_deducted, net_amount, type)
VALUES (3, 1, 25000, 2500, 22500, 'SALARY');

-- Sample notifications
INSERT INTO notifications (user_id, type, title, message) VALUES
(1, 'FUND_REQUEST', 'Fund Release Request', 'Priya Sharma has requested ₹1,00,000 for milestone: Beta Testing'),
(2, 'PROJECT_UPDATE', 'Project Approved', 'Your project "AI-Powered Agri Assistant" has been approved by the expert panel'),
(3, 'TASK_ASSIGNED', 'New Task Assigned', 'You have been assigned to "Build Dashboard UI" in AI-Powered Agri Assistant'),
(4, 'REVIEW_ASSIGNED', 'New Review Assignment', 'A new project needs your expert review: "AI-Powered Agri Assistant"');
