#!/bin/bash
# CORE-25: lint the CI itself (local CI runs this; needs actionlint + shellcheck, `local-ci.sh setup` installs them):
# actionlint on every workflow (it shellchecks their run: blocks too), shellcheck on .github/**/*.sh, and the
# pytest rehearsal of the real-phone/secrets scripts against the fake BrowserStack (.github/tests).
set -euo pipefail
cd "$(dirname "$0")/.."
actionlint
find .github -name '*.sh' -print0 | xargs -0 shellcheck -S warning
python3 .github/e2e/shard.py --self-test
python3 -m pytest -q .github/tests
echo "CI lint green"
