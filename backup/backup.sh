#!/usr/bin/env bash
# Backs up a PostgreSQL database: exports it with pg_dump, encrypts the export with a public key, uploads it with
# rclone, then deletes the old backups. Stops at the first failure, so nothing is deleted unless the new backup is
# uploaded. The restore steps are in docs/DEPLOYMENT.md.
#
# Read from the environment:
#   DATABASE_URL        postgresql://<host>/<database>?sslmode=require, or the same as a JDBC URL, without the password
#   DATABASE_USERNAME, DATABASE_PASSWORD
#   BACKUP_INSTANCE     name of the instance, in the name of the files: test or production
#   BACKUP_PUBLIC_KEY   age public key (age1...); the private key is needed only to restore
#   BACKUP_DESTINATION  folder of the backups, as an rclone path: drive:<folder>, or a local folder
#   BACKUP_KEEP_DAYS    age from which a backup is deleted, 30 days by default
#   RCLONE_CONFIG_DRIVE_...  the "drive" remote of rclone, when the destination uses it
set -euo pipefail

: "${DATABASE_URL:?}" "${DATABASE_USERNAME:?}" "${DATABASE_PASSWORD:?}"
: "${BACKUP_INSTANCE:?}" "${BACKUP_PUBLIC_KEY:?}" "${BACKUP_DESTINATION:?}"
keep_days=${BACKUP_KEEP_DAYS:-30}
# Both end up in the choice of the files to delete.
if [[ ! $BACKUP_INSTANCE =~ ^[a-z]+$ || ! $keep_days =~ ^[1-9][0-9]*$ ]]; then
  echo "BACKUP_INSTANCE must be lowercase letters, and BACKUP_KEEP_DAYS a number of days." >&2
  exit 2
fi

umask 077
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# rclone writes the access token it renews to its configuration file.
export RCLONE_CONFIG="$work/rclone.conf"

name="ramonage-$BACKUP_INSTANCE-$(date -u +%Y-%m-%dT%H-%M-%SZ).dump.age"

echo "Exporting the database"
PGUSER=$DATABASE_USERNAME PGPASSWORD=$DATABASE_PASSWORD \
  pg_dump --format custom --file "$work/dump" --dbname "${DATABASE_URL#jdbc:}"
# A readable export with data: an empty database is not worth a backup, and hides a mistake in the settings.
pg_restore --list "$work/dump" >"$work/contents"
if ! grep -q ' TABLE DATA ' "$work/contents"; then
  echo "The export holds no table." >&2
  exit 1
fi

echo "Encrypting the export"
age --encrypt --recipient "$BACKUP_PUBLIC_KEY" --output "$work/$name" "$work/dump"

# rclone compares the checksum of the uploaded file with the local one, and fails if they differ.
echo "Uploading $name ($(wc -c <"$work/$name") bytes)"
rclone copyto "$work/$name" "$BACKUP_DESTINATION/$name"

# Only the files named by this script, for this instance; for good, rather than kept in the trash of Drive.
echo "Deleting the backups older than $keep_days days"
rclone delete "$BACKUP_DESTINATION" --max-depth 1 --include "/ramonage-$BACKUP_INSTANCE-*Z.dump.age" \
  --min-age "${keep_days}d" --drive-use-trash=false

echo "Backup done"
