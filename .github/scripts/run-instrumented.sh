#!/usr/bin/env bash
# Ejecuta las pruebas instrumentadas y recoge las mediciones de memoria (Logcat: NuvoraMemory).
set -u
adb logcat -c || true
status=0
./gradlew connectedDebugAndroidTest --no-daemon --stacktrace || status=$?
mkdir -p app/build/outputs/nuvora
adb logcat -d -s NuvoraMemory:I > app/build/outputs/nuvora/memory.log || true
echo "===== Mediciones de memoria (API ${API_LEVEL:-?}) ====="
cat app/build/outputs/nuvora/memory.log
exit $status
