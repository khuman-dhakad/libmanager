#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT="${SCRIPT_DIR}/backup-postgres.sh"
TEST_DIR="$(mktemp -d)"
trap 'rm -rf "${TEST_DIR}"' EXIT
MOCK_LOG="${TEST_DIR}/mock.log"
export MOCK_LOG

date() {
  printf 'TZ=%s args=%s\n' "${TZ:-}" "$*" >> "${MOCK_LOG}"
  case "$*" in
    "+%Y-%m-%d_%H%M%S") printf '2026-01-31_235959\n' ;;
    *"days ago"*) printf '2026-01-01T00:00:00Z\n' ;;
    *) return 1 ;;
  esac
}

docker() {
  printf '%s\n' "$*" >> "${MOCK_LOG}"
  case "$*" in
    *" pg_dump "*) printf 'dump data\n' ;;
    *" pg_restore --list"*)
      if [ "${MOCK_EMPTY_TOC:-}" = "yes" ]; then
        printf '  \n'
      else
        printf 'toc entry\n'
      fi
      ;;
  esac
}

gpg() {
  printf 'gpg %s\n' "$*" >> "${MOCK_LOG}"
  local output=""
  local previous=""
  if [[ " $* " != *" --pinentry-mode loopback "* ]]; then
    echo "GPG passphrase operation must use loopback pinentry" >&2
    return 1
  fi
  for arg in "$@"; do
    if [ "${previous}" = "--output" ]; then
      output="${arg}"
      break
    fi
    previous="${arg}"
  done
  if [[ " $* " == *" --encrypt "* ]]; then
    printf 'encrypted data\n' > "${output}"
  elif [ "${MOCK_EMPTY_VERIFY:-}" = "yes" ]; then
    return 0
  else
    cat
  fi
}

aws() {
  printf '%s\n' "$*|AWS_ACCESS_KEY_ID=${AWS_ACCESS_KEY_ID:-}|AWS_SECRET_ACCESS_KEY=${AWS_SECRET_ACCESS_KEY:-}" >> "${MOCK_LOG}"
  case "$*" in
    "s3 cp s3://"*" - "*) printf 'encrypted data\n' ;;
    "s3api list-objects-v2 "*)
      if [ -n "${MOCK_OLD_KEYS:-}" ]; then
        printf '%s\n' "${MOCK_OLD_KEYS}"
      else
        printf 'None\n'
      fi
      ;;
  esac
}

export -f date docker gpg aws
export PATH="${TEST_DIR}:${PATH}"

run_backup() {
  env \
    MOCK_LOG="${MOCK_LOG}" \
    LOCAL_WORK_DIR="${TEST_DIR}/work" \
    S3_BUCKET="test-bucket" \
    S3_ENDPOINT="https://storage.example.test" \
    BACKUP_GPG_PASSPHRASE="test-passphrase" \
    "$@" \
    bash "${SCRIPT}"
}

if run_backup RETENTION_DAYS=0 >"${TEST_DIR}/invalid.out" 2>&1; then
  echo "Expected RETENTION_DAYS=0 to fail" >&2
  exit 1
fi
if [ -s "${MOCK_LOG}" ]; then
  echo "Invalid retention unexpectedly ran backup commands" >&2
  exit 1
fi
if run_backup DB_NAME="bad/name" >"${TEST_DIR}/invalid-db.out" 2>&1; then
  echo "Expected unsafe DB_NAME to fail" >&2
  exit 1
fi
grep -q "DB_NAME must contain only" "${TEST_DIR}/invalid-db.out"
if run_backup MOCK_EMPTY_VERIFY=yes >"${TEST_DIR}/empty.out" 2>&1; then
  echo "Expected empty verified dump to fail" >&2
  exit 1
fi
grep -q "decrypted to an empty dump" "${TEST_DIR}/empty.out"
if run_backup MOCK_EMPTY_TOC=yes >"${TEST_DIR}/empty-toc.out" 2>&1; then
  echo "Expected empty pg_restore catalog to fail" >&2
  exit 1
fi
grep -q "empty pg_restore table of contents" "${TEST_DIR}/empty-toc.out"

run_backup \
  COMPOSE_FILE="${TEST_DIR}/compose.yml" \
  PG_SERVICE="database" \
  S3_ACCESS_KEY_ID="fallback-access" \
  S3_SECRET_ACCESS_KEY="fallback-secret" > "${TEST_DIR}/first.out"
run_backup \
  COMPOSE_FILE="${TEST_DIR}/compose.yml" \
  PG_SERVICE="database" > "${TEST_DIR}/second.out"
run_backup \
  MOCK_OLD_KEYS="$(printf '%s\n' \
    'backups/postgres/2025/12/libmanager_2025-12-01_120000_123.dump.gpg' \
    'backups/postgres/2025/12/otherdb_2025-12-01_120000_123.dump.gpg' \
    'backups/postgres/2025/12/libmanager_archive_2025-12-01_120000_123.dump.gpg' \
    'backups/postgres/2025/12/libmanager_2025-12-01_120000_123.dump')"
  > "${TEST_DIR}/retention.out"

grep -q "compose -f ${TEST_DIR}/compose.yml exec -T database pg_dump" "${MOCK_LOG}"
grep -q "compose -f ${TEST_DIR}/compose.yml exec -T database pg_restore --list" "${MOCK_LOG}"
grep -q "AWS_ACCESS_KEY_ID=fallback-access|AWS_SECRET_ACCESS_KEY=fallback-secret" "${MOCK_LOG}"
grep -q "TZ=UTC args=-d 30 days ago" "${MOCK_LOG}"
grep -q "s3api list-objects-v2 .*--page-size 1000" "${MOCK_LOG}"
grep -q "contains 1 pg_restore TOC lines" "${TEST_DIR}/first.out"
if [ "$(grep -c '^s3 rm ' "${MOCK_LOG}")" -ne 1 ] ||
  ! grep -Fq "s3 rm s3://test-bucket/backups/postgres/2025/12/libmanager_2025-12-01_120000_123.dump.gpg" "${MOCK_LOG}"; then
  echo "Retention deleted keys outside this database's backup naming pattern" >&2
  exit 1
fi

FIRST_KEY="$(grep 's3 cp ' "${MOCK_LOG}" | sed -n '1p')"
SECOND_KEY="$(grep 's3 cp ' "${MOCK_LOG}" | sed -n '3p')"
case "${FIRST_KEY}" in
  *"backups/postgres/2026/01/"*) ;;
  *)
    echo "Backup key month did not match the captured run date: ${FIRST_KEY}" >&2
    exit 1
    ;;
esac
if [ "${FIRST_KEY}" = "${SECOND_KEY}" ]; then
  echo "Backups started in the same second reused an S3 key" >&2
  exit 1
fi

run_backup PG_CONTAINER="custom-postgres" > "${TEST_DIR}/direct.out"
grep -q "exec custom-postgres pg_dump" "${MOCK_LOG}"
grep -q "exec -i custom-postgres pg_restore --list" "${MOCK_LOG}"

run_backup GPG_RECIPIENT="backup@example.test" > "${TEST_DIR}/recipient.out"
grep -q -- "--recipient backup@example.test --encrypt" "${MOCK_LOG}"

echo "Backup script regression tests passed."
