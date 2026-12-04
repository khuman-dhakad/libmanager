# LibManager SaaS — Production Deployment & Operations Runbook

This runbook documents production provisioning, secrets generation, third-party Indian gateway setup (Meta WhatsApp Cloud API, MSG91 DLT, Razorpay, Cloudflare R2), observability, automated PostgreSQL backups, and launch verification on a Linux VPS (`2 GB – 4 GB RAM`).

---

## 1. Server Sizing & Initial VPS Hardening (Ubuntu 24.04 LTS)

- **Recommended Instance:** 2 vCPU, **4 GB RAM** (minimum 2 GB RAM with 2 GB swap enabled), 40 GB NVMe SSD in **Mumbai (`ap-south-1` / `bom`)** or **Hyderabad**.
- **Firewall (`ufw`):** Allow ONLY SSH (`22`), HTTP (`80`), and HTTPS (`443` TCP + UDP for HTTP/3 QUIC). **Never open ports `5432`, `6379`, or `8080` publicly.**
- **Directory Setup:**
  ```bash
  sudo mkdir -p /opt/libmanager && sudo chown "$USER:$USER" /opt/libmanager
  cd /opt/libmanager
  ```

---

## 2. Cryptographic Secrets & `.env` Configuration

Generate production keys on the server (never reuse dev keys from `.env.example`):

```bash
# 1. 32-byte AES-256-GCM key for Aadhaar encryption
openssl rand -base64 32

# 2. 64+ character HMAC-SHA512 secret for JWT signing
openssl rand -base64 48

# 3. Strong PostgreSQL, Redis, Webhook Verify & GPG Backup Passphrases
openssl rand -hex 24
```

Create `/opt/libmanager/.env`:

```env
DOMAIN_NAME=app.libmanager.in
ACME_EMAIL=ops@libmanager.in

# PostgreSQL 16
DB_NAME=libmanager
DB_USER=libmanager
DB_PASSWORD=<STRONG_PG_PASSWORD>
DB_POOL_MAX_SIZE=25
DB_POOL_MIN_IDLE=5

# Redis 7
REDIS_PASSWORD=<STRONG_REDIS_PASSWORD>

# Auth & PII Encryption
AADHAAR_ENCRYPTION_KEY_BASE64=<32_BYTE_BASE64_KEY>
JWT_SECRET=<64_PLUS_CHAR_SECRET>
OTP_PROVIDER=msg91
MSG91_AUTH_KEY=<MSG91_KEY>
MSG91_TEMPLATE_ID=<DLT_APPROVED_TEMPLATE_ID>
MSG91_SENDER_ID=LIBMGR

# Meta WhatsApp Cloud API
WHATSAPP_PHONE_NUMBER_ID=<META_PHONE_NUMBER_ID>
WHATSAPP_ACCESS_TOKEN=<PERMANENT_SYSTEM_USER_TOKEN>
WHATSAPP_APP_SECRET=<META_APP_SECRET>
WHATSAPP_WEBHOOK_VERIFY_TOKEN=<RANDOM_VERIFY_TOKEN>

# Cloudflare R2 Private Object Storage
S3_ENDPOINT=https://<CF_ACCOUNT_ID>.r2.cloudflarestorage.com
S3_BUCKET=libmanager-assets
S3_REGION=auto
S3_ACCESS_KEY_ID=<R2_ACCESS_KEY_ID>
S3_SECRET_ACCESS_KEY=<R2_SECRET_ACCESS_KEY>

# Razorpay Subscriptions + Webhooks
RAZORPAY_KEY_ID=rzp_live_XXXXXXXXXXXX
RAZORPAY_KEY_SECRET=<RAZORPAY_SECRET>
RAZORPAY_WEBHOOK_SECRET=<RAZORPAY_WEBHOOK_SECRET>

# Observability
SENTRY_DSN=<BACKEND_SENTRY_DSN>
NEXT_PUBLIC_SENTRY_DSN=<FRONTEND_SENTRY_DSN>
NEXT_PUBLIC_APP_NAME=LibManager
```

---

## 3. DNS & SSL Setup

1. Create **A / AAAA** DNS records pointing `libmanager.in` (or your subdomain) to your VPS public IPv4/IPv6.
2. If fronting with Cloudflare DNS, set SSL/TLS encryption mode to **Full (Strict)** so Caddy's automated Let's Encrypt certificate verifies end-to-end.
3. Verify external block on internal endpoints:
   ```bash
   curl -i https://app.libmanager.in/actuator/prometheus   # MUST return 404 from Caddy
   ```

---

## 4. Cloudflare R2 Storage & 90-Day PDF Receipt Purge Rule

1. Create private bucket `libmanager-assets` with **Public Access Disabled** (R2.dev disabled, custom domain disabled).
2. Configure bucket CORS allowing ONLY your production domain `PUT` uploads (`https://app.libmanager.in`) for Student Photos, Aadhaar Docs, Branch Logos, and Signatures.
3. **Mandatory Privacy Lifecycle Rule (DPDP 2023):** Add an R2 Object Lifecycle rule expiring objects matching prefix `receipt-pdfs/` **90 days** after creation automatically.

---

## 5. Meta WhatsApp Cloud API & Utility Template Setup (`en` & `hi`)

