#!/usr/bin/env bash
# =============================================================================
# run-tests.sh — check the library without a Jenkins server.
#
#   1. compile every src/ class and every vars/ step (catches syntax errors)
#   2. run the unit tests in test/LibraryLogicTest.groovy
#   3. syntax-check the deploy shell scripts
#
# Only Docker is needed (Groovy runs in the official groovy image).
#   ./test/run-tests.sh
# =============================================================================
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GROOVY_IMAGE="groovy:4.0-jdk17"

echo "==> 1/3 compiling src/ and vars/"
docker run --rm --entrypoint bash -v "$ROOT:/library:ro" -w /tmp "$GROOVY_IMAGE" -c '
  set -e
  mkdir -p /tmp/out
  groovyc -d /tmp/out $(find /library/test/stubs /library/src -name "*.groovy")
  # vars/ files are scripts; compile each one on its own against src/
  for f in /library/vars/*.groovy; do
    groovyc -cp /tmp/out -d /tmp/out/vars "$f"
  done
  echo "compiled OK"
'

echo "==> 2/3 unit tests"
docker run --rm --entrypoint bash -v "$ROOT:/library:ro" -w /tmp "$GROOVY_IMAGE" -c '
  set -e
  mkdir -p /tmp/out
  groovyc -d /tmp/out $(find /library/test/stubs /library/src -name "*.groovy")
  groovy -cp /tmp/out -Dlib.root=/library /library/test/LibraryLogicTest.groovy
'

echo "==> 3/3 shell scripts"
for f in "$ROOT"/resources/deploy/*.sh "$ROOT"/test/*.sh; do
  bash -n "$f" && echo "syntax OK: ${f#$ROOT/}"
done
