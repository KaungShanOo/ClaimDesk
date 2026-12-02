# Deploying the ClaimDesk demo (free)

| Part | Service | Free plan |
| --- | --- | --- |
| Frontend | Vercel | Static site; `/api/*` is forwarded to the backend (`frontend/vercel.json`) |
| Backend | Render web service (Docker) | 512 MB, 0.1 CPU, sleeps after 15 min idle; a cold start takes 2-3 min |
| Database | Neon Postgres | 1 GB, scales to zero, no expiry |
| Files | Cloudflare R2 | 10 GB, free downloads |
| Email | Off | Render's free plan blocks SMTP; emails stay queued in the outbox |

Pick **Singapore** wherever a region is offered, so the services sit close together (and close to Thailand).
Paste secrets only into each service's dashboard; never commit them.

## 1. Neon (database)

1. Sign up at https://neon.com and create a project named `claimdesk` in **AWS Asia Pacific (Singapore)**.
2. On the project dashboard, click **Connect**, turn **Connection pooling off**, and copy the connection string,
   `postgresql://<user>:<password>@<host>/<database>?sslmode=require&channel_binding=require`.
   (The app has its own connection pool; Neon's pooler would break it.)
3. Split it into three Render settings:
   - `DB_URL` = `jdbc:postgresql://<host>/<database>?sslmode=require`
   - `DB_USER` = the user
   - `DB_PASSWORD` = the password

   Don't paste Neon's string as it is. The Java driver rejects `<user>:<password>@` in the URL, and its error
   message prints the whole URL, password included, into the logs. It also doesn't know `channel_binding`;
   `sslmode=require` already encrypts the connection.

The schema is created automatically on the backend's first start.

## 2. Cloudflare R2 (files)

1. Sign up at https://dash.cloudflare.com, open **R2 Object Storage** and complete the free R2 checkout.
2. Create a bucket named `claimdesk-documents` (location hint: Asia-Pacific).
3. In the bucket's **Settings → CORS policy**, add (replace the origin once you know your Vercel URL, step 4):
   ```json
   [
     {
       "AllowedOrigins": ["https://YOUR-VERCEL-APP.vercel.app"],
       "AllowedMethods": ["PUT", "GET", "HEAD"],
       "AllowedHeaders": ["content-type"],
       "MaxAgeSeconds": 3600
     }
   ]
   ```
4. **R2 → Manage API tokens → Create API token**: permission **Object Read & Write**, limited to that bucket.
   Copy the **Access Key ID** and **Secret Access Key** (shown once), and note your **Account ID**.

## 3. Render (backend)

1. Sign up at https://render.com with GitHub and click **New → Web Service**, then pick the `ClaimDesk` repo.
2. Settings:
   - Name: `claimdesk-api` (gives `https://claimdesk-api.onrender.com`; if taken, note the URL you get)
   - Region: Singapore · Root Directory: `backend` · Runtime: **Docker** · Instance type: **Free**
   - Health Check Path: `/actuator/health`
3. Environment variables:

   | Key | Value |
   | --- | --- |
   | `DB_URL`, `DB_USER`, `DB_PASSWORD` | from Neon (step 1) |
   | `JWT_SECRET` | a long random string: run `openssl rand -base64 48` and paste the output |
   | `S3_ENDPOINT` | `https://<ACCOUNT_ID>.r2.cloudflarestorage.com` |
   | `S3_ACCESS_KEY`, `S3_SECRET_KEY` | from R2 (step 2) |
   | `S3_BUCKET` | `claimdesk-documents` |
   | `AWS_REGION` | `auto` |
   | `S3_CREATE_BUCKET` | `false` |
   | `DEMO_ENABLED` | `true` |
   | `DEMO_PASSWORD` | `demo-password` (public on purpose; must match `frontend/.env.production`) |
   | `SIGNUP_ENABLED` | `false` |
   | `DEMO_RESET_CRON` | `0 0 3 * * *` (resets demo data daily at 03:00 UTC) |
   | `NOTIFICATIONS_ENABLED` | `false` |
   | `RATE_LIMIT_PER_MINUTE` | optional; requests per minute each signed-in user may make (default `120`, `0` turns it off) |
   | `EXPORT_RATE_LIMIT_PER_MINUTE` | optional; CSV exports per minute each signed-in user may make, on top of the limit above (default `5`, `0` turns it off) |
   | `FRONTEND_URL` | your Vercel URL (step 4), used for links in emails |

4. Create the service and wait for the first deploy. Check `https://claimdesk-api.onrender.com/api/ping`
   returns `{"status":"ok"}`.

## 4. Vercel (frontend)

1. In Vercel, **Add New → Project**, import the `ClaimDesk` repo.
2. Root Directory: `frontend` · Framework: **Vite** · Install Command: `npm ci`.
3. Deploy. Your app is at `https://<project>.vercel.app`.
4. If your Render URL isn't `https://claimdesk-api.onrender.com`, change it in `frontend/vercel.json` and push.
5. Put the Vercel URL into R2's CORS policy (step 2.3) and Render's `FRONTEND_URL` (step 3).

## Checking it works

Open the Vercel URL. On first visit a yellow banner says the server is waking (2-3 minutes from cold). Then:
log in as **Adjuster**, open a claim, start the review; log in as **Customer**, add a PDF to a claim, download it.
