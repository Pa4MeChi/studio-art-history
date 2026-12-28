#!/usr/bin/env sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
mkdir -p "$OUT/common" "$OUT/common-test" "$OUT/chronicle" "$OUT/chronicle-test"

find "$ROOT/modules/common-types/src/main/java" -name '*.java' -print > "$OUT/common-main.txt"
find "$ROOT/modules/common-types/src/test/java" -name '*.java' -print > "$OUT/common-test.txt"
find "$ROOT/modules/chronicle/src/main/java" -name '*.java' -print > "$OUT/chronicle-main.txt"
find "$ROOT/modules/chronicle/src/test/java" -name '*.java' -print > "$OUT/chronicle-test.txt"

javac --release 17 -d "$OUT/common" @"$OUT/common-main.txt"
javac --release 17 -cp "$OUT/common" -d "$OUT/common-test" @"$OUT/common-test.txt"
java -cp "$OUT/common:$OUT/common-test" org.studio.commons.types.CommonTypesContractTest

javac --release 17 -cp "$OUT/common" -d "$OUT/chronicle" @"$OUT/chronicle-main.txt"
javac --release 17 -cp "$OUT/common:$OUT/chronicle" -d "$OUT/chronicle-test" @"$OUT/chronicle-test.txt"
java -cp "$OUT/common:$OUT/chronicle:$OUT/chronicle-test" org.studio.chronicle.ChronicleContractTest
