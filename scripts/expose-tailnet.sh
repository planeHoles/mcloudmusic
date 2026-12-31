#!/bin/bash
set -euo pipefail

PORT="${MCLOUD_PORT:-4580}"
SOCKET="${MCLOUD_TAILSCALE_SOCKET:-$HOME/.quark-webdav/tailscale/tailscaled.sock}"
TAILSCALE="${MCLOUD_TAILSCALE_BIN:-/opt/homebrew/opt/tailscale/bin/tailscale}"

if [ ! -x "$TAILSCALE" ]; then
  TAILSCALE="$(command -v tailscale)"
fi

"$TAILSCALE" --socket="$SOCKET" serve --bg --http="$PORT" "http://127.0.0.1:$PORT"
"$TAILSCALE" --socket="$SOCKET" serve status
