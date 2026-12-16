#!/usr/bin/env bash
# Checks that OpenSpec changes and GitHub issues point at each other (see AGENTS.md).
#
#   check-openspec-issues.sh [--offline] [--base <ref>] [--pr-body <file>] [--repo <owner/repo>]
#
# - Every active change names its issues as "Issue: #<n>[, #<m>]" in the first ten lines of
#   proposal.md. Online, each number must be an issue, not a pull request.
# - With --base and --pr-body: every change archived since <ref> has its issues closed with
#   "Closes/Fixes/Resolves #<n>" in the pull request body. Changes archived earlier are not checked.
set -euo pipefail

offline=false base="" pr_body="" repo="${GITHUB_REPOSITORY:-}"
while [ $# -gt 0 ]; do
  case "$1" in
    --offline) offline=true ;;
    --base) base="$2"; shift ;;
    --pr-body) pr_body="$2"; shift ;;
    --repo) repo="$2"; shift ;;
    -h|--help) sed -n '2,10p' "$0"; exit 0 ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
  shift
done

cd "$(git rev-parse --show-toplevel)"
changes=openspec/changes
if [ -z "$repo" ]; then
  repo=$(git remote get-url origin | sed -E 's#(\.git)?$##; s#.*[:/]([^/]+/[^/]+)$#\1#')
fi

failures=0
fail() { echo "::error::$1"; failures=$((failures + 1)); }

# Prints the issue numbers named in the first ten lines of a proposal, one per line.
issues_of() {
  head -n 10 "$1" | grep -iE '^[[:space:]>*_-]*Issues?:' | head -n 1 \
    | sed -E 's/^[^:]*://' | grep -oE '#[0-9]+' | tr -d '#' || true
}

check_number() {
  local proposal=$1 n=$2 kind
  $offline && return 0
  if ! kind=$(gh api "repos/$repo/issues/$n" --jq 'if .pull_request then "pull request" else "issue" end' 2>/dev/null); then
    fail "$proposal names #$n, which does not exist in $repo."
  elif [ "$kind" != issue ]; then
    fail "$proposal names #$n, which is a pull request, not an issue."
  fi
}

# 1. Active changes name their issues.
for dir in "$changes"/*/; do
  [ -d "$dir" ] || continue
  name=$(basename "$dir")
  [ "$name" = archive ] && continue
  proposal="$dir"proposal.md
  if [ ! -f "$proposal" ]; then
    fail "Change '$name' has no proposal.md."
    continue
  fi
  nums=$(issues_of "$proposal")
  if [ -z "$nums" ]; then
    fail "$proposal names no issue. Add 'Issue: #<n>' within its first ten lines."
    continue
  fi
  for n in $nums; do check_number "$proposal" "$n"; done
done

# 2. A pull request that archives a change closes its issues.
if [ -n "$base" ]; then
  archived=$(git diff --name-only --diff-filter=A "$base"...HEAD -- "$changes/archive/" \
    | grep -E "^$changes/archive/[^/]+/proposal\.md$" || true)
  for proposal in $archived; do
    nums=$(issues_of "$proposal")
    if [ -z "$nums" ]; then
      fail "$proposal is archived in this change but names no issue."
      continue
    fi
    for n in $nums; do
      check_number "$proposal" "$n"
      if [ -n "$pr_body" ] && ! grep -qiE "\b(close[sd]?|fix(e[sd])?|resolve[sd]?):?[[:space:]]+#$n\b" "$pr_body"; then
        fail "$proposal is archived here, but the pull request does not say 'Closes #$n'."
      fi
    done
  done
fi

if [ "$failures" -gt 0 ]; then
  echo "$failures problem(s) found. See AGENTS.md, section 'OpenSpec changes and issues'." >&2
  exit 1
fi
echo "OpenSpec changes and issues are linked."
