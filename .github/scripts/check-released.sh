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
run=${run:-<run-id>}
# That run's failed jobs come first, even with the tag there: it may have made the tag and not started release.yml.
# It needs all its jobs when the one that looks for the release PR passed without finding it. This run needs only
# the failed ones: with the tag there, looking for the release PR again could start release.yml twice.
echo "::error::v$version has no tag, though $commit brought it to CHANGELOG.md. Wait for that commit's Release PR run to end. If it ended red, rerun its failed jobs first, even if the tag exists: gh run rerun $run --failed. If the tag is still missing, rerun all its jobs: gh run rerun $run. If that can't tag it, push the tag by hand: git fetch origin && git push origin $commit:refs/tags/v$version. Once the tag exists, rerun what failed here: gh run rerun $GITHUB_RUN_ID --failed (docs/development.md#releases)."
exit 1
