#!/bin/sh
# Headless Blender (Flatpak) with an isolated user profile, so add-ons installed here never touch the user's own Blender.
T=$(cd "$(dirname "$0")/.." && pwd)
exec flatpak run --filesystem="$T" --filesystem="$(cd "$T/../../assets" && pwd)":ro --env=BLENDER_USER_RESOURCES="$T/blender_user" org.blender.Blender -b "$@"
