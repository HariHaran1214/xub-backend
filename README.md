# XUB Backend

**Execution UnBound** — Professional Hub for High Impact Projects

## Tech Stack
- Spring Boot 3.2 + Java 21
- Spring Security 6 with JWT (httpOnly cookies)
- Spring Data JPA + PostgreSQL
- Spring WebSocket (STOMP over SockJS)
- Redis (sessions, caching)
- Flyway (database migrations)
- Anthropic Claude API (AI features)
- Razorpay (subscriptions)

## Prerequisites
- Java 21
- PostgreSQL 15+
- Redis 7+

## Setup
1. Clone the repository
2. Create PostgreSQL database:
   ```sql
   CREATE DATABASE xub_db;
   CREATE USER xub_user WITH PASSWORD 'xub_password';
   GRANT ALL PRIVILEGES ON DATABASE xub_db TO xub_user;
   ```
3. Update `src/main/resources/application.properties` with your credentials
4. Encode your JWT secret as Base64:
   ```bash
   echo -n "your-256-bit-secret-key-here-min-32-chars" | base64
   ```
5. Run the application:
   ```bash
   ./mvnw spring-boot:run
   ```

## API Endpoints

### Auth
- `POST /api/auth/register` — Register with role
- `POST /api/auth/login` — Login, returns JWT in cookies
- `POST /api/auth/refresh` — Refresh token
- `POST /api/auth/logout` — Clear cookies

### Investor
- `GET /api/investor/dashboard`
- `GET /api/investor/projects/recommended`
- `POST /api/investor/invest`
- `POST /api/investor/milestone/approve`
- `POST /api/investor/milestone/reject`

### Ideator
- `POST /api/ideator/project/submit`
- `GET /api/ideator/project/active`
- `POST /api/ideator/fund/request`
- `GET /api/ideator/team/suggestions`

### Executor
- `GET /api/executor/projects/matched`
- `GET /api/executor/tasks/current`
- `POST /api/executor/task/step/complete`
- `GET /api/executor/earnings`

### Expert
- `GET /api/expert/reviews/pending`
- `POST /api/expert/review/submit`
- `GET /api/expert/earnings`

### AI
- `POST /api/ai/chat`
- `GET /api/ai/sessions`
- `POST /api/ai/session/share`

### Payment
- `POST /api/payment/subscription/create`
- `POST /api/payment/webhook`

### Notifications
- `GET /api/notifications`
- `POST /api/notifications/read/{id}`

## Seed Data
Default test users (password: `Password123!`):
- `investor@xub.com` (Investor)
- `ideator@xub.com` (Ideator)
- `executor@xub.com` (Executor)
- `expert@xub.com` (Expert)
