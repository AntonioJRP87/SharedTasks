#!/bin/bash
# Runs the conflict tests of spec 005 (T12) and the cache clearing and pairing tests of spec 006 (T18, T20) on an Android emulator against the Firebase emulators.
# Needs: an Android emulator or device already running (the Firebase emulators are reached as 10.0.2.2),
# Node and firebase-tools. Fake data only, project "demo-sharedtasks": nothing touches real Firebase.
set -euo pipefail
cd "$(dirname "$0")/.."
# The functions emulator runs the compiled code (needs `npm ci` in functions/ once).
npm --prefix functions run build
firebase emulators:exec --config firebase.json --only firestore,auth,functions --project demo-sharedtasks \
  "./gradlew :data:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=com.antonio.sharedtasks.data.emulator.ConflictsOnEmulatorTest,com.antonio.sharedtasks.data.emulator.LocalDataCleanerOnEmulatorTest,com.antonio.sharedtasks.data.emulator.PairingOnEmulatorTest"