Submit the following 3 **Utility-category** templates inside Meta WhatsApp Manager under both **`en`** and **`hi`** languages (`Marketing` templates are disabled in code):

1. **`library_fee_receipt_pdf`** (`Header`: Document PDF, `Body` 5 vars):
   - *English (`en`):* `Hello {{1}}, thank you for your fee payment at {{2}}. Amount Paid: INR {{3}} (Balance Due: INR {{4}}). Receipt #{{5}} is attached above.`
   - *Hindi (`hi`):* `नमस्ते {{1}}, {{2}} में फीस जमा करने के लिए धन्यवाद। जमा राशि: ₹{{3}} (बकाया: ₹{{4}})। रसीद #{{5}} ऊपर संलग्न है।`
2. **`library_payment_due_notice`** (`Body` 4 vars):
   - *English (`en`):* `Reminder: Hi {{1}} ({{2}}), a balance fee of INR {{3}} is pending at your study library for period ending {{4}}. Please clear dues at the desk.`
   - *Hindi (`hi`):* `रिमाइंडर: नमस्ते {{1}} ({{2}}), आपकी लाइब्रेरी में ₹{{3}} की बकाया फीस ({{4}} तक) शेष है। कृपया समय पर जमा करें।`
3. **`library_seat_expiry_reminder`** (`Body` 4 vars):
   - *English (`en`):* `Hello {{1}}, your reserved seat {{2}} ({{3}}) expires on {{4}}. Renew early to retain your seat before buffer days end.`
   - *Hindi (`hi`):* `नमस्ते {{1}}, आपकी सीट {{2}} ({{3}}) की सदस्यता {{4}} को समाप्त हो रही है। अपनी सीट सुरक्षित रखने के लिए समय पर रिन्यू कराएँ।`
4. Configure Meta App Webhook Callback URL:
   - Callback URL: `https://app.libmanager.in/api/v1/webhooks/whatsapp`
   - Verify Token: exact value of `WHATSAPP_WEBHOOK_VERIFY_TOKEN`
   - Subscribe field: **`messages`** (verifies `X-Hub-Signature-256` against `WHATSAPP_APP_SECRET`).

---

## 6. MSG91 DLT SMS OTP Setup (India)

1. Register Header `LIBMGR` and Principal Entity ID on your TRAI DLT portal (Jio/Airtel/Vilpower).
2. Approve transactional OTP DLT template matching 6-digit code variable (`##OTP##`):
   - `Your LibManager verification OTP is ##OTP##. Valid for 5 minutes. Do not share this code with anyone.`
3. Create an AuthKey inside MSG91 Dashboard and populate `MSG91_AUTH_KEY` + `MSG91_TEMPLATE_ID`.

---

## 7. Razorpay Live Subscriptions Webhook

1. In Razorpay Dashboard -> **Settings → Webhooks**, create webhook pointing to:
   `https://app.libmanager.in/api/v1/webhooks/razorpay`
2. Subscribe to events: `payment.captured` and `order.paid`.
3. Copy the signing secret into `RAZORPAY_WEBHOOK_SECRET` (checked with HMAC-SHA256 via `X-Razorpay-Signature`).

---

## 8. Daily PostgreSQL Encrypted Backups & Restore Drill

1. Make `scripts/backup-postgres.sh` executable and configure daily cron (`02:30 IST`):
   ```bash
   chmod +x /opt/libmanager/scripts/backup-postgres.sh
   crontab -e
   # Add:
   30 2 * * * BACKUP_GPG_PASSPHRASE='...' S3_ENDPOINT='https://...' S3_BUCKET='libmanager-backups' AWS_ACCESS_KEY_ID='...' AWS_SECRET_ACCESS_KEY='...' /opt/libmanager/scripts/backup-postgres.sh >> /var/log/libmanager-backup.log 2>&1
   ```
   For deployments without the default container name, configure `COMPOSE_FILE=/opt/libmanager/docker-compose.prod.yml` and, if needed, `PG_SERVICE=postgres` in the cron environment.
2. **Manual Restore Drill (Staging Test):**
   ```bash
   aws s3 cp s3://libmanager-backups/backups/postgres/YYYY/MM/libmanager_TIMESTAMP.dump.gpg - --endpoint-url "$S3_ENDPOINT" \
     | gpg --batch --yes --decrypt --passphrase-file /path/to/passphrase \
     | docker exec -i libmanager-postgres pg_restore -U libmanager -d libmanager_restore --clean --if-exists
   ```

---

## 9. Initial Boot & Launch Checklist

- [ ] VPS firewall active (`ufw status`: only `22`, `80`, `443` open).
- [ ] `.env` secrets generated uniquely (AES-256 Aadhaar key, 64+ char JWT secret, Redis password).
- [ ] `docker compose -f docker-compose.prod.yml up -d --build` exits healthy (`docker compose ps` all `healthy`).
- [ ] `https://<DOMAIN>/robots.txt`, `/sitemap.xml`, `/privacy-policy`, `/dpa`, and `/login` return HTTP `200` over valid TLS.
- [ ] `/actuator/prometheus` blocked externally (`404` via Caddy) and reachable internally inside `libmanager_internal`.
- [ ] GitHub Actions secrets set: `VPS_HOST`, `VPS_USER`, `VPS_SSH_KEY`.
- [ ] Backup cron verified once manually with `pg_restore --list` verification passing.
