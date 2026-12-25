#!/bin/bash
# Checks that the copy for trying new builds (see src/sideBySide) really installs beside the app:
#   tools/check-test-copy.sh OfflineAI.apk OfflineAI-Test.apk
# Nothing in it may carry the real app's id, or Android would refuse to install both, or the copy's
# icon menu would open the real app.
set -euo pipefail
real=$1 copy=$2
aapt2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
fail() { echo "::error title=Test copy::$1"; exit 1; }

[ "$("$aapt2" dump packagename "$real")" = com.offlineai.assistant ] || fail "The real app's id changed"
[ "$("$aapt2" dump packagename "$copy")" = com.offlineai.assistant.beside ] || fail "The copy has the wrong id"
[ "$("$aapt2" dump badging "$copy" | grep -c "^application-label:'Off-Grid AI Test'")" = 1 ] || fail "The copy has the wrong name"

# Ids that only one app on a phone can hold: its file providers and its own permissions.
ids() {
  "$aapt2" dump xmltree --file AndroidManifest.xml "$1" |
    awk '/^ *E: /{own = ($2 == "permission")} /android:authorities/ || (own && /android:name/)' |
    grep -oE '="[^"]+"' | sort -u
}
[ -n "$(ids "$copy")" ] || fail "The copy's ids could not be read"
shared=$(comm -12 <(ids "$real") <(ids "$copy"))
[ -z "$shared" ] || fail "Both apps claim $shared"

# Where the icon's press-and-hold menu goes. The file inside the APK can be renamed, so ask for its path.
menu() {
  local file
  file=$("$aapt2" dump resources "$1" | grep -A3 "xml/shortcuts" | grep -oE "res/[^ ]+\.xml" | head -1)
  "$aapt2" dump xmltree --file "$file" "$1" | grep targetPackage | grep -oE '"[^"]+"' | sort -u
}
[ "$(menu "$real")" = '"com.offlineai.assistant"' ] || fail "The real app's icon menu opens $(menu "$real")"
[ "$(menu "$copy")" = '"com.offlineai.assistant.beside"' ] || fail "The copy's icon menu opens $(menu "$copy")"
echo "The test copy stands on its own: $("$aapt2" dump badging "$copy" | head -1)"
