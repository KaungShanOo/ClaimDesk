# ClaimDesk

[![CI](https://github.com/KaungShanOo/ClaimDesk/actions/workflows/ci.yml/badge.svg)](https://github.com/KaungShanOo/ClaimDesk/actions/workflows/ci.yml)

An insurance claims app: customers submit claims with photos and documents, and adjusters review them and move each claim through to a decision.

**Live demo: https://claimdesk-kso.vercel.app** (one-click Customer and Adjuster logins) · [API docs](https://claimdesk-kso.vercel.app/docs/index.html)

> The demo runs on free hosting that sleeps when idle, so the first visit can take a minute or two to wake the server. Demo data resets every night.

## 2-minute tour

**Try it.** On the [demo](https://claimdesk-kso.vercel.app), click **Log in**, then:

1. **Adjuster:** open a claim that's still **Submitted**, such as `CLM-000001`, click **Start review**, then **Reject** it. A reason is required. The demo is shared and resets nightly, so if someone already decided that claim today, pick another open one.
2. **Customer:** open the same claim to see the decision and its reason in the history. On an open claim, click **Add documents**, upload a PDF or photo, then **Download** it.

**Read the code.** Each feature links to where it's built and to the test that proves it.

| Feature | Code | Proved by |
| --- | --- | --- |
| Workflow rules live in the domain model, so no code path can skip review or reopen a decision | [`ClaimStatus`](backend/src/main/java/com/kaungshanoo/claimdesk/claim/ClaimStatus.java), [`Claim.moveTo`](backend/src/main/java/com/kaungshanoo/claimdesk/claim/Claim.java) | [`ClaimWorkflowIntegrationTests`](backend/src/test/java/com/kaungshanoo/claimdesk/claim/ClaimWorkflowIntegrationTests.java) |
| Two adjusters can't overwrite each other (optimistic locking) | [`Claim`](backend/src/main/java/com/kaungshanoo/claimdesk/claim/Claim.java) (`@Version`) | `savingAStaleCopyOfAClaimIsRefused` in the same test class |
| Emails through a transactional outbox, sent exactly once by several servers (`FOR UPDATE SKIP LOCKED`) | [`NotificationRepository`](backend/src/main/java/com/kaungshanoo/claimdesk/notification/NotificationRepository.java), [`NotificationSender`](backend/src/main/java/com/kaungshanoo/claimdesk/notification/NotificationSender.java) | `concurrentSendersDeliverEachEmailExactlyOnce` in [`NotificationIntegrationTests`](backend/src/test/java/com/kaungshanoo/claimdesk/notification/NotificationIntegrationTests.java): two senders, 45 emails, each delivered once |
| Files go straight from the browser to S3; the server checks their real contents | [`AttachmentService`](backend/src/main/java/com/kaungshanoo/claimdesk/claim/AttachmentService.java), [`FileType`](backend/src/main/java/com/kaungshanoo/claimdesk/claim/FileType.java) | `aProgramDisguisedAsAPdfIsRejectedAndDeleted` in [`AttachmentIntegrationTests`](backend/src/test/java/com/kaungshanoo/claimdesk/claim/AttachmentIntegrationTests.java) |
| Login in an `HttpOnly` cookie, with a CSRF guard | [`SessionCookie`](backend/src/main/java/com/kaungshanoo/claimdesk/auth/SessionCookie.java), [`BearerOrCookieTokenResolver`](backend/src/main/java/com/kaungshanoo/claimdesk/config/BearerOrCookieTokenResolver.java) | [`CookieAuthIntegrationTests`](backend/src/test/java/com/kaungshanoo/claimdesk/auth/CookieAuthIntegrationTests.java) |
| Python Lambda that makes privacy-safe photo thumbnails and can't trigger itself | [`handler.py`](lambda/thumbnails/src/handler.py), [`template.yaml`](lambda/thumbnails/template.yaml) | [`test_handler.py`](lambda/thumbnails/tests/test_handler.py) |

The reasoning behind each choice is under [Design decisions](#design-decisions).

## Architecture

```mermaid
flowchart LR
    browser["Browser<br/>Vue 3 app"]
    vercel["Vercel<br/>static app and API docs"]
    storage[("S3-compatible storage<br/>R2 in the demo, moto locally")]
    smtp["SMTP<br/>Mailpit locally"]

    subgraph render["Render (Docker)"]
        api["Spring Boot API<br/>JWT auth, claim workflow"]
        jobs["Background jobs<br/>email outbox, nightly demo reset"]
    end

    db[("PostgreSQL<br/>Neon in the demo")]

    browser -- "pages" --> vercel
    vercel -- "/api/* forwarded" --> api
    browser -- "files: PUT and GET<br/>with signed links" --> storage
    api -- "signs links, checks<br/>uploaded files" --> storage
    api -- "claims, history,<br/>outbox rows" --> db
    jobs -- "due emails<br/>(SKIP LOCKED)" --> db
    jobs --> smtp
```

The browser talks to one origin: Vercel serves the app and forwards `/api/*` to the backend, so there's no CORS setup for the API. Files are the exception: they go straight between the browser and storage through short-lived signed links, so they never pass through the API server.

## Tech stack

| Area | Technology |
| --- | --- |
| Backend | Java 17, Spring Boot 4, Spring Security (JWT), Spring Data JPA, Flyway, PostgreSQL |
| Frontend | Vue 3, TypeScript, Vue Router, Pinia, Tailwind CSS, Vite |
| Cloud | AWS S3 (AWS SDK v2; moto emulator locally), AWS Lambda (Python 3.13, Pillow, SAM). Email over SMTP (Mailpit locally) |
| Quality | JUnit 5, Testcontainers, Vitest, pytest, ESLint, GitHub Actions |
| API docs | OpenAPI 3.1 (springdoc, generated in a test), Swagger UI |

## Run locally

Requires Java 17, Node.js 22 and Docker.

```bash
docker compose up -d                  # PostgreSQL :5433, S3 emulator (moto) :5050, Mailpit :1025 (inbox at http://localhost:8025)

cd backend && DEMO_ENABLED=true ./mvnw spring-boot:run  # API on http://localhost:8080

cd frontend && npm install && npm run dev   # App on http://localhost:5173 (proxies /api to the backend)
```

The home page shows a green "Server is up" dot when the frontend can reach the backend.

`DEMO_ENABLED=true` creates three demo accounts and five sample claims in different states (password `demo-password`, or set `DEMO_PASSWORD`), and the login page shows one-click buttons for them:

| Account | Role |
| --- | --- |
| `customer@demo.claimdesk.dev` | Customer: submits and tracks claims |
| `adjuster@demo.claimdesk.dev` | Adjuster: reviews claims |
| `adjuster2@demo.claimdesk.dev` | A second adjuster: one sample claim is in their review, so the first adjuster can take it over |

## API

Interactive docs (Swagger UI, with "Try it out") are at `/docs/index.html` in the app, from [`frontend/public/docs/openapi.json`](frontend/public/docs/openapi.json). Click **Authorize** and paste a token from `POST /api/auth/login`. The header links to them only on the public demo, where people look at the project; customers and adjusters of a real deployment have no use for them. Locally, open `/docs/index.html` directly.

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | Public | Create a customer account and log in |
| `POST` | `/api/auth/login` | Public | Log in; sets the session cookie and returns a token |
| `POST` | `/api/auth/logout` | Public | Deletes the session cookie |
| `GET` | `/api/auth/me` | Signed in | The current user |
| `POST` | `/api/claims` | Customers | Submit a claim; starts as `SUBMITTED` |
| `GET` | `/api/claims` | Signed in | Customers: their own claims. Adjusters: all claims, filtered by `status`, `type` and `search` (reference, customer name or email). Sorted by `sort` (`SUBMITTED`, `REFERENCE`, `CUSTOMER`, `TYPE`, `INCIDENT_DATE`, `AMOUNT`, `STATUS` or `REVIEWER`) and `direction` (`ASC` or `DESC`), newest first by default. Paged with `page` and `size` (max 50) |
| `GET` | `/api/claims/export` | Adjusters | The claim list as a CSV file: same filters and sort, every page up to 5,000 claims, with each decision's time and note. `X-Total-Count` says how many matched, so a cut-off file can be told apart |
| `GET` | `/api/claims/summary` | Adjusters | Queue counts: new claims, claims in review, and new ones waiting more than 2 days |
| `GET` | `/api/claims/{id}` | Owner or adjuster | One claim, with its full history, the statuses the viewer may move it to, and whether they may edit it |
| `PUT` | `/api/claims/{id}` | Claim owner | Edit the claim while it's `SUBMITTED` |
| `DELETE` | `/api/claims/{id}` | Claim owner | Delete the claim, its history and its files while it's `SUBMITTED` |
| `POST` | `/api/claims/{id}/transitions` | Adjusters | Move a claim along the workflow (`{"status": "APPROVED", "note": "..."}`); a note is required to reject |
| `POST` | `/api/claims/{id}/attachments` | Claim owner | Get a signed upload link for one PDF, PNG or JPEG (max 10 MB) |
| `POST` | `/api/claims/{id}/attachments/{attachmentId}/complete` | Claim owner | After uploading: verify the file and add it to the claim |
| `GET` | `/api/claims/{id}/attachments/{attachmentId}/download` | Owner or adjuster | A download link that expires in 5 minutes |
| `DELETE` | `/api/claims/{id}/attachments/{attachmentId}` | Claim owner | Remove a document and its file while the claim is `SUBMITTED` |
| `GET` | `/api/ping` | Public | Liveness check |

Every error uses the standard problem format (RFC 9457), with per-field messages for validation errors. That includes the `401` and `403` that Spring Security sends before a request reaches a controller, so clients handle one error format.

## Tests

```bash
cd backend && ./mvnw verify        # unit + integration tests (needs Docker for Testcontainers)
cd frontend && npx vitest run      # component tests
cd lambda/thumbnails && pip install -r requirements-dev.txt && python -m pytest   # thumbnail Lambda (S3 via moto)
```

The API spec is generated from the code by a test, which fails if the committed spec is out of date. After changing an endpoint, update it with:

```bash
cd backend && ./mvnw test -Dtest=OpenApiSpecTests -Dopenapi.write=true
```

## Roadmap

- [x] Project setup: Spring Boot API, Vue app, PostgreSQL, CI
- [x] Accounts: sign-up and login with JWT; customer and adjuster roles
- [x] Claims: customers submit and track claims; adjusters list, filter, sort and review them
- [x] Claim workflow: Submitted → In review → Approved / Rejected, with a full change history
- [x] Documents: upload photos and PDFs straight to S3; the server verifies each file's real contents
- [x] Image thumbnails with a Python Lambda triggered by S3 uploads (built and tested; runs on AWS, not in the free demo)
- [x] Notifications: email on submission and every status change, through a transactional outbox
- [x] Live demo with demo logins on free hosting (Vercel, Render, Neon, Cloudflare R2; see [docs/DEPLOY.md](docs/DEPLOY.md))
- [x] API docs (OpenAPI), architecture diagram
- [x] Day/Night mode: follows the system setting until the user picks one
- [x] CSV export: adjusters download the filtered, sorted claim list for Excel or Google Sheets

## Claim workflow

```
SUBMITTED ──start review──▶ IN_REVIEW ──approve──▶ APPROVED
                                     └──reject───▶ REJECTED   (reason required)
```

Only adjusters move claims, and approved or rejected claims are final. Until review starts, the claim is still the customer's: they can edit it, remove documents, or delete it outright, since there's no decision to keep a record of. Once an adjuster starts the review, it's locked, so nothing changes under the adjuster; a customer's edit or delete that races the adjuster's "Start review" fails with a 409 thanks to the version check. Every change is stored as an event (who, when, from, to and an optional note), and customers see the whole history, including the reason for a rejection.

## Document uploads

```
Browser ──1. ask for upload link──▶ API ──signs a 10-minute PUT URL──▶ Browser
Browser ──2. PUT the file──────────────────────────────────────────▶ S3
Browser ──3. "done"──▶ API ──HEAD + read first bytes──▶ S3 ──▶ available, or deleted
```

Files never pass through the API server, so it doesn't spend memory or bandwidth on them, the same pattern real S3 apps use.

## Image thumbnails

A Python Lambda ([`lambda/thumbnails`](lambda/thumbnails)) makes a small JPEG preview of every photo uploaded to a claim:

```
S3 ObjectCreated  claims/{claimId}/{attachmentId} ──▶ Lambda ──PNG/JPEG──▶ thumbnails/claims/{claimId}/{attachmentId}.jpg
S3 ObjectRemoved  claims/...                      ──▶ Lambda ──────────▶ deletes the thumbnail
```

- **Can't trigger itself.** The bucket only notifies for `claims/`, and thumbnails are written under `thumbnails/`, so a thumbnail never starts another run (the classic S3-to-Lambda loop). The handler also ignores anything outside `claims/`.
- **Least privilege.** The function can read `claims/*` and write or delete `thumbnails/*`, nothing else.
- **No location data in previews.** Phone photos often carry the GPS position where they were taken. Thumbnails are rebuilt from the pixels alone, after applying the photo's rotation, so no EXIF or other metadata carries over.
- **Hostile files are skipped, not crashed on.** PDFs, files that only pretend to be images, and decompression bombs (a small file that decodes into a huge image) get no thumbnail.
- **Shown in the claim.** With `THUMBNAILS_ENABLED=true`, the API gives each photo a 15-minute signed `thumbnailUrl` (signed locally, so listing documents makes no storage calls), and the documents list shows the preview. The Lambda runs a moment after upload, so the page retries a missing preview a few times, then shows a plain file icon. The setting is off by default, because without the Lambda there are no previews to link to.
- **Tested without AWS.** pytest runs the handler against moto's in-memory S3 in CI. [`template.yaml`](lambda/thumbnails/template.yaml) (AWS SAM) deploys the bucket, the function on arm64 and its two triggers.

**See previews locally.** The S3 emulator can't call Lambda, so [`run_local.py`](lambda/thumbnails/run_local.py) stands in for S3's notifications: it watches the emulator's bucket and passes the real handler the same events S3 would send.

```bash
cd lambda/thumbnails && python3 -m venv .venv && .venv/bin/pip install -r requirements-dev.txt
.venv/bin/python run_local.py                                 # leave running
cd backend && DEMO_ENABLED=true THUMBNAILS_ENABLED=true ./mvnw spring-boot:run
```

The free live demo stores files in Cloudflare R2, which can't trigger Lambda, so thumbnails run only in an AWS deployment.

## Email notifications

Customers get an email when their claim is received and whenever its status changes; a rejection email includes the adjuster's reason. Locally every email lands in Mailpit at http://localhost:8025.

```
POST /transitions ──▶ one transaction: update claim + add history event + insert notification row
                                                                     │
          background job, every 5 s: lock due rows (SKIP LOCKED) ──▶ send over SMTP ──▶ SENT
                                                    on failure: retry after 1, 2, 4, 8 min, then FAILED
```

## Design decisions

- **Adjusters can't sign up.** Public sign-up always creates a customer, even if the request asks for another role, so nobody can grant themselves review powers. Adjuster accounts are created by the server (today, the demo seeder).
- **Login errors are deliberately vague.** Wrong password and unknown email return the same message, and an unknown email still runs a password check, so the response doesn't reveal which emails have accounts.
- **Stateless JWT auth in an `HttpOnly` cookie.** The API signs short-lived (1 hour) HS256 tokens and keeps no sessions. Browsers get the token as an `HttpOnly; Secure; SameSite=Strict` cookie scoped to `/api`, so a script injected into the page (XSS) can't read it; the frontend never sees the token. Because browsers send cookies by themselves, changes made with the cookie also need an `X-Requested-With` header, which other sites can't add without a CORS preflight the API never approves (CSRF). API clients and the API docs use the same token as an `Authorization: Bearer` header instead.
- **Other customers' claims return 404, not 403.** A customer asking for someone else's claim gets the same answer as for a claim that doesn't exist, so claim IDs can't be probed.
- **One query per page of claims.** The claim list loads each claim's customer in the same query (`@EntityGraph`) instead of one extra query per row, and the database has indexes for the two list views: a customer's claims, and the adjuster queue by status.
- **The claim list is sorted by the database, not the browser.** The adjuster queue shows 20 claims a page, so sorting in the browser would only reorder the page on screen. The API sorts before paging, by a fixed list of columns so a request can't sort by arbitrary properties. Ties are broken newest first, so claims don't jump between pages, and claims without a reviewer come last either way. The sort is in the URL like the filters, so a sorted view can be bookmarked.
- **CSV export is safe to open in Excel.** Customers write the descriptions, so a cell starting with `=`, `+`, `-` or `@` (even after spaces) gets a leading `'` and opens as text instead of running as a formula (CSV injection). The file starts with a UTF-8 byte order mark so Excel shows names in any language correctly, amounts are plain numbers and times are UTC, so they sort and add up. CSV rather than `.xlsx` keeps it to one small class with no extra library, and every spreadsheet app opens it. The export reuses the list's filters and sort, so it holds exactly what the adjuster is looking at. One export loads up to 5,000 claims, so it has its own rate limit of 5 a minute per user on top of the general one.
- **Readable claim numbers.** Claims have a UUID for the API and a separate `CLM-000042` reference from a database sequence for people to quote.
- **The workflow lives in the domain model.** `ClaimStatus` defines which moves are allowed and `Claim.moveTo` enforces them, so no code path can skip review or reopen a decision. The API returns the allowed next statuses, and the UI only offers those, so the rules exist in one place.
- **Two adjusters can't overwrite each other.** A claim that's already decided rejects a second decision with a 409, and optimistic locking (`@Version`) catches two changes made at the same moment. A test proves the lock by saving a stale copy of a claim.
- **An append-only history.** Status changes are recorded as `claim_events` rows that are never updated, which gives an audit trail of who decided what and why.
- **Uploads are verified, not trusted.** The upload link signs the declared type and size, so S3 refuses anything else. After upload, the server checks the stored size and the file's first bytes ("magic numbers"), so a program renamed to `invoice.pdf` is deleted and refused.
- **File names never touch storage paths.** Objects are stored as `claims/{claimId}/{attachmentId}`; the user's file name is cleaned of folders and control characters and only used as the download name, so names like `../../secret.pdf` can't steer where anything is written.
- **Free to develop.** Locally and in CI, S3 is the [moto](https://github.com/getmoto/moto) emulator in Docker: no AWS account or token needed. The same code talks to real S3 by leaving `S3_ENDPOINT` empty. (moto doesn't check signatures, so the tests assert what gets signed; real S3 enforces it.)
- **Emails go through a transactional outbox.** The email is a row saved in the same transaction as the claim change, so it exists only if the change was committed, and a slow or broken mail server never fails or slows an adjuster's action. A background job sends due rows and retries failures with backoff. Rows are claimed with `FOR UPDATE SKIP LOCKED`, so several server instances never send the same email twice; a test runs two senders at once and checks 45 emails arrive exactly once (with the locking removed, 90 arrive).
- **Runs on free hosting.** The demo targets Render's free plan (512 MB, 0.1 CPU). The Docker image uses class data sharing, trained during the build, plus the quick JIT compiler, which cut Spring's context setup at 0.1 CPU from 132 s to 33 s. It runs in about 290 MB. The frontend explains the wake-up wait instead of looking broken. A nightly job resets the demo data.
- **API docs can't drift, and cost the server nothing.** springdoc is a test-only dependency: a test boots the app, generates the OpenAPI spec and compares it with the committed copy, so CI fails if an endpoint changes without its docs. The deployed server doesn't scan controllers at startup, which matters at 0.1 CPU, and the docs page is a static file on Vercel that stays up while the backend sleeps.
- **Flyway owns the schema.** Hibernate only validates entities against it, so every schema change is a reviewed SQL migration.
