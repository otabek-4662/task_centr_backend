#!/usr/bin/env bash
# Rehearse old code against the candidate schema in an ISOLATED local database.
# Start a fresh, disposable PostgreSQL instance on 127.0.0.1:55433/postgres
# with role agent, trust on loopback only. Never point this at any real data.
set -euo pipefail
if [[ "${LOCAL_CHAT_ROLLBACK:-}" != "true" ]]; then
  echo "Set LOCAL_CHAT_ROLLBACK=true only after starting a fresh disposable localhost PG instance." >&2
  exit 2
fi
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
baseline=e609433b11903cb8623f1e7a2423d93e412c635c
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
git -C "$root" archive "$baseline" | tar -xf - -C "$tmp"
cp "$root/scripts/rollback-fixtures/ChatCandidateRollbackRehearsalTest.java" "$tmp/src/test/java/com/taskcenter/integration/"
cd "$tmp"
bash mvnw -B -Dtest=ChatCandidateRollbackRehearsalTest "-Dchat.candidate.migrations=$root/src/main/resources/db/migration" "$@" test
