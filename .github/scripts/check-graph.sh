#!/usr/bin/env bash
# Prints the dependency graph a PR's run saved, ready to submit, if it is that PR's: its head commit, its merge ref
# and the run and job that built it. GitHub files a graph under what the file itself names, so anything else fails.
# Usage: check-graph.sh <graph.json>, with GH_TOKEN, HEAD_SHA, RUN_ID and CORRELATOR.
set -euo pipefail

fail() {
  echo "::error::$1" >&2 # stdout is the graph
  exit 1
}

# Written again by jq, so what is submitted is what was read here, even with a key repeated in the file. The fields
# are the ones gradle/actions submits.
graph=$(jq -cs 'if length == 1 then .[0] else error("not one document") end
  | {version, job, sha, ref, detector, metadata, manifests, scanned} | with_entries(select(.value != null))' "$1") ||
  fail "The PR's dependency graph is not a JSON object"

ref=$(jq -r .ref <<< "$graph")
[[ $ref =~ ^refs/pull/([0-9]+)/merge$ ]] || fail "The dependency graph's ref is not a PR's"
number=${BASH_REMATCH[1]}
# A PR from a fork is missing from the workflow_run event, so its number comes from the file and is checked here.
head=$(gh api "repos/$GITHUB_REPOSITORY/pulls/$number" --jq .head.sha) || fail "PR #$number could not be read"
[ "$head" = "$HEAD_SHA" ] ||
  fail "The dependency graph is for PR #$number, whose head is $head, not $HEAD_SHA. After a newer push, that commit has its own run"

jq -e --arg sha "$HEAD_SHA" --arg ref "$ref" --arg run "$RUN_ID" --arg correlator "$CORRELATOR" \
  '.sha == $sha and .ref == $ref and .job.id == $run and .job.correlator == $correlator' <<< "$graph" > /dev/null ||
  fail "The dependency graph is not of commit $HEAD_SHA, run $RUN_ID and job $CORRELATOR: $(jq -c '{sha, ref, job}' <<< "$graph")"

printf '%s\n' "$graph"
