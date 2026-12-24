#!/usr/bin/env bash
# GitHub releases of MugenX: one per version, tag "v<versionName>". A release starts as a draft,
# collects the packages of every platform and becomes public in one step, so the app and the
# download page never see an incomplete version.
#
#   scripts/release/release.sh start          creates the draft of the current version, if missing
#   scripts/release/release.sh add <folder>   uploads the packages found in the folder
#   scripts/release/release.sh status         lists what the release contains
#   scripts/release/release.sh publish        writes version.json and the notes, makes it public
#
# Used by fastlane (Android and Linux, built on this machine) and by the GitHub workflow (Windows
# and macOS). Version and notes come from gradle.properties and CHANGELOG.md ("## <versionName>"),
# read at the commit the draft was created from: packages built from another commit are refused.
#
# version.json is what the app reads from the latest release. Every package carries its own
# versionCode, versionName, changelog and tag: a platform left out of a version keeps pointing to
# the release that has its last package. A published package never changes: a fix is a new version.
# Platforms can still be added to a published release, running "add" and "publish" again.
#
# Works with bash 3.2, the one of the macOS runners: no associative arrays. Any error ends with a
# non-zero code, so the workflow never reports a package that was not uploaded.
#
# Needs: gh (logged in, or GH_TOKEN) and jq. Env: GH_REPO (default: the repository in
# mugenx.updateUrl).
set -euo pipefail

command=${1:-}
root=$(git rev-parse --show-toplevel)
work=$(mktemp -d)
finished=false
cleanup() {
    local code=$?
    rm -rf "$work"
    if [ "$finished" = false ] && [ "$code" -eq 0 ]; then code=1; fi
    exit "$code"
}
trap cleanup EXIT

fail() { echo "$*" >&2; exit 1; }
prop() { grep "^mugenx.$1=" "$2" | cut -d= -f2- | tr -d '[:space:]'; }

export GH_REPO=${GH_REPO:-$(prop updateUrl "$root/gradle.properties" | sed -nE 's#^https://github\.com/([^/]+/[^/]+)/releases/.*#\1#p')}
[ -n "$GH_REPO" ] || fail "mugenx.updateUrl non è una release di GitHub: imposta GH_REPO"

name=$(prop versionName "$root/gradle.properties")
tag="v$name"

keys=(android windows-msi windows-exe macos-dmg linux-appimage)

file_of() {
    case "$1" in
        android) echo mugenx.apk ;;
        windows-msi) echo mugenx-windows.msi ;;
        windows-exe) echo mugenx-windows.exe ;;
        macos-dmg) echo mugenx-macos.dmg ;;
        linux-appimage) echo mugenx-linux-x86_64.AppImage ;;
        *) fail "Pacchetto sconosciuto: $1" ;;
    esac
}

label_of() {
    case "$1" in
        android) echo "Android (telefono, tablet, TV)" ;;
        windows-msi) echo "Windows" ;;
        windows-exe) echo "Windows (installer .exe)" ;;
        macos-dmg) echo "macOS" ;;
        linux-appimage) echo "Linux" ;;
        *) fail "Pacchetto sconosciuto: $1" ;;
    esac
}

changelog() {
    awk -v v="$name" '/^## /{on = ($2 == v)} on && !/^## /' "$1" | sed -e '/./,$!d' | sed -e ':a' -e '/^\n*$/{$d;N;ba' -e '}'
}

load() {
    gh release view "$tag" --json assets,isDraft,targetCommitish > "$work/release.json" 2>/dev/null
}

start() {
    if load; then return 0; fi
    [ -n "$(changelog "$root/CHANGELOG.md")" ] || fail "Manca la sezione \"## $name\" in CHANGELOG.md"
    gh release create "$tag" --draft --target "$(git -C "$root" rev-parse HEAD)" --title "$name" \
        --notes "$(changelog "$root/CHANGELOG.md")"
    echo "Creata la bozza $tag in $GH_REPO"
}

has_asset() { jq -e --arg n "$1" 'any(.assets[]; .name == $n)' "$work/release.json" >/dev/null; }

upload() {
    for attempt in 1 2 3 4 5; do
        if gh release upload "$tag" "$1" --clobber; then return 0; fi
        echo "Caricamento di $(basename "$1") fallito (tentativo $attempt), riprovo" >&2
        sleep $((attempt * ${RETRY_SECONDS:-10}))
    done
    fail "Impossibile caricare $(basename "$1")"
}

