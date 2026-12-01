#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
task_classes="$(mktemp -d "${TMPDIR:-/tmp}/reality-pending-checks.XXXXXX")"
trap 'rm -rf "$task_classes"' EXIT
mapfile -t task_sources < <(find core/src/main/java core/src/test/java -name '*.java' -print | sort)
javac --release 21 -Xlint:all -Werror -d "$task_classes" "${task_sources[@]}" \
  fabric1211/src/main/java/dev/realitypending/fabric1211/sodium0613/QuadMetadata.java \
  fabric1211/src/main/java/dev/realitypending/fabric1211/sodium0613/BackendProfile.java \
  fabric1211/src/test/java/dev/realitypending/fabric1211/sodium0613/AdapterChecks.java
java -ea -cp "$task_classes" dev.realitypending.core.CoreChecks
java -ea -cp "$task_classes" dev.realitypending.fabric1211.sodium0613.AdapterChecks
