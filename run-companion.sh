#!/usr/bin/env bash
set -euo pipefail
echo "Compiling and launching FocusMode Desktop Companion..."
./mvnw -q test-compile
java -cp target/classes com.focusmode.companion.FocusCompanionApp