add() {
    local dir=$1 found=() target key file
    load || fail "La bozza $tag non esiste: esegui prima \"release.sh start\""
    target=$(jq -r .targetCommitish "$work/release.json")
    [ "$target" = "$(git -C "$root" rev-parse HEAD)" ] ||
        fail "La release $tag è del commit ${target:0:7}, non di quello attuale. Se è ancora una bozza eliminala (gh release delete $tag -R $GH_REPO) e ricomincia, altrimenti alza la versione"
    for key in "${keys[@]}"; do
        file=$(file_of "$key")
        [ -f "$dir/$file" ] || continue
        if [ "$(jq -r .isDraft "$work/release.json")" = false ] && has_asset "$file"; then
            fail "$file è già pubblicato in $tag: alza la versione"
        fi
        found+=("$file")
    done
    [ ${#found[@]} -gt 0 ] || fail "Nessun pacchetto in $dir"
    for file in "${found[@]}"; do upload "$dir/$file"; done
    echo "Caricati in $tag: ${found[*]}"
}

status() {
    load || fail "La release $tag non esiste in $GH_REPO"
    jq -r --arg tag "$tag" '"\($tag) \(if .isDraft then "(bozza)" else "(pubblica)" end), commit \(.targetCommitish[:7])"' "$work/release.json"
    for key in "${keys[@]}"; do
        if has_asset "$(file_of "$key")"; then echo "  [x] $(label_of "$key")"; else echo "  [ ] $(label_of "$key")"; fi
    done
}

publish() {
    local target code notes key file asset base="https://github.com/$GH_REPO/releases/download" count=0 body
    load || fail "La release $tag non esiste in $GH_REPO"
    target=$(jq -r .targetCommitish "$work/release.json")
    git -C "$root" show "$target:gradle.properties" > "$work/gradle.properties"
    git -C "$root" show "$target:CHANGELOG.md" > "$work/CHANGELOG.md"
    [ "$(prop versionName "$work/gradle.properties")" = "$name" ] || fail "Il commit ${target:0:7} non è la versione $name"
    code=$(prop versionCode "$work/gradle.properties")
    notes=$(changelog "$work/CHANGELOG.md")
    [ -n "$notes" ] || fail "Manca la sezione \"## $name\" in CHANGELOG.md"

    echo '{}' > "$work/previous.json"
    if gh release view --json tagName > "$work/latest.json" 2>/dev/null; then
        gh release download "$(jq -r .tagName "$work/latest.json")" --pattern version.json --output "$work/previous.json" --clobber
    fi
    jq --argjson code "$code" --arg name "$name" --arg notes "$notes" \
        '{versionCode: $code, versionName: $name, changelog: $notes, packages: (.packages // {})}' \
        "$work/previous.json" > "$work/version.json"

    for key in "${keys[@]}"; do
        file=$(file_of "$key")
        has_asset "$file" || continue
        asset=$(jq -c --arg n "$file" '.assets[] | select(.name == $n)' "$work/release.json")
        jq -e '.state == "uploaded" and (.digest // "" | startswith("sha256:"))' <<<"$asset" >/dev/null ||
            fail "$file non è stato caricato per intero"
        jq -e --arg k "$key" --arg tag "$tag" --argjson code "$code" \
            '.packages[$k] | . == null or .tag == $tag or .versionCode < $code' "$work/version.json" >/dev/null ||
            fail "$file: mugenx.versionCode ($code) deve superare quello già pubblicato"
        jq --arg k "$key" --arg tag "$tag" --argjson code "$code" --arg name "$name" --arg notes "$notes" --argjson a "$asset" \
            '.packages[$k] = {file: $a.name, tag: $tag, sha256: ($a.digest | ltrimstr("sha256:")), size: $a.size,
                versionCode: $code, versionName: $name, changelog: $notes}' \
            "$work/version.json" > "$work/next.json"
        mv "$work/next.json" "$work/version.json"
        count=$((count + 1))
    done
    [ "$count" -gt 0 ] || fail "La release $tag non contiene pacchetti"

    body="$notes"$'\n\n## Download\n\n| Sistema | File |\n| --- | --- |\n'
    for key in "${keys[@]}"; do
        asset=$(jq -r --arg k "$key" --arg tag "$tag" --arg base "$base" \
            '.packages[$k] // empty | "[\(.file)](\($base)/\(.tag)/\(.file))" + (if .tag == $tag then "" else " (ancora \(.versionName))" end)' \
            "$work/version.json")
        [ -z "$asset" ] || body+="| $(label_of "$key") | $asset |"$'\n'
    done
    printf '%s' "$body" > "$work/notes.md"

    upload "$work/version.json"
    gh release edit "$tag" --draft=false --prerelease=false --latest --title "$name" --notes-file "$work/notes.md"
    echo "Pubblicata $tag in $GH_REPO"
    jq -r '.packages | to_entries[] | "  \(.key): \(.value.versionName) (\(.value.versionCode))"' "$work/version.json"
}

case "$command" in
    start) start ;;
    add) add "${2:?uso: release.sh add <cartella>}" ;;
    status) status ;;
    publish) publish ;;
    *) fail "uso: release.sh start | add <cartella> | status | publish" ;;
esac
finished=true
