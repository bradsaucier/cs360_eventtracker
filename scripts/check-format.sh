#!/usr/bin/env bash
set -euo pipefail

if ! command -v git >/dev/null 2>&1; then
  echo "git is required for format checks" >&2
  exit 1
fi

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
if ! prefix=$(git rev-parse --show-prefix 2>/dev/null) || [ -n "$prefix" ]; then
  echo "format check requires EventTracker to be checked out as a Git repository" >&2
  exit 1
fi

status=0

while IFS= read -r -d '' file; do
  case "$file" in
    *.jar|*.png|*.webp|*.keystore|*.jks)
      continue
      ;;
  esac

  if grep -nI '[[:blank:]]$' "$file" >/tmp/eventtracker-format-hit 2>/dev/null; then
    echo "Trailing whitespace found in $file"
    cat /tmp/eventtracker-format-hit
    status=1
  fi

  if [ -s "$file" ]; then
    last_char="$(tail -c 1 "$file" || true)"
    if [ -n "$last_char" ]; then
      echo "Missing final newline in $file"
      status=1
    fi
  fi
done < <(git ls-files -z)

rm -f /tmp/eventtracker-format-hit
exit "$status"
