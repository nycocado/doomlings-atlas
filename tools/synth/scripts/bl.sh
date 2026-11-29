#!/bin/sh
# Headless Blender (Flatpak) with an isolated user profile, so add-ons installed here never touch the user's own Blender.
T=$(cd "$(dirname "$0")/.." && pwd)
A=$(cd "$T/../../assets" 2>/dev/null && pwd) || { echo "bl.sh: the repo's assets folder is missing at $T/../../assets" >&2; exit 1; }
exec flatpak run --filesystem="$T" --filesystem="$A":ro --env=BLENDER_USER_RESOURCES="$T/blender_user" org.blender.Blender -b "$@"
