#!/usr/bin/env sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
KOTLIN_VERSION=2.5.0
KOTLIN_SHA256=eed3e0c994d7588d27f74e80c5623a97118006d78ed2c5bb756af97903815a27
CACHE_ROOT="${XDG_CACHE_HOME:-$HOME/.cache}/studio-art-history"
KOTLIN_HOME="$CACHE_ROOT/kotlin-$KOTLIN_VERSION"
ARCHIVE="$CACHE_ROOT/kotlin-compiler-$KOTLIN_VERSION.zip"
mkdir -p "$CACHE_ROOT"

command -v curl >/dev/null 2>&1 || { echo "curl is required" >&2; exit 1; }
command -v sha256sum >/dev/null 2>&1 || { echo "sha256sum is required" >&2; exit 1; }
command -v unzip >/dev/null 2>&1 || { echo "unzip is required" >&2; exit 1; }
if [ ! -f "$ARCHIVE" ]; then
  curl --fail --location --retry 2 \
    "https://github.com/JetBrains/kotlin/releases/download/v$KOTLIN_VERSION/kotlin-compiler-$KOTLIN_VERSION.zip" \
    --output "$ARCHIVE"
fi
printf '%s  %s\n' "$KOTLIN_SHA256" "$ARCHIVE" | sha256sum --check -
rm -rf "$KOTLIN_HOME"
mkdir -p "$KOTLIN_HOME"
unzip -q "$ARCHIVE" -d "$KOTLIN_HOME"

KOTLINC="$KOTLIN_HOME/kotlinc/bin/kotlinc"
"$KOTLINC" -version
java -version
javac -version

sh "$ROOT/scripts/test-stage3.sh"
sh "$ROOT/scripts/test-stage4.sh"

OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT/common" "$OUT/chronicle" "$OUT/folio" "$OUT/arbiter" "$OUT/coordinator"

find "$ROOT/modules/common-types/src/main/java" -name '*.java' -print > "$OUT/common.txt"
find "$ROOT/modules/chronicle/src/main/java" -name '*.java' -print > "$OUT/chronicle.txt"
find "$ROOT/modules/folio/src/main/java" -name '*.java' -print > "$OUT/folio.txt"
find "$ROOT/modules/arbiter/src/main/java" -name '*.java' -print > "$OUT/arbiter.txt"

javac --release 17 -d "$OUT/common" @"$OUT/common.txt"
javac --release 17 -cp "$OUT/common" -d "$OUT/chronicle" @"$OUT/chronicle.txt"
javac --release 17 -cp "$OUT/common" -d "$OUT/folio" @"$OUT/folio.txt"
javac --release 17 -cp "$OUT/common:$OUT/chronicle:$OUT/folio" -d "$OUT/arbiter" @"$OUT/arbiter.txt"

find "$ROOT/modules/coordinator/src/main/kotlin" "$ROOT/modules/coordinator/src/test/kotlin" \
  -name '*.kt' -print > "$OUT/kotlin.txt"

"$KOTLINC" -Xjdk-release=17 -jvm-target 17 \
  -classpath "$OUT/common:$OUT/chronicle:$OUT/folio:$OUT/arbiter" \
  -include-runtime -d "$OUT/coordinator-tests.jar" @"$OUT/kotlin.txt"

java -cp "$OUT/coordinator-tests.jar:$OUT/common:$OUT/chronicle:$OUT/folio:$OUT/arbiter" \
  org.studio.coordinator.CoordinatorContractTestKt
