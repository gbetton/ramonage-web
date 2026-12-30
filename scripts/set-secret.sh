#!/usr/bin/env bash
# Changes one value in the secrets of an instance, and destroys the versions that held the previous one. The value is
# asked for without being shown, or read from the standard input. See docs/DEPLOYMENT.md, "Later".
#
# Usage: scripts/set-secret.sh <project> <name>
#   scripts/set-secret.sh ramonage-betton-test datasource-password
set -euo pipefail
source "$(dirname "$0")/instance-secrets.sh"

if [[ $# -ne 2 ]] || ! secrets_of "$2" >/dev/null; then
  echo "Usage: $0 <project> <name>, the name being one of:" >&2
  printf '  %s\n' $SECRET_VALUES >&2
  exit 2
fi
project=$1

if [[ -t 0 ]]; then
  read -rsp "$2: " value
  echo
else
  value=$(cat)
fi
set_value "$2" "$value"
