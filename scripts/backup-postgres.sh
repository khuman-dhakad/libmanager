#!/usr/bin/env bash
# ==============================================================================
# Daily Encrypted PostgreSQL 16 Backup + R2/S3 Upload + 30-Day Rotation + Verify
# Required Env Vars:
#   BACKUP_GPG_PASSPHRASE (or GPG_RECIPIENT)
#   S3_ENDPOINT, S3_BUCKET, AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY
# Optional:
#   COMPOSE_FILE=/opt/libmanager/docker-compose.prod.yml
#   PG_SERVICE=postgres (used with COMPOSE_FILE)
#   PG_CONTAINER=libmanager-postgres (used without COMPOSE_FILE)
#   DB_USER=libmanager DB_NAME=libmanager RETENTION_DAYS=30
# ==============================================================================
set -euo pipefail

TZ="Asia/Kolkata"
export TZ

PG_CONTAINER="${PG_CONTAINER:-libmanager-postgres}"
PG_SERVICE="${PG_SERVICE:-postgres}"
COMPOSE_FILE="${COMPOSE_FILE:-}"
DB_USER="${DB_USER:-libmanager}"
DB_NAME="${DB_NAME:-libmanager}"
S3_BUCKET="${S3_BUCKET:?S3_BUCKET is required}"
S3_ENDPOINT="${S3_ENDPOINT:?S3_ENDPOINT is required}"
AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-${S3_ACCESS_KEY_ID:-}}"
AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-${S3_SECRET_ACCESS_KEY:-}}"
export AWS_ACCESS_KEY_ID AWS_SECRET_ACCESS_KEY
RETENTION_DAYS="${RETENTION_DAYS:-30}"
LOCAL_WORK_DIR="${LOCAL_WORK_DIR:-/tmp/libmanager-pg-backups}"

if ! [[ "${RETENTION_DAYS}" =~ ^[1-9][0-9]*$ ]]; then
  echo "ERROR: RETENTION_DAYS must be a positive integer" >&2
  exit 2
fi
if ! [[ "${DB_NAME}" =~ ^[A-Za-z0-9_-]+$ ]]; then
  echo "ERROR: DB_NAME must contain only letters, digits, underscores, or hyphens" >&2
  exit 2
fi
if ! [[ "${DB_USER}" =~ ^[A-Za-z0-9_-]+$ ]]; then
  echo "ERROR: DB_USER must contain only letters, digits, underscores, or hyphens" >&2
  exit 2
fi

RUN_DATE="$(date +%Y-%m-%d_%H%M%S)"
TIMESTAMP="${RUN_DATE}_$$"
YEAR_MONTH="${RUN_DATE:0:4}/${RUN_DATE:5:2}"

mkdir -p "${LOCAL_WORK_DIR}"
chmod 700 "${LOCAL_WORK_DIR}"

RAW_DUMP="${LOCAL_WORK_DIR}/${DB_NAME}_${TIMESTAMP}.dump"
ENC_DUMP="${RAW_DUMP}.gpg"
VERIFY_FILE="${LOCAL_WORK_DIR}/verify_${TIMESTAMP}.dump"
S3_PREFIX="backups/postgres"
S3_KEY="${S3_PREFIX}/${YEAR_MONTH}/${DB_NAME}_${TIMESTAMP}.dump.gpg"

cleanup() {
  rm -f "${RAW_DUMP}" "${ENC_DUMP}" "${VERIFY_FILE}"
}
trap cleanup EXIT

if [ -n "${COMPOSE_FILE}" ]; then
  PG_EXEC=(docker compose -f "${COMPOSE_FILE}" exec -T)
  PG_EXEC_STDIN=(docker compose -f "${COMPOSE_FILE}" exec -T)
  PG_TARGET="${PG_SERVICE}"
else
  PG_EXEC=(docker exec)
  PG_EXEC_STDIN=(docker exec -i)
  PG_TARGET="${PG_CONTAINER}"
fi

echo "[1/5] Streaming compressed pg_dump (${DB_NAME}) from ${PG_TARGET}..."
"${PG_EXEC[@]}" "${PG_TARGET}" pg_dump \
  -U "${DB_USER}" \
  -d "${DB_NAME}" \
  --format=custom \
  --compress=9 \
  --no-owner \
  --no-privileges > "${RAW_DUMP}"

if [ ! -s "${RAW_DUMP}" ]; then
  echo "ERROR: Dump file is empty" >&2
  exit 1
fi

