#!/bin/bash
set -euo pipefail

LABEL="${MCLOUD_SERVICE_LABEL:-com.mcloudmusic.service}"
DOMAIN="gui/$(id -u)"
TARGET="$HOME/Library/LaunchAgents/$LABEL.plist"

launchctl bootout "$DOMAIN/$LABEL" 2>/dev/null || true
rm -f "$TARGET"
echo "mcloudmusic LaunchAgent removed. Project files, $HOME/.mcloudmusic and local favorites are untouched."
