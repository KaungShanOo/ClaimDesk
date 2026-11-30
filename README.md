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

cd backend && ./mvnw spring-boot:run  # API on http://localhost:8080

cd frontend && npm install && npm run dev   # App on http://localhost:5173 (proxies /api to the backend)
```

The home page shows a green "API is up" dot when the frontend can reach the backend.

## Tests

```bash
cd backend && ./mvnw verify        # unit + integration tests (needs Docker for Testcontainers)
cd frontend && npx vitest run      # component tests
```

## Roadmap

- [x] Project setup: Spring Boot API, Vue app, PostgreSQL, CI
- [ ] Accounts: sign-up and login with JWT; customer and adjuster roles
- [ ] Claims: customers submit and track claims; adjusters list, filter and review them
- [ ] Claim workflow: Submitted → In review → Approved / Rejected, with a full change history
- [ ] Documents: upload photos and PDFs straight to S3; a Python Lambda checks each file
- [ ] Notifications: email on status changes through Amazon SES
- [ ] API docs (OpenAPI), live demo with demo logins, architecture diagram
