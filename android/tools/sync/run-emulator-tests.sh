#!/usr/bin/env bash
# Tests de la synchro sur l'émulateur Firebase (jamais sur le vrai projet arabe-maison).
#
#  1. démarre l'émulateur Firebase (Auth 9099, Firestore 8080) avec le projet demo-arabe-maison et les règles
#     firestore.rules du dépôt ;
#  2. lance FirestoreEmulatorTest sur l'appareil ou l'émulateur Android branché (hôte 10.0.2.2 = ce PC) ;
#  3. croise avec la vraie PWA : pwa-on-emulator.mjs (js/cloud.js tel quel) crée le compte, l'appli native
#     s'y synchronise (PwaAccountEmulatorTest), la PWA vérifie qu'aucun compteur n'a baissé (SKIP_PWA=1 : sans) ;
#  4. arrête l'émulateur Firebase.
#
# Prérequis : un appareil Android visible par adb (émulateur), Node, un JDK 21+ pour firebase-tools 14+
# (JAVA21_HOME), et firebase-tools installé hors du dépôt :
#     npm i --prefix C:/Dev/firebase-tools firebase-tools
#
# Lancer depuis android/ :  bash tools/sync/run-emulator-tests.sh
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
android="$(cd "$here/../.." && pwd)"
FIREBASE="${FIREBASE:-/c/Dev/firebase-tools/node_modules/.bin/firebase}"
JAVA21_HOME="${JAVA21_HOME:-$(ls -d /c/Dev/jdk21-extract/jdk-21* 2>/dev/null | head -1)}"
ADB="${ADB:-adb}"
command -v "$ADB" >/dev/null || ADB=/c/Android/sdk/platform-tools/adb.exe
HOST="${EMULATOR_HOST:-10.0.2.2}"
log="$here/.emulators.log"

# firebase-tools refuse un fichier de règles hors du dossier de firebase.json : copie fraîche des règles du dépôt.
cp "$android/../firestore.rules" "$here/.firestore.rules"

echo "Émulateur Firebase (demo-arabe-maison)…"
( cd "$here" && JAVA_HOME="$JAVA21_HOME" PATH="$JAVA21_HOME/bin:$PATH" \
    "$FIREBASE" emulators:start --only auth,firestore --project demo-arabe-maison >"$log" 2>&1 ) &
fb=$!
cleanup() {
  kill "$fb" 2>/dev/null || true
  # firebase-tools lance Java à part : on ferme ce qui écoute encore sur 8080 et 9099.
  for port in 8080 9099; do
    pid=$(netstat -ano 2>/dev/null | awk -v p=":$port" '$2 ~ p"$" && $4=="LISTENING" {print $5; exit}')
    [ -n "${pid:-}" ] && taskkill //PID "$pid" //F >/dev/null 2>&1 || true
  done
  "$ADB" shell settings delete global hidden_api_policy >/dev/null 2>&1 || true
}
trap cleanup EXIT
for i in $(seq 1 90); do
  grep -q "All emulators ready" "$log" 2>/dev/null && break
  if ! kill -0 "$fb" 2>/dev/null; then cat "$log"; exit 1; fi
  sleep 2
done
grep -q "All emulators ready" "$log" || { cat "$log"; exit 1; }
echo "Émulateur Firebase prêt."

# L'émulateur Auth parle en HTTP simple : le test l'autorise pour lui seul par une API cachée d'Android.
"$ADB" shell settings put global hidden_api_policy 1 || true

# La vraie PWA (js/cloud.js) crée un compte au format de la PWA...
sub="pwa-$(date +%s)"
pwastate="$here/.pwa-state.json"
rm -f "$pwastate"
if [ "${SKIP_PWA:-}" != "1" ]; then
  FIREBASE_SDK_PREFIX="${FIREBASE_SDK_PREFIX:-$(dirname "$(dirname "$(dirname "$FIREBASE")")")}" \
    node "$here/pwa-on-emulator.mjs" seed "$sub" "$pwastate"
fi

# ... l'appli native s'y synchronise (et passe ses propres tests sur l'émulateur)...
cd "$android"
./gradlew connectedDebugAndroidTest -Parabe.emulatorHost="$HOST" \
  -Pandroid.testInstrumentationRunnerArguments.class=io.github.wael3rd.arabemaison.sync.FirestoreEmulatorTest,io.github.wael3rd.arabemaison.sync.PwaAccountEmulatorTest \
  -Pandroid.testInstrumentationRunnerArguments.pwaSub="$( [ "${SKIP_PWA:-}" = "1" ] || echo "$sub")"

# ... puis la PWA se resynchronise : rien n'a baissé, tout est réuni, plus de réécriture.
if [ "${SKIP_PWA:-}" != "1" ]; then
  FIREBASE_SDK_PREFIX="${FIREBASE_SDK_PREFIX:-$(dirname "$(dirname "$(dirname "$FIREBASE")")")}" \
    node "$here/pwa-on-emulator.mjs" verify "$sub" "$pwastate"
fi
