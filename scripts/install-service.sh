#!/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEPLOY_DIR="${MCLOUD_DEPLOY_DIR:-$HOME/.mcloudmusic}"
LABEL="${MCLOUD_SERVICE_LABEL:-com.mcloudmusic.service}"
NODE_BIN="${MCLOUD_NODE_BIN:-$(command -v node)}"
SOURCE="$ROOT/deploy/com.mcloudmusic.plist.template"
TARGET="$HOME/Library/LaunchAgents/$LABEL.plist"
DOMAIN="gui/$(id -u)"

mkdir -p "$DEPLOY_DIR/logs" "$HOME/Library/LaunchAgents"
if [ ! -f "$ROOT/dist-server/index.mjs" ]; then
  echo "dist-server/index.mjs is missing. Run 'pnpm build' in $ROOT first." >&2
  exit 1
fi
rm -rf "$DEPLOY_DIR/dist" "$DEPLOY_DIR/dist-server"
cp -R "$ROOT/dist" "$DEPLOY_DIR/dist"
cp -R "$ROOT/dist-server" "$DEPLOY_DIR/dist-server"
launchctl bootout "$DOMAIN/$LABEL" 2>/dev/null || true
python3 - "$SOURCE" "$TARGET" "$LABEL" "$NODE_BIN" "$DEPLOY_DIR" <<'PY'
import html
import pathlib
import sys

source, target, label, node_bin, deploy_dir = sys.argv[1:]
text = pathlib.Path(source).read_text()
for placeholder, value in {
    "__LABEL__": label,
    "__NODE_BIN__": node_bin,
    "__DEPLOY_DIR__": deploy_dir,
}.items():
    text = text.replace(placeholder, html.escape(value, quote=True))
pathlib.Path(target).write_text(text)
PY
chmod 644 "$TARGET"
launchctl bootstrap "$DOMAIN" "$TARGET"
launchctl enable "$DOMAIN/$LABEL"

for _ in 1 2 3 4 5 6 7 8 9 10; do
  if curl -fsS -m 1 http://127.0.0.1:4580/api/health >/dev/null 2>&1; then
    echo "mcloudmusic service is running at http://127.0.0.1:4580"
    exit 0
  fi
  sleep 0.5
done

echo "Service installed, but health check did not pass. See $DEPLOY_DIR/logs/." >&2
exit 1
