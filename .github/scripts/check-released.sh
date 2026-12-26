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
# That run needs all its jobs: the one that looks for the release PR may have passed without finding it. This one
# needs only the failed: with the tag there, looking for the release PR again could start release.yml twice.
echo "::error::v$version has no tag, though $commit brought it to CHANGELOG.md. Wait for that commit's Release PR run to end. If the tag exists then, rerun only what failed here: gh run rerun $GITHUB_RUN_ID --failed. If it is still missing, rerun all jobs of that run: gh run rerun ${run:-<run-id>}. If that can't tag it, push the tag by hand: git push origin $commit:refs/tags/v$version (docs/development.md#releases)."
exit 1