echo "[2/5] Encrypting dump with AES-256 GPG..."
if [ -n "${GPG_RECIPIENT:-}" ]; then
  gpg --batch --yes --trust-model always \
    --pinentry-mode loopback \
    --recipient "${GPG_RECIPIENT}" \
    --encrypt --cipher-algo AES256 \
    --output "${ENC_DUMP}" "${RAW_DUMP}"
elif [ -n "${BACKUP_GPG_PASSPHRASE:-}" ]; then
  gpg --batch --yes --symmetric \
    --pinentry-mode loopback \
    --cipher-algo AES256 \
    --passphrase-file <(printf '%s' "${BACKUP_GPG_PASSPHRASE}") \
    --output "${ENC_DUMP}" "${RAW_DUMP}"
else
  echo "ERROR: Set either GPG_RECIPIENT or BACKUP_GPG_PASSPHRASE" >&2
  exit 1
fi

echo "[3/5] Uploading encrypted backup to s3://${S3_BUCKET}/${S3_KEY}..."
aws s3 cp "${ENC_DUMP}" "s3://${S3_BUCKET}/${S3_KEY}" \
  --endpoint-url "${S3_ENDPOINT}" \
  --only-show-errors

echo "[4/5] Verifying remote artifact decryptability & pg_restore catalog integrity..."
if [ -n "${GPG_RECIPIENT:-}" ]; then
  if [ -n "${BACKUP_GPG_PASSPHRASE:-}" ]; then
    aws s3 cp "s3://${S3_BUCKET}/${S3_KEY}" - --endpoint-url "${S3_ENDPOINT}" \
      | gpg --batch --yes --decrypt \
          --pinentry-mode loopback \
          --passphrase-file <(printf '%s' "${BACKUP_GPG_PASSPHRASE}") > "${VERIFY_FILE}"
  else
    aws s3 cp "s3://${S3_BUCKET}/${S3_KEY}" - --endpoint-url "${S3_ENDPOINT}" \
      | gpg --batch --yes --decrypt \
          --pinentry-mode loopback > "${VERIFY_FILE}"
  fi
else
  aws s3 cp "s3://${S3_BUCKET}/${S3_KEY}" - --endpoint-url "${S3_ENDPOINT}" \
    | gpg --batch --yes --decrypt \
        --pinentry-mode loopback \
        --passphrase-file <(printf '%s' "${BACKUP_GPG_PASSPHRASE}") > "${VERIFY_FILE}"
fi
if [ ! -s "${VERIFY_FILE}" ]; then
  echo "ERROR: Verified backup decrypted to an empty dump" >&2
  exit 1
fi

# Verify custom archive table of contents using pg_restore inside postgres container
TOC="$("${PG_EXEC_STDIN[@]}" "${PG_TARGET}" pg_restore --list < "${VERIFY_FILE}")"
TOC_COUNT="$(printf '%s\n' "${TOC}" | awk 'NF { count++ } END { print count + 0 }')"
if [ "${TOC_COUNT}" -eq 0 ]; then
  echo "ERROR: Verified backup has an empty pg_restore table of contents" >&2
  exit 1
fi
echo "Verified encrypted remote archive contains ${TOC_COUNT} pg_restore TOC lines."

echo "[5/5] Rotating S3/R2 backups older than ${RETENTION_DAYS} days..."
CUTOFF_DATE="$(TZ=UTC date -d "${RETENTION_DAYS} days ago" +%Y-%m-%dT%H:%M:%SZ 2>/dev/null || TZ=UTC date -v-"${RETENTION_DAYS}"d +%Y-%m-%dT%H:%M:%SZ)"
BACKUP_KEY_REGEX="^${S3_PREFIX}/[0-9]{4}/[0-9]{2}/${DB_NAME}_[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{6}_[0-9]+[.]dump[.]gpg$"
aws s3api list-objects-v2 \
  --bucket "${S3_BUCKET}" \
  --prefix "${S3_PREFIX}/" \
  --page-size 1000 \
  --endpoint-url "${S3_ENDPOINT}" \
  --query "Contents[?LastModified<=\`${CUTOFF_DATE}\`].[Key]" \
  --output text \
| while read -r OLD_KEY; do
    if [[ "${OLD_KEY}" =~ ${BACKUP_KEY_REGEX} ]]; then
      echo "Deleting expired backup: s3://${S3_BUCKET}/${OLD_KEY}"
      aws s3 rm "s3://${S3_BUCKET}/${OLD_KEY}" --endpoint-url "${S3_ENDPOINT}" --only-show-errors
    fi
  done

echo "Backup completed cleanly: ${S3_KEY}"
