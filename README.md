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

`DEMO_ENABLED=true` creates two demo accounts and five sample claims in different states (password `demo-password`, or set `DEMO_PASSWORD`), and the login page shows one-click buttons for them:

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
| `POST` | `/api/claims` | Customers | Submit a claim; starts as `SUBMITTED` |
| `GET` | `/api/claims` | Signed in | Customers: their own claims. Adjusters: all claims, filtered by `status`, `type` and `search` (reference, customer name or email). Paged with `page` and `size` (max 50) |
| `GET` | `/api/claims/{id}` | Owner or adjuster | One claim, with its full history and the statuses the viewer may move it to |
| `POST` | `/api/claims/{id}/transitions` | Adjusters | Move a claim along the workflow (`{"status": "APPROVED", "note": "..."}`); a note is required to reject |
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
- [x] Claims: customers submit and track claims; adjusters list, filter and review them
- [x] Claim workflow: Submitted → In review → Approved / Rejected, with a full change history
- [ ] Documents: upload photos and PDFs straight to S3; a Python Lambda checks each file
- [ ] Notifications: email on status changes through Amazon SES
- [ ] API docs (OpenAPI), live demo with demo logins, architecture diagram

## Claim workflow

```
SUBMITTED ──start review──▶ IN_REVIEW ──approve──▶ APPROVED
                                     └──reject───▶ REJECTED   (reason required)
```

Only adjusters move claims, and approved or rejected claims are final. Every change is stored as an event (who, when, from, to and an optional note), and customers see the whole history, including the reason for a rejection.

## Design decisions

- **Adjusters can't sign up.** Public sign-up always creates a customer, even if the request asks for another role, so nobody can grant themselves review powers. Adjuster accounts are created by the server (today, the demo seeder).
- **Login errors are deliberately vague.** Wrong password and unknown email return the same message, and an unknown email still runs a password check, so the response doesn't reveal which emails have accounts.
- **Stateless JWT auth.** The API signs short-lived (1 hour) HS256 tokens and keeps no sessions. The frontend keeps the token in `localStorage`, which is simple but readable by any script on the page; an `HttpOnly` cookie would be safer against XSS and is a planned improvement.
- **Other customers' claims return 404, not 403.** A customer asking for someone else's claim gets the same answer as for a claim that doesn't exist, so claim IDs can't be probed.
- **One query per page of claims.** The claim list loads each claim's customer in the same query (`@EntityGraph`) instead of one extra query per row, and the database has indexes for the two list views: a customer's claims, and the adjuster queue by status.
- **Readable claim numbers.** Claims have a UUID for the API and a separate `CLM-000042` reference from a database sequence for people to quote.
- **The workflow lives in the domain model.** `ClaimStatus` defines which moves are allowed and `Claim.moveTo` enforces them, so no code path can skip review or reopen a decision. The API returns the allowed next statuses, and the UI only offers those, so the rules exist in one place.
- **Two adjusters can't overwrite each other.** A claim that's already decided rejects a second decision with a 409, and optimistic locking (`@Version`) catches two changes made at the same moment. A test proves the lock by saving a stale copy of a claim.
- **An append-only history.** Status changes are recorded as `claim_events` rows that are never updated, which gives an audit trail of who decided what and why.
- **Flyway owns the schema.** Hibernate only validates entities against it, so every schema change is a reviewed SQL migration.
