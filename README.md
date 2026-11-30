# ClaimDesk

An insurance claims app: customers submit claims with photos and documents, and adjusters review them and move each claim through to a decision.

> Work in progress. See the [roadmap](#roadmap).

## Tech stack

| Area | Technology |
| --- | --- |
| Backend | Java 17, Spring Boot 4, Spring Security (JWT), Spring Data JPA, Flyway, PostgreSQL |
| Frontend | Vue 3, TypeScript, Vue Router, Pinia, Tailwind CSS, Vite |
| Cloud (planned) | AWS S3, Lambda (Python), DynamoDB, SES |
| Quality | JUnit 5, Testcontainers, Vitest, ESLint, GitHub Actions |

## Run locally

Requires Java 17, Node.js 22 and Docker.

```bash
docker compose up -d                  # PostgreSQL on localhost:5433

cd backend && DEMO_ENABLED=true ./mvnw spring-boot:run  # API on http://localhost:8080

cd frontend && npm install && npm run dev   # App on http://localhost:5173 (proxies /api to the backend)
```

The home page shows a green "API is up" dot when the frontend can reach the backend.

`DEMO_ENABLED=true` creates two demo accounts (password `demo-password`, or set `DEMO_PASSWORD`), and the login page shows one-click buttons for them:

| Account | Role |
| --- | --- |
| `customer@demo.claimdesk.dev` | Customer: submits and tracks claims |
| `adjuster@demo.claimdesk.dev` | Adjuster: reviews claims |

## API

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | Public | Create a customer account; returns a token |
| `POST` | `/api/auth/login` | Public | Log in; returns a token |
| `GET` | `/api/auth/me` | Signed in | The current user |
| `GET` | `/api/ping` | Public | Liveness check |

Errors use the standard problem format (RFC 9457), with per-field messages for validation errors.

## Tests

```bash
cd backend && ./mvnw verify        # unit + integration tests (needs Docker for Testcontainers)
cd frontend && npx vitest run      # component tests
```

## Roadmap

- [x] Project setup: Spring Boot API, Vue app, PostgreSQL, CI
- [x] Accounts: sign-up and login with JWT; customer and adjuster roles
- [ ] Claims: customers submit and track claims; adjusters list, filter and review them
- [ ] Claim workflow: Submitted → In review → Approved / Rejected, with a full change history
- [ ] Documents: upload photos and PDFs straight to S3; a Python Lambda checks each file
- [ ] Notifications: email on status changes through Amazon SES
- [ ] API docs (OpenAPI), live demo with demo logins, architecture diagram

## Design decisions

- **Adjusters can't sign up.** Public sign-up always creates a customer, even if the request asks for another role, so nobody can grant themselves review powers. Adjuster accounts are created by the server (today, the demo seeder).
- **Login errors are deliberately vague.** Wrong password and unknown email return the same message, and an unknown email still runs a password check, so the response doesn't reveal which emails have accounts.
- **Stateless JWT auth.** The API signs short-lived (1 hour) HS256 tokens and keeps no sessions. The frontend keeps the token in `localStorage`, which is simple but readable by any script on the page; an `HttpOnly` cookie would be safer against XSS and is a planned improvement.
- **Flyway owns the schema.** Hibernate only validates entities against it, so every schema change is a reviewed SQL migration.
