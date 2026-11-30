#!/usr/bin/env bash
set -euo pipefail

# =======================================================
# Koperasi PK Batam — Automated Database Backup Script
# Mendukung SQLite (dev/staging) dan MySQL (production)
# =======================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$PROJECT_ROOT/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
DB_DRIVER="${DB_DRIVER:-sqlite}"
SQLITE_PATH="${SQLITE_PATH:-$PROJECT_ROOT/backend-laravel/database/database.sqlite}"
TIMESTAMP="$(date '+%Y%m%d_%H%M%S')"

mkdir -p "$BACKUP_DIR"

echo "[backup_db] Mulai backup (driver=$DB_DRIVER, retention=${RETENTION_DAYS}d)..."

if [[ "$DB_DRIVER" == "sqlite" ]]; then
    if [[ ! -f "$SQLITE_PATH" ]]; then
        echo "[backup_db] ERROR: File SQLite tidak ditemukan: $SQLITE_PATH" >&2
        exit 1
    fi
    OUT_FILE="$BACKUP_DIR/koperasi_sqlite_${TIMESTAMP}.sqlite.gz"
    if command -v sqlite3 >/dev/null 2>&1; then
        TMP_COPY="$BACKUP_DIR/.tmp_${TIMESTAMP}.sqlite"
        sqlite3 "$SQLITE_PATH" ".backup '$TMP_COPY'"
        gzip -c "$TMP_COPY" > "$OUT_FILE"
        rm -f "$TMP_COPY"
    else
        gzip -c "$SQLITE_PATH" > "$OUT_FILE"
    fi
    echo "[backup_db] ✅ SQLite backup tersimpan: $OUT_FILE"
elif [[ "$DB_DRIVER" == "mysql" ]]; then
    DB_HOST="${DB_HOST:-127.0.0.1}"
    DB_PORT="${DB_PORT:-3306}"
    DB_NAME="${DB_NAME:?DB_NAME wajib diset untuk mode mysql}"
    DB_USER="${DB_USER:?DB_USER wajib diset untuk mode mysql}"
    DB_PASS="${DB_PASS:-}"
    OUT_FILE="$BACKUP_DIR/koperasi_mysql_${TIMESTAMP}.sql.gz"
    mysqldump --single-transaction --routines --triggers \
        -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" ${DB_PASS:+-p"$DB_PASS"} "$DB_NAME" \
        | gzip -c > "$OUT_FILE"
    echo "[backup_db] ✅ MySQL backup tersimpan: $OUT_FILE"
else
    echo "[backup_db] ERROR: DB_DRIVER tidak dikenal: $DB_DRIVER" >&2
    exit 1
fi

# Hapus backup lama melebihi RETENTION_DAYS
find "$BACKUP_DIR" -type f -name "koperasi_*.gz" -mtime +"$RETENTION_DAYS" -delete
echo "[backup_db] Selesai."
