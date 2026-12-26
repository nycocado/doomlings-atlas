#!/usr/bin/env bash
# Fails if the newest version of CHANGELOG.md has no tag: its release PR was merged and is still being tagged, or
# never was. Names the release-pr.yml run that tags it, the one of the commit that brought the version to main.
# Needs the full history with its tags, and GH_TOKEN.
set -euo pipefail

version=$(sed -nE '/^## [0-9]+\.[0-9]+\.[0-9]+ /{s/^## ([^ ]+) .*/\1/p;q}' CHANGELOG.md)
if [ -z "$version" ]; then
  echo "::error::CHANGELOG.md has no version"
  exit 1
fi
if git rev-parse -q --verify "refs/tags/v$version" > /dev/null; then exit 0; fi

commit=$(git log -1 --format=%H -S"## $version (" -- CHANGELOG.md)
run=$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/release-pr.yml/runs?head_sha=$commit&event=push" \
  --jq '.workflow_runs[0].id // empty') || run=
# Not only its failed jobs: the one that looks for the release PR may have passed without finding it.
echo "::error::v$version has no tag, though $commit brought it to CHANGELOG.md. If that commit's Release PR run is over, rerun all its jobs to tag it: gh run rerun ${run:-<run-id>}. Once the tag exists, any other run that failed here can be rerun too (docs/development.md#releases)."
exit 1
