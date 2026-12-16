#!/bin/bash
# Runs the conflict tests of spec 005 (T12) on an Android emulator against the Firebase emulators.
# Needs: an Android emulator or device already running (the Firebase emulators are reached as 10.0.2.2),
# Node and firebase-tools. Fake data only, project "demo-sharedtasks": nothing touches real Firebase.
set -euo pipefail
cd "$(dirname "$0")/.."
firebase emulators:exec --config firebase.json --only firestore,auth --project demo-sharedtasks \
  "./gradlew :data:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=com.antonio.sharedtasks.data.emulator.ConflictsOnEmulatorTest"
