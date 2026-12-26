#!/usr/bin/env bash
# Zero-dependency JVM safety net. The APK itself still compiles only against
# the Android SDK; this script compiles the pure-Java model/domain/storage
# layers with a tiny test-only org.json shim so migrations and rules can be
# exercised with plain javac/java.
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"

out=build-test
rm -rf "$out"
mkdir -p "$out/classes"

find tests/support -name '*.java' -print | sort > "$out/support.list"
javac --release 8 -d "$out/classes" @"$out/support.list"

{
    find src/com/mojian/writer/model -name '*.java' -print
    find src/com/mojian/writer/domain -name '*.java' -print
    find src/com/mojian/writer/data/storage -name '*.java' -print
    find src/com/mojian/writer/data/ai -name '*.java' ! -name 'AiSettingsStore.java' -print
    printf '%s\n' \
        src/com/mojian/writer/data/PreferenceKeys.java \
        src/com/mojian/writer/data/SettingLimits.java \
        src/com/mojian/writer/data/SettingsSnapshot.java
    find tests/java -name '*.java' -print
} | sort > "$out/sources.list"
javac --release 8 -cp "$out/classes" -d "$out/classes" @"$out/sources.list"

java -cp "$out/classes" com.mojian.writer.tests.StorageMigrationTest
java -cp "$out/classes" com.mojian.writer.tests.DomainBehaviorTest
java -cp "$out/classes" com.mojian.writer.tests.AiProofreadTest

rm -rf "$out"
echo "All tests passed."
