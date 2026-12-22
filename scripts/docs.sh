#!/usr/bin/env bash
# Builds or serves the documentation site with Zensical.
#
#   ./scripts/docs.sh build        Build site in site/
#   ./scripts/docs.sh serve        Live preview of the site
#
# Requires Python 3.11+ and `pip install -r docs/requirements.txt`.
set -euo pipefail

cd "$(dirname "$0")/.."

if [ -x ".venv/bin/zensical" ]; then
  ZENSICAL=".venv/bin/zensical"
else
  ZENSICAL="zensical"
fi

case "${1:-build}" in
  build)
    rm -rf site
    "$ZENSICAL" build --strict
    ;;
  serve)
    "$ZENSICAL" serve
    ;;
  *)
    echo "Usage: $0 [build|serve]" >&2
    exit 1
    ;;
esac
