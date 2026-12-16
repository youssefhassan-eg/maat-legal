#!/usr/bin/env bash
# اختبار للاختبار: بناخد نسخة من القواعد ونبوّظها بشكل مقصود في مجلد مؤقت — الملف الحقيقي مش
# بيتلمس — ونتأكد إن اختبارات القواعد بتفشل عليها. نسختين: واحدة بتقفل كل حاجة وواحدة بتفتح كل
# حاجة. لو الاختبارات عدّت على أي واحدة منهم، يبقى هي مش بتفحص الصلاحيات فعلاً، والخطوة بتفشل
# والرن بيبقى أحمر.
#
# A test for the tests: a copy of the rules is broken on purpose in a temporary directory — the real
# file is not touched — and the rules tests must fail on it. Two copies: one that denies everything
# and one that allows everything. If the tests pass on either, they are not really checking the
# permissions, so this step fails and the run goes red.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FIREBASE="$ROOT/rules-test/node_modules/.bin/firebase"
WORK="$(mktemp -d)"
LOG="$WORK/mutation.log"

if [ ! -x "$FIREBASE" ]; then
  echo "::error::firebase-tools is not installed in rules-test/node_modules"
  exit 1
fi

# القواعد المبوظة: أول نسخة بترفض كل قراءة وكتابة، والتانية بتسمح بكل حاجة.
# The broken rules: the first refuses every read and write, the second allows everything.
write_rules() {
  local allow="$1" out="$2"
  cat > "$out" <<RULES
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /{document=**} {
      allow read, write: if $allow;
    }
  }
}
RULES
}
write_rules false "$WORK/deny-all.rules"
write_rules true "$WORK/allow-all.rules"

# إعداد firebase خاص بالمجلد المؤقت، ببورت بعيد عن 8080: المحاكي مايتخانقش مع أي حاجة شغالة،
# والقواعد اللي بيتحمّلها بتيجي من MAAT_RULES تحت.
# A firebase config of our own in the temporary directory, on a port away from 8080, so the
# emulator cannot collide with anything already listening; the rules it loads come from MAAT_RULES
# below.
write_config() {
  local port="$1" out="$2"
  cat > "$out" <<CONFIG
{
  "firestore": {
    "rules": "$ROOT/docs/firestore.rules"
  },
  "emulators": {
    "firestore": {
      "port": $port
    },
    "ui": {
      "enabled": false
    }
  }
}
CONFIG
}
write_config 8099 "$WORK/deny-all.firebase.json"
write_config 8098 "$WORK/allow-all.firebase.json"

failures=0
run_case() {
  local label="$1" rules="$2" config="$3"
  echo "— $label"
  ( cd "$ROOT" && MAAT_RULES="$rules" "$FIREBASE" emulators:exec --only firestore --project demo-maat \
      --config "$config" 'cd rules-test && npm test' ) > "$LOG" 2>&1
  local status=$?
  if [ "$status" -eq 0 ]; then
    echo "::error::the rules tests passed with the $label rules, so they would not catch a broken rule"
    tail -n 60 "$LOG"
    failures=$((failures + 1))
    return
  fi
  # لازم تكون فيه اختبارات نجحت واختبارات فشلت: الفشل الكلي لوحده ممكن يكون المحاكي ما قامش.
  # Some tests must pass and some must fail: a total failure could just be an emulator that never started.
  if ! grep -qE '# pass [1-9]' "$LOG" || ! grep -qE '# fail [1-9]' "$LOG"; then
    echo "::error::the $label run failed without a mixed test result, so it proves nothing about the tests"
    tail -n 60 "$LOG"
    failures=$((failures + 1))
    return
  fi
  echo "the rules tests failed with the $label rules, as they must"
}

run_case "deny-all" "$WORK/deny-all.rules" "$WORK/deny-all.firebase.json"
run_case "allow-all" "$WORK/allow-all.rules" "$WORK/allow-all.firebase.json"

if [ "$failures" -ne 0 ]; then
  echo "::error::$failures of 2 mutations were not caught by the rules tests"
  exit 1
fi
echo "both mutations were caught: the rules tests do check the permissions"
