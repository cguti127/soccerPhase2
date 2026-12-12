#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bash build.sh
java -cp 'build:lib/*' DatabaseTests "${1:-db.properties}" "${2:-}"
